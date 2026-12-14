package br.com.financeiro;

import java.math.BigInteger;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
class Contas {
    private final JdbcClient db;
    Contas(JdbcClient db){this.db=db;}
    record Conta(long id,String name,String bank,String kind,String color,BigInteger balance,BigInteger available) {}
    record Cadastro(String name,String bank,String kind,String color,String initial, LocalDate date) {}
    record Mudanca(long accountId,LocalDate date,String description,long cents) {}
    record Painel(List<Conta> accounts,List<Mudanca> changes,BigInteger total) {}
    record Transferencia(long from,long to,String value) {}
    record Ajuste(String value) {}

    static LocalDate hoje(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}
    static void exigir(boolean ok,String mensagem){if(!ok) throw new IllegalArgumentException(mensagem);}
    static boolean texto(String s,int max){return s!=null && !s.isBlank() && s.length()<=max;}
    static boolean cor(String s){return s!=null && s.matches("#[a-fA-F0-9]{6}");}

    /** Converte entradas em centavos, aceitando sinal negativo somente nos saldos. */
    static long valor(String s,boolean positivo){
        exigir(texto(s,32),"Informe o valor.");
        var negativo=s.startsWith("-");
        long n=Ledger.parseAmount(negativo?s.substring(1):s);
        exigir(n<=Ledger.MAX_CENTS && (!positivo || (!negativo && n>0)),"Valor inválido.");
        return negativo?-n:n;
    }

    /** Serializa saídas para a mesma conta. */
    String bloquear(long id) {
        return db.sql("SELECT name FROM bank_account WHERE id=? FOR UPDATE").param(id).query(String.class)
            .optional().orElseThrow(()->new IllegalArgumentException("Conta não encontrada."));
    }

    /** Calcula caixa por conta com os juros líquidos, transferências e pagamentos efetivos. */
    BigInteger saldo(long id,LocalDate ate){
        return db.sql("""
            SELECT category, sum(cents) FROM ledger_entry WHERE account_id=? AND entry_date<=? GROUP BY category
            UNION ALL SELECT 'Rendimentos',coalesce(sum(gross_cents-iof_cents-ir_cents-cents),0)
              FROM savings_movement WHERE account_id=? AND movement_date<=?
            UNION ALL SELECT 'Rendimentos',coalesce(sum(cents),0) FROM bank_change WHERE account_id=? AND movement_date<=?
            """).params(id,ate,id,ate,id,ate).query((rs,i)->{
                var n=rs.getBigDecimal(2).toBigIntegerExact();
                return "Receita".equals(Ledger.CATEGORIES.get(rs.getString(1)))?n:n.negate();
            }).list().stream().reduce(BigInteger.ZERO,BigInteger::add);
    }

    /** Retorna o consolidado no fim do mês e o disponível de hoje por conta. */
    @GetMapping
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Painel listar(@RequestParam String month){
        var mes=Ledger.month(month);
        var contas=db.sql("SELECT * FROM bank_account ORDER BY id").query((rs,i)->{
            long id=rs.getLong("id");
            return new Conta(id,rs.getString("name"),rs.getString("bank"),rs.getString("kind"),rs.getString("color"),
                saldo(id,mes.atEndOfMonth()),saldo(id,hoje()));
        }).list();
        var extrato=db.sql("SELECT * FROM bank_change WHERE movement_date BETWEEN ? AND ? ORDER BY movement_date DESC,id DESC")
            .params(mes.atDay(1),mes.atEndOfMonth()).query((rs,i)->new Mudanca(rs.getLong("account_id"),
                rs.getObject("movement_date",LocalDate.class),rs.getString("description"),rs.getLong("cents"))).list();
        return new Painel(contas,extrato,contas.stream().map(Conta::balance).reduce(BigInteger.ZERO,BigInteger::add));
    }

    private void validar(Cadastro c){
        exigir(texto(c.name(),70) && texto(c.bank(),70) && cor(c.color()) && c.kind()!=null &&
            Set.of("Corrente","Poupança","Digital","Carteira").contains(c.kind()),"Confira os dados da conta.");
    }

    @PostMapping
    @Transactional
    public long criar(@RequestBody Cadastro c){
        validar(c);
        exigir(c.date()!=null && !c.date().isAfter(hoje()) && c.date().getYear()>=1000,"Data de abertura inválida.");
        long id=db.sql("INSERT INTO bank_account(name,bank,kind,color) VALUES (?,?,?,?) RETURNING id")
            .params(c.name().strip(),c.bank().strip(),c.kind(),c.color()).query(Long.class).single();
        registrar(id,c.date(),"Saldo inicial",valor(c.initial(),false),null);
        return id;
    }

    @PutMapping("/{id}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void editar(@PathVariable long id,@RequestBody Cadastro c){
        validar(c);
        exigir(db.sql("UPDATE bank_account SET name=?,bank=?,kind=?,color=? WHERE id=?")
            .params(c.name().strip(),c.bank().strip(),c.kind(),c.color(),id).update()==1,"Conta desconhecida.");
    }

    private void registrar(long id,LocalDate data,String descricao,long cents,UUID ref){
        db.sql("INSERT INTO bank_change(account_id,movement_date,description,cents,transfer_id) VALUES (?,?,?,?,?)")
            .params(id,data,descricao,cents,ref).update();
    }

    /** Duas contrapartidas inseparáveis, com bloqueio sempre na mesma ordem. */
    @PostMapping("/transfer")
    @Transactional
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void transferir(@RequestBody Transferencia t){
        exigir(t.from()!=t.to(),"Escolha contas diferentes.");
        var a=bloquear(Math.min(t.from(),t.to()));
        var b=bloquear(Math.max(t.from(),t.to()));
        var n=valor(t.value(),true);
        var data=hoje();
        exigir(saldo(t.from(),data).compareTo(BigInteger.valueOf(n))>=0,"Saldo insuficiente na origem.");
        var ref=UUID.randomUUID();
        registrar(t.from(),data,"Transferência para "+(t.from()<t.to()?b:a),-n,ref);
        registrar(t.to(),data,"Transferência de "+(t.from()<t.to()?a:b),n,ref);
    }

    /** Preserva o histórico registrando só a diferença informada na conciliação. */
    @PostMapping("/{id}/reconcile")
    @Transactional
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void conciliar(@PathVariable long id,@RequestBody Ajuste ajuste){
        bloquear(id);
        var data=hoje();
        long delta=BigInteger.valueOf(valor(ajuste.value(),false)).subtract(saldo(id,data)).longValueExact();
        if(delta!=0) registrar(id,data,"Conciliação",delta,null);
    }
}
