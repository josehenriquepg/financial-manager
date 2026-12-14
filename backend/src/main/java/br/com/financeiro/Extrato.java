package br.com.financeiro;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/statements")
class Extrato {
    private final JdbcClient db;
    private final LedgerRepository ledger;
    Extrato(JdbcClient db,LedgerRepository ledger){this.db=db;this.ledger=ledger;}

    record Linha(String date,String description,String value,String category,String fitid){}
    record Pedido(long accountId,List<Linha> rows){}
    record Revisao(int index,long cents,boolean duplicate){}
    record Resultado(List<Revisao> rows,int imported){}

    /** Verifica valores, categorias, referências bancárias e lançamentos manuais equivalentes. */
    @PostMapping("/preview")
    Resultado revisar(@RequestBody Pedido p){return processar(p,false);}

    /** Revalida as linhas selecionadas dentro de uma única transação. */
    @PostMapping("/import") @Transactional
    public Resultado importar(@RequestBody Pedido p){return processar(p,true);}

    /** FITID distingue transações OFX idênticas. Sem identificador, usa data, valor, sinal e descrição. */
    private Resultado processar(Pedido p,boolean gravar){
        if(p.rows()==null||p.rows().isEmpty()||p.rows().size()>1000)
            throw new IllegalArgumentException("Selecione de 1 a 1.000 lançamentos por vez.");
        if(!db.sql("SELECT id FROM bank_account WHERE id=?"+(gravar?" FOR UPDATE":""))
            .param(p.accountId()).query(Long.class).optional().isPresent())
            throw new IllegalArgumentException("Conta indisponível.");
        var vistos=new HashSet<String>();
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
            boolean duplicado=!vistos.add(chave)||db.sql("SELECT EXISTS(SELECT 1 FROM statement_link WHERE account_id=? AND fingerprint=?)")
                .params(p.accountId(),chave).query(Boolean.class).single();
            if(!duplicado)duplicado=db.sql("""
                SELECT e.category FROM ledger_entry e LEFT JOIN statement_link s ON s.entry_id=e.id
                WHERE e.account_id=? AND e.entry_date=? AND e.cents=? AND lower(e.description)=lower(?)
                AND (NOT ? OR s.fingerprint IS NULL OR s.fingerprint NOT LIKE 'ofx:%')
                """).params(p.accountId(),item.date(),item.cents(),item.description(),identificado)
                .query(String.class).list().stream().anyMatch(c->Objects.equals(Ledger.CATEGORIES.get(c),Ledger.CATEGORIES.get(item.category())));
            revisao.add(new Revisao(revisao.size(),item.cents(),duplicado));
            if(gravar&&!duplicado){
                ledger.insert(item);
                db.sql("INSERT INTO statement_link(entry_id,account_id,fingerprint) VALUES(?,?,?)")
                    .params(item.id(),p.accountId(),chave).update();
                total++;
            }
        }
        return new Resultado(revisao,total);
    }
}
