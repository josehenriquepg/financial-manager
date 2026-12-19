package br.com.financeiro.service;

import br.com.financeiro.repository.PlanejamentoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 *
 * @author josé henrique
 */
@Service
public class Planejamento {
    private final PlanejamentoRepository repository;
    Planejamento(PlanejamentoRepository repository){ this.repository = repository; }

    public record Pedido(String kind,String label,String period,String target,String saved,Long version){}
    public record Plano(UUID id,String kind,String label,String period,long target,long saved,long version,
                 long remaining,BigDecimal percent,Long monthly){}
    public record Fluxo(String month,long income,long expense,long result,BigDecimal rate){}
    public record Painel(List<Fluxo> history,List<Plano> plans,long expenseChange,long incomeChange,BigDecimal rate){}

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
    public Painel painel(String month,boolean annual) {
        var mes=Ledger.month(month);
        int tamanho=annual?24:6;
        var inicio=mes.minusMonths(tamanho-1);
        long[] receitas=new long[tamanho], despesas=new long[tamanho];
        var gastos=new HashMap<String,Long>();
        for (var movimento : repository.movimentos(inicio.atDay(1),mes.atEndOfMonth())) {
            int pos=(int)ChronoUnit.MONTHS.between(inicio,YearMonth.from(movimento.data()));
            String categoria=movimento.categoria();
            long total=movimento.total();
            if("Despesa".equals(Ledger.CATEGORIES.get(categoria))){
                despesas[pos]=Math.addExact(despesas[pos],total);
                if(pos==tamanho-1) gastos.put(categoria,total);
            } else receitas[pos]=Math.addExact(receitas[pos],total);
        }
        var historico=new ArrayList<Fluxo>();
        for(int i=annual?12:0;i<tamanho;i++){
            long resultado=Math.subtractExact(receitas[i],despesas[i]);
            historico.add(new Fluxo(inicio.plusMonths(i).toString(),receitas[i],despesas[i],resultado,taxa(resultado,receitas[i])));
        }
        var hoje=YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        var planos=repository.planos(mes.atDay(1)).stream().map(p -> {
                boolean meta="goal".equals(p.tipo());
                var prazo=YearMonth.from(p.data());
                long valor=meta?p.guardado():gastos.getOrDefault(p.nome(),0L);
                long falta=p.alvo()-valor;
                return new Plano(p.id(),p.tipo(),p.nome(),prazo.toString(),p.alvo(),valor,p.versao(),
                    falta,taxa(valor,p.alvo()),meta?parcela(falta,hoje,prazo):null);
            }).toList();
        int n=annual?12:1;
        long receita=soma(receitas,tamanho-n,tamanho), despesa=soma(despesas,tamanho-n,tamanho);
        return new Painel(historico,planos,despesa-soma(despesas,tamanho-2*n,tamanho-n),
            receita-soma(receitas,tamanho-2*n,tamanho-n),taxa(receita-despesa,receita));
    }

    private static long soma(long[] valores,int de,int ate){
        return Arrays.stream(valores,de,ate).reduce(0L,Math::addExact);
    }

    /** Cria um limite mensal ou uma meta manual, sem movimentar a conta. */
    public void criar(Pedido p) { salvar(null,p); }

    /** Atualiza somente a versão exibida ao usuário. */
    public void editar(UUID id,Pedido p) { salvar(id,p); }

    /** Valida valores em centavos e restringe orçamentos às categorias de despesa. */
    private void salvar(UUID id,Pedido p){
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
            if(id==null) repository.criar(UUID.randomUUID(),p.kind(),nome,data,alvo,valor);
            else if(p.version()==null || repository.editar(nome,data,alvo,valor,id,p.version(),p.kind())!=1) throw conflito();
        }catch(DuplicateKeyException ex){
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Já existe um limite para esta categoria no mês. Edite o existente.");
        }
    }

    /** Exclui apenas o planejamento, preservando os lançamentos. */
    public void excluir(UUID id,long version) {
        if(repository.excluir(id,version)!=1) throw conflito();
    }

    /** Informa alterações concorrentes sem sobrescrever dados. */
    private ResponseStatusException conflito(){
        return new ResponseStatusException(HttpStatus.CONFLICT,"Planejamento alterado. Atualize a página.");
    }
}
