package br.com.financeiro.service;

import br.com.financeiro.repository.ExtratoRepository;
import br.com.financeiro.repository.LedgerRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
@Service
public class Extrato {
    private final ExtratoRepository repository;
    private final LedgerRepository ledger;
    Extrato(ExtratoRepository repository,LedgerRepository ledger){this.repository = repository;this.ledger=ledger;}

    public record Linha(String date,String description,String value,String category,String fitid){}
    public record Pedido(long accountId,List<Linha> rows){}
    public record Revisao(int index,long cents,boolean duplicate){}
    public record Resultado(List<Revisao> rows,int imported){}

    /** Verifica valores, categorias, referências bancárias e lançamentos manuais equivalentes. */
    public Resultado revisar(Pedido p) {return processar(p,false);}

    /** Revalida as linhas selecionadas dentro de uma única transação. */
    @Transactional
    public Resultado importar(Pedido p) {return processar(p,true);}

    /** FITID distingue transações OFX idênticas. Sem identificador, usa data, valor, sinal e descrição. */
    private Resultado processar(Pedido p,boolean gravar){
        if(p.rows()==null||p.rows().isEmpty()||p.rows().size()>1000)
            throw new IllegalArgumentException("Selecione de 1 a 1.000 lançamentos por vez.");
        if(!repository.conta(p.accountId(),gravar).isPresent())
            throw new IllegalArgumentException("Conta indisponível.");
        var vistos=new HashSet<>(repository.vinculados(p.accountId()));
        var revisao=new ArrayList<Revisao>();
        int total=0;
        for(Linha l:p.rows()){
            if(l==null||l.value()==null||l.category()==null||l.fitid()!=null&&l.fitid().length()>200)
                throw new IllegalArgumentException("Dados incompletos na linha "+(revisao.size()+1));
            boolean debito=l.value().startsWith("-");
            if(!(debito?"Despesa":"Receita").equals(Ledger.CATEGORIES.get(l.category())))
                throw new IllegalArgumentException("Categoria incompatível com o sinal do valor.");
            var item=new Ledger.Input(l.date(),l.category(),l.description(),null,
                debito?l.value().substring(1):l.value(),p.accountId()).validate(UUID.randomUUID(),0);
            boolean identificado=l.fitid()!=null&&!l.fitid().isBlank();
            String chave=identificado?"ofx:"+l.fitid().strip():"csv:"+item.date()+":"+debito+":"+item.cents()+":"+item.description().toLowerCase(Locale.ROOT);
            boolean duplicado=!vistos.add(chave);
            if(!duplicado)duplicado=repository.categorias(p.accountId(),item.date(),item.cents(),item.description(),identificado).stream().anyMatch(c->Objects.equals(Ledger.CATEGORIES.get(c),Ledger.CATEGORIES.get(item.category())));
            revisao.add(new Revisao(revisao.size(),item.cents(),duplicado));
            if(gravar&&!duplicado){
                ledger.insert(item);
                repository.vincular(item.id(),p.accountId(),chave);
                total++;
            }
        }
        return new Resultado(revisao,total);
    }
}
