package br.com.financeiro.service;

import br.com.financeiro.repository.CartoesRepository;
import br.com.financeiro.repository.LedgerRepository;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static br.com.financeiro.service.Contas.cor;
import static br.com.financeiro.service.Contas.exigir;
import static br.com.financeiro.service.Contas.hoje;
import static br.com.financeiro.service.Contas.texto;
import static br.com.financeiro.service.Contas.valor;

/**
 *
 * @author josé henrique
 */
@Service
public class Cartoes {
    private final CartoesRepository repository;
    private final Contas contas;
    private final LedgerRepository ledger;

    Cartoes(CartoesRepository repository,Contas contas,LedgerRepository ledger){
        this.repository = repository; this.contas=contas; this.ledger=ledger;
    }

    public record Cadastro(String name,String color,String limit,int closing,int due){}
    public record Compra(String description,String category,LocalDate date,String value,int parts,boolean recurring){}
    public record Pagamento(long accountId,String month,String value){}
    public record Destino(long accountId){}
    public record Cartao(long id,String name,String color,long limit,int closing,int due){
        public Cartao {
            name = name.replaceAll("(?<![0-9])(?:[0-9][ -]?){4,15}([0-9]{4})(?![0-9])","•••• $1");
        }
    }
    public record Item(long id,long chargeId,String description,String category,LocalDate date,LocalDate due,
                int number,int parts,long cents,long paid,boolean refunded,boolean recurring,boolean active) {
        long aberto(){return refunded?0:cents-paid;}
    }
    public record Fatura(LocalDate due,LocalDate closing,long total,long paid,long open,String status,List<Item> items){}
    public record Painel(Cartao card,long used,long available,List<Fatura> invoices,List<Fatura> overdue){}

    /** Ajusta o dia ao último dia válido, inclusive em fevereiro. */
    private static LocalDate dia(YearMonth mes,int dia){return mes.atDay(Math.min(mes.lengthOfMonth(),dia));}

    /** Compras no fechamento entram no próximo ciclo. O vencimento é posterior ao fechamento. */
    static LocalDate vencimento(LocalDate data,int fechamento,int vencimento){
        var ciclo=YearMonth.from(data);
        if(!data.isBefore(dia(ciclo,fechamento))) ciclo=ciclo.plusMonths(1);
        if(vencimento<=fechamento) ciclo=ciclo.plusMonths(1);
        return dia(ciclo,vencimento);
    }

    /** Distribui o resto entre as primeiras parcelas sem perder centavos. */
    static long parcela(long total,int quantidade,int indice){
        return total/quantidade+(indice<total%quantidade?1:0);
    }

    private List<Cartao> cartoes(){
        return repository.cartoes();
    }

    private Cartao bloquear(long id){
        exigir(!repository.bloquear(id).isEmpty(),
            "Cartão desconhecido.");
        return cartoes().stream().filter(c->c.id()==id).findFirst().orElseThrow();
    }

    private List<Item> itens(long id){
        return repository.itens(id);
    }

    /** Parcelamentos comprometem todo o limite. Cobranças recorrentes futuras são apenas previsão. */
    private static long usado(List<Item> itens,LocalDate data){
        return itens.stream().filter(i->!i.date().isAfter(data)).mapToLong(Item::aberto).reduce(0,Math::addExact);
    }

    private Fatura fatura(Cartao c,List<Item> itens,YearMonth mes){
        var rows=itens.stream().filter(i->YearMonth.from(i.due()).equals(mes)).toList();
        long aberto=rows.stream().mapToLong(Item::aberto).sum();
        long pago=rows.stream().filter(i->!i.refunded()).mapToLong(Item::paid).sum();
        var venc=dia(mes,c.due());
        var fecha=dia(c.due()<=c.closing()?mes.minusMonths(1):mes,c.closing());
        String estado=aberto==0?(pago>0?"Paga":"Sem saldo"):venc.isBefore(hoje())?"Vencida":
            pago>0?"Parcial":!fecha.isAfter(hoje())?"Fechada":"Aberta";
        return new Fatura(venc,fecha,aberto+pago,pago,aberto,estado,rows);
    }

    /** Projeta doze competências e mantém as faturas vencidas visíveis. */
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Painel> listar(String month) {
        var mes=Ledger.month(month);
        return cartoes().stream().map(c->{
            var rows=itens(c.id());
            long utilizado=usado(rows,hoje());
            var faturas=new ArrayList<Fatura>();
            for(int n=0;n<12;n++) faturas.add(fatura(c,rows,mes.plusMonths(n)));
            var atrasadas=rows.stream().filter(i->i.aberto()>0 && i.due().isBefore(hoje()) &&
                i.due().isBefore(mes.atDay(1))).map(i->YearMonth.from(i.due())).distinct()
                .map(m->fatura(c,rows,m)).toList();
            return new Painel(c,utilizado,c.limit()-utilizado,faturas,atrasadas);
        }).toList();
    }

    public long criar(Cadastro c) {
        exigir(texto(c.name(),70)&&cor(c.color())&&c.closing()>=1&&c.closing()<=31&&c.due()>=1&&c.due()<=31
            && c.due()!=c.closing(),"Confira nome, cor, fechamento e vencimento. Use dias diferentes.");
        return repository.criar(c.name().strip(),c.color(),valor(c.limit(),true),c.closing(),c.due());
    }

    /** Mensalidades têm prazo explícito. Cada ocorrência mantém o dia da primeira compra quando possível. */
    @Transactional
    public void comprar(long id,Compra p) {
        var c=bloquear(id);
        exigir(texto(p.description(),100)&&p.category()!=null&&"Despesa".equals(Ledger.CATEGORIES.get(p.category())),
            "Escolha uma descrição e uma categoria de despesa.");
        exigir(p.date()!=null && p.date().getYear()>=1000 && !p.date().isAfter(hoje()) && p.parts()>0 && p.parts()<=120,
            "Confira a data da compra e o número de parcelas ou meses (1 a 120).");
        long total=valor(p.value(),true);
        exigir(p.recurring()||total>=p.parts(),"Cada parcela precisa ter pelo menos um centavo.");
        long comprometido=total;
        if(p.recurring()) for(int n=1;n<p.parts()&&!p.date().plusMonths(n).isAfter(hoje());n++)
            comprometido=Math.addExact(comprometido,total);
        exigir(comprometido<=c.limit()-usado(itens(id),hoje()),"Limite disponível insuficiente.");
        long ref=repository.compra(id,p.description().strip(),p.category(),p.date(),p.recurring());
        var primeiro=YearMonth.from(vencimento(p.date(),c.closing(),c.due()));
        for(int n=0;n<p.parts();n++){
            var data=p.recurring()?p.date().plusMonths(n):p.date();
            var venc=p.recurring()?vencimento(data,c.closing(),c.due()):dia(primeiro.plusMonths(n),c.due());
            repository.parcela(ref,n+1,p.parts(),data,venc,p.recurring()?total:parcela(total,p.parts(),n));
        }
    }

    /** Somente o pagamento produz despesa em conta, na categoria original e pelo montante liquidado. */
    @Transactional
    public void pagar(long id,Pagamento p) {
        var c=bloquear(id);
        contas.bloquear(p.accountId());
        var mes=Ledger.month(p.month());
        long falta=valor(p.value(),true);
        var data=hoje();
        exigir(contas.saldo(p.accountId(),data).compareTo(BigInteger.valueOf(falta))>=0,"Saldo insuficiente na conta.");
        for(var item:fatura(c,itens(id),mes).items()){
            if(falta==0) break;
            if(item.date().isAfter(data)||item.aberto()==0) continue;
            long pago=Math.min(item.aberto(),falta);
            repository.pagar(pago,item.id());
            lancar(c,item,pago,p.accountId(),false);
            falta-=pago;
        }
        exigir(falta==0,"Pagamento acima do saldo da fatura. Mensalidades futuras ainda não podem ser pagas.");
    }

    private void lancar(Cartao c,Item i,long valor,long conta,boolean estorno){
        String titulo=(estorno?"Estorno ":"Fatura ")+c.name()+" · "+i.description()+" "+i.number()+"/"+i.parts();
        ledger.insert(new Ledger.Entry(UUID.randomUUID(),hoje(),estorno?"Reembolsos":i.category(),
            titulo.substring(0,Math.min(120,titulo.length())),valor,0,conta,true));
    }

    private Item localizar(long id,long item){
        return itens(id).stream().filter(i->i.id()==item&&!i.refunded()).findFirst()
            .orElseThrow(()->new IllegalArgumentException("Parcela indisponível."));
    }

    /** Cancela a parcela e devolve à conta indicada somente o que efetivamente saiu do caixa. */
    @Transactional
    public void estornar(long id,long item,Destino destino) {
        var c=bloquear(id);
        var i=localizar(id,item);
        contas.bloquear(destino.accountId());
        if(i.paid()>0) lancar(c,i,i.paid(),destino.accountId(),true);
        repository.estornar(item);
    }

    /** Move uma parcela futura para a primeira fatura em aberto sem criar cobrança extra. */
    @Transactional
    public void antecipar(long id,long item) {
        var c=bloquear(id);
        var i=localizar(id,item);
        var venc=vencimento(hoje(),c.closing(),c.due());
        exigir(!i.recurring()&&i.aberto()>0&&i.paid()==0&&i.due().isAfter(venc),"Parcela não elegível para antecipação.");
        repository.antecipar(venc,item);
    }

    /** Interrompe somente as mensalidades ainda não ocorridas. */
    @Transactional
    public void parar(long id,long charge) {
        bloquear(id);
        exigir(repository.cancelar(id,charge)==1,"Recorrência indisponível.");
        repository.cancelarFuturas(charge,hoje());
    }
}
