package br.com.financeiro;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@RestController
@RequestMapping("/api/schedules")
class Agenda {
    private final JdbcClient db;
    private final LedgerRepository ledger;
    Agenda(JdbcClient db,LedgerRepository ledger){this.db=db;this.ledger=ledger;}
    record Regra(UUID id,LocalDate start,LocalDate end,LocalDate next,String frequency,
                 String description,String category,long cents,long accountId){}
    record Pedido(String start,String end,String frequency,String description,String category,String value,long accountId){}

    /** Usa a data original como âncora para recuperar o dia 31 após meses curtos. */
    static LocalDate proxima(LocalDate inicio,LocalDate atual,String frequencia){
        return switch(frequencia){
            case "ONCE" -> null;
            case "WEEKLY" -> atual.plusWeeks(1);
            case "MONTHLY" -> inicio.plusMonths(java.time.temporal.ChronoUnit.MONTHS.between(
                YearMonth.from(inicio),YearMonth.from(atual))+1);
            case "YEARLY" -> inicio.plusYears(atual.getYear()-inicio.getYear()+1L);
            default -> throw new IllegalArgumentException("Frequência inválida.");
        };
    }

    /** Lista regras da carteira atual, com as próximas ocorrências primeiro. */
    @GetMapping
    List<Regra> listar(){
        return regras("ORDER BY next_date NULLS LAST,description");
    }

    /** O complemento SQL vem exclusivamente dos métodos internos da agenda. */
    private List<Regra> regras(String filtro){
        return db.sql("SELECT * FROM schedule "+filtro).query((rs,i)->new Regra(
            rs.getObject("id",UUID.class),rs.getObject("first_date",LocalDate.class),
            rs.getObject("last_date",LocalDate.class),rs.getObject("next_date",LocalDate.class),
            rs.getString("frequency"),rs.getString("description"),rs.getString("category"),
            rs.getLong("cents"),rs.getLong("account_id"))).list();
    }

    /** Valida o lançamento e contabiliza a primeira parcela se já estiver vencida. */
    @PostMapping @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
    void criar(@RequestBody Pedido p){
        var item=new Ledger.Input(p.start(),p.category(),p.description(),null,p.value(),p.accountId())
            .validate(UUID.randomUUID(),0);
        LocalDate fim=null;
        try{
            if(p.end()!=null&&!p.end().isBlank()) fim=LocalDate.parse(p.end());
        }catch(DateTimeException ex){throw new IllegalArgumentException("Data final inválida.");}
        if(item.date().isBefore(hoje()) || (fim!=null&&(fim.isBefore(item.date())||fim.getYear()>9999)))
            throw new IllegalArgumentException("Use início a partir de hoje e fim igual ou posterior.");
        if(p.frequency()==null)throw new IllegalArgumentException("Informe a frequência.");
        proxima(item.date(),item.date(),p.frequency());
        if("13º salário".equals(item.category()) && (!Set.of(1,12).contains(item.date().getMonthValue())
            || !Set.of("ONCE","YEARLY").contains(p.frequency())))
            throw new IllegalArgumentException("Agende o 13º em dezembro ou janeiro, uma vez ou anualmente.");
        db.sql("INSERT INTO schedule(id,first_date,last_date,next_date,frequency,description,category,cents,account_id) VALUES(?,?,?,?,?,?,?,?,?)")
            .params(item.id(),item.date(),fim,item.date(),p.frequency(),item.description(),item.category(),item.cents(),item.accountId()).update();
        processar();
    }

    /** Mantém os lançamentos já efetivados ao remover uma regra. */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable UUID id){db.sql("DELETE FROM schedule WHERE id=?").param(id).update();}

    private LocalDate hoje(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}

    /** Bloqueia as regras até confirmar lançamentos e avanço da data na mesma transação. */
    @PostMapping("/sync") @Transactional
    public int processar(){
        int total=0;
        var hoje=hoje();
        for(var r:regras("WHERE next_date <= (now() AT TIME ZONE 'America/Sao_Paulo')::date ORDER BY id FOR UPDATE")){
            LocalDate dia=r.next();
            while(dia!=null&&!dia.isAfter(hoje)){
                ledger.insert(new Ledger.Input(dia.toString(),r.category(),r.description(),r.cents(),null,r.accountId())
                    .validate(UUID.randomUUID(),0));
                total++;
                dia=proxima(r.start(),dia,r.frequency());
                if(dia!=null && (dia.getYear()>9999 || r.end()!=null&&dia.isAfter(r.end())))dia=null;
            }
            db.sql("UPDATE schedule SET next_date=? WHERE id=?").param(dia).param(r.id()).update();
        }
        return total;
    }
}

@Component
@EnableScheduling
class RelogioAgenda {
    private final Agenda agenda;
    private final JdbcClient db;
    RelogioAgenda(Agenda agenda,JdbcClient db){this.agenda=agenda;this.db=db;}

    /** Retoma dias perdidos com o servidor desligado e limpa o contexto após cada carteira. */
    @Scheduled(initialDelay=60000,fixedDelay=60000)
    void executar(){
        for(long id:db.sql("SELECT id FROM public.finance_user WHERE senha IS NOT NULL").query(Long.class).list()){
            try{
                UsuarioBanco.ATUAL.set(id);
                agenda.processar();
            }catch(RuntimeException ex){
                org.slf4j.LoggerFactory.getLogger(Agenda.class).error("Falha na agenda da carteira {}. Nova tentativa em um minuto.",id);
            }finally{UsuarioBanco.ATUAL.remove();}
        }
    }
}

