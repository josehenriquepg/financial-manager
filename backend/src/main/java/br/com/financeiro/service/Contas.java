package br.com.financeiro.service;

import br.com.financeiro.repository.ContasRepository;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
@Service
public class Contas {
    private final ContasRepository repository;
    Contas(ContasRepository repository){this.repository = repository;}
    public record Conta(long id,String name,String bank,String kind,String color,BigInteger balance,BigInteger available) {}
    public record Cadastro(String name,String bank,String kind,String color,String initial, LocalDate date) {}
    public record Mudanca(long accountId,LocalDate date,String description,long cents) {}
    public record Painel(List<Conta> accounts,List<Mudanca> changes,BigInteger total) {}
    public record Transferencia(long from,long to,String value) {}
    public record Ajuste(String value) {}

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
        return repository.bloquear(id).orElseThrow(()->new IllegalArgumentException("Conta não encontrada."));
    }

    /** Calcula caixa por conta com os juros líquidos, transferências e pagamentos efetivos. */
    BigInteger saldo(long id,LocalDate ate){
        return repository.totais(id,ate).stream().map(t -> "Receita".equals(Ledger.CATEGORIES.get(t.categoria())) ? t.valor() : t.valor().negate()).reduce(BigInteger.ZERO,BigInteger::add);
    }

    /** Retorna o consolidado no fim do mês e o disponível de hoje por conta. */
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Painel listar(String month) {
        var mes=Ledger.month(month);
        var contas=repository.contas()
            .stream().map(c -> new Conta(c.id(),c.nome(),c.banco(),c.tipo(),c.cor(),
                saldo(c.id(),mes.atEndOfMonth()),saldo(c.id(),hoje()))).toList();
        var extrato=repository.extrato(mes.atDay(1),mes.atEndOfMonth());
        return new Painel(contas,extrato,contas.stream().map(Conta::balance).reduce(BigInteger.ZERO,BigInteger::add));
    }

    private void validar(Cadastro c){
        exigir(texto(c.name(),70) && texto(c.bank(),70) && cor(c.color()) && c.kind()!=null &&
            Set.of("Corrente","Poupança","Digital","Carteira").contains(c.kind()),"Confira os dados da conta.");
    }

    @Transactional
    public long criar(Cadastro c) {
        validar(c);
        exigir(c.date()!=null && !c.date().isAfter(hoje()) && c.date().getYear()>=1000,"Data de abertura inválida.");
        long id=repository.criar(c.name().strip(),c.bank().strip(),c.kind(),c.color());
        registrar(id,c.date(),"Saldo inicial",valor(c.initial(),false),null);
        return id;
    }

    public void editar(long id,Cadastro c) {
        validar(c);
        exigir(repository.editar(c.name().strip(),c.bank().strip(),c.kind(),c.color(),id)==1,"Conta desconhecida.");
    }

    private void registrar(long id,LocalDate data,String descricao,long cents,UUID ref){
        repository.movimentar(id,data,descricao,cents,ref);
    }

    /** Duas contrapartidas inseparáveis, com bloqueio sempre na mesma ordem. */
    @Transactional
    public void transferir(Transferencia t) {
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
    @Transactional
    public void conciliar(long id,Ajuste ajuste) {
        bloquear(id);
        var data=hoje();
        long delta=BigInteger.valueOf(valor(ajuste.value(),false)).subtract(saldo(id,data)).longValueExact();
        if(delta!=0) registrar(id,data,"Conciliação",delta,null);
    }
}
