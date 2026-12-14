package br.com.financeiro;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/planning")
class Planejamento {
    private final JdbcClient db;
    Planejamento(JdbcClient db){ this.db=db; }

    record Pedido(String kind,String label,String period,String target,String saved,Long version){}
    record Plano(UUID id,String kind,String label,String period,long target,long saved,long version,
                 long remaining,BigDecimal percent,Long monthly){}
    record Fluxo(String month,long income,long expense,long result,BigDecimal rate){}
    record Painel(List<Fluxo> history,List<Plano> plans,long expenseChange,long incomeChange,BigDecimal rate){}

    /** Percentual com duas casas. Sem base de comparação, a taxa é indefinida. */
    static BigDecimal taxa(long valor,long base){
        return base==0?null:BigDecimal.valueOf(valor).movePointRight(2)
            .divide(BigDecimal.valueOf(base),2,RoundingMode.HALF_UP);
    }

    /** Divide o restante pelos meses disponíveis, incluindo o atual e o prazo final. */
    static Long parcela(long falta,YearMonth atual,YearMonth prazo){
        if(falta<=0) return 0L;
        if(prazo.isBefore(atual)) return null;
        return Math.ceilDiv(falta,ChronoUnit.MONTHS.between(atual,prazo)+1);
    }

    /** Compara meses ou duas janelas consecutivas de doze meses de lançamentos e rendimentos líquidos, sem contar transferências. */
    @GetMapping
    Painel painel(@RequestParam String month,@RequestParam(defaultValue="false") boolean annual){
        var mes=Ledger.month(month);
        int tamanho=annual?24:6;
        var inicio=mes.minusMonths(tamanho-1);
        long[] receitas=new long[tamanho], despesas=new long[tamanho];
        var gastos=new HashMap<String,Long>();
        db.sql("""
            SELECT date_trunc('month',entry_date)::date AS periodo, category, sum(cents) AS total
            FROM ledger_entry WHERE entry_date BETWEEN ? AND ? GROUP BY 1,2
            UNION ALL
            SELECT date_trunc('month',movement_date)::date, 'Rendimentos', sum(gross_cents-iof_cents-ir_cents)
            FROM savings_movement WHERE movement_date BETWEEN ? AND ? GROUP BY 1
            """).params(inicio.atDay(1),mes.atEndOfMonth(),inicio.atDay(1),mes.atEndOfMonth())
            .query((rs,i)->{
                int pos=(int)ChronoUnit.MONTHS.between(inicio,YearMonth.from(rs.getDate(1).toLocalDate()));
                String categoria=rs.getString(2);
                long total=rs.getBigDecimal(3).longValueExact();
                if("Despesa".equals(Ledger.CATEGORIES.get(categoria))){
                    despesas[pos]=Math.addExact(despesas[pos],total);
                    if(pos==tamanho-1) gastos.put(categoria,total);
                } else receitas[pos]=Math.addExact(receitas[pos],total);
                return pos;
            }).list();
        var historico=new ArrayList<Fluxo>();
        for(int i=annual?12:0;i<tamanho;i++){
            long resultado=Math.subtractExact(receitas[i],despesas[i]);
            historico.add(new Fluxo(inicio.plusMonths(i).toString(),receitas[i],despesas[i],resultado,taxa(resultado,receitas[i])));
        }
        var hoje=YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        var planos=db.sql("SELECT * FROM financial_plan WHERE kind='goal' OR period=? ORDER BY kind,period,label")
            .param(mes.atDay(1)).query((rs,i)->{
                boolean meta="goal".equals(rs.getString("kind"));
                var prazo=YearMonth.from(rs.getDate("period").toLocalDate());
                String nome=rs.getString("label");
                long alvo=rs.getLong("target"), valor=meta?rs.getLong("saved"):gastos.getOrDefault(nome,0L);
                return new Plano(rs.getObject("id",UUID.class),rs.getString("kind"),nome,prazo.toString(),
                    alvo,valor,rs.getLong("version"),alvo-valor,taxa(valor,alvo),meta?parcela(alvo-valor,hoje,prazo):null);
            }).list();
        int n=annual?12:1;
        long receita=soma(receitas,tamanho-n,tamanho), despesa=soma(despesas,tamanho-n,tamanho);
        return new Painel(historico,planos,despesa-soma(despesas,tamanho-2*n,tamanho-n),
            receita-soma(receitas,tamanho-2*n,tamanho-n),taxa(receita-despesa,receita));
    }

    private static long soma(long[] valores,int de,int ate){
        return Arrays.stream(valores,de,ate).reduce(0L,Math::addExact);
    }

    /** Cria um limite mensal ou uma meta manual, sem movimentar a conta. */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void criar(@RequestBody Pedido p){ salvar(null,p); }

    /** Atualiza somente a versão exibida ao usuário. */
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editar(@PathVariable UUID id,@RequestBody Pedido p){ salvar(id,p); }

    /** Valida valores em centavos e restringe orçamentos às categorias de despesa. */
    void salvar(UUID id,Pedido p){
        boolean meta="goal".equals(p.kind());
        String nome=Objects.toString(p.label(),"").strip();
        if(!meta && (!"budget".equals(p.kind()) || !"Despesa".equals(Ledger.CATEGORIES.get(nome))))
            throw new IllegalArgumentException("Escolha uma categoria de despesa.");
        if(nome.isBlank() || nome.length()>80) throw new IllegalArgumentException("Informe o nome da meta.");
        var data=Ledger.month(p.period()).atDay(1);
        long alvo=Ledger.parseAmount(Objects.toString(p.target(),""));
        long valor=meta?Ledger.parseAmount(Objects.toString(p.saved(),"0")):0;
        if(alvo<=0 || valor<0 || Math.max(alvo,valor)>9007199254740991L)
            throw new IllegalArgumentException("Informe um alvo positivo e um valor guardado válido.");
        try{
            if(id==null) db.sql("INSERT INTO financial_plan(id,kind,label,period,target,saved) VALUES(?,?,?,?,?,?)")
                .params(UUID.randomUUID(),p.kind(),nome,data,alvo,valor).update();
            else if(p.version()==null || db.sql("UPDATE financial_plan SET label=?,period=?,target=?,saved=?,version=version+1 WHERE id=? AND version=? AND kind=?")
                .params(nome,data,alvo,valor,id,p.version(),p.kind()).update()!=1) throw conflito();
        }catch(org.springframework.dao.DuplicateKeyException ex){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Já existe um limite para esta categoria no mês. Edite o existente.");
        }
    }

    /** Exclui apenas o planejamento, preservando os lançamentos. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable UUID id,@RequestParam long version){
        if(db.sql("DELETE FROM financial_plan WHERE id=? AND version=?").params(id,version).update()!=1) throw conflito();
    }

    /** Informa alterações concorrentes sem sobrescrever dados. */
    private ResponseStatusException conflito(){
        return new ResponseStatusException(HttpStatus.CONFLICT,"Planejamento alterado. Atualize a página.");
    }
}
