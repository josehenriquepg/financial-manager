package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import br.com.financeiro.service.Ledger.*;
import br.com.financeiro.service.SavingsService.*;
import java.math.BigDecimal;

@FunctionalInterface
public interface SavingsRepository extends RepositorioJdbc {

    default BigDecimal acumulado(LocalDate data) {
        return acesso().db().sql("SELECT coalesce(sum(cents),0) FROM savings_movement WHERE movement_date <= ?")
            .params(data).query(java.math.BigDecimal.class).single();
    }

    default Optional<Long> meta() {
        return acesso().db().sql("SELECT cents FROM savings_goal").query(Long.class).optional();
    }

    default List<Movement> movimentos(LocalDate inicio, LocalDate fim) {
        return acesso().db().sql("""
            SELECT id, movement_date, cents, gross_cents, iof_cents, ir_cents FROM savings_movement
            WHERE movement_date BETWEEN ? AND ? ORDER BY movement_date DESC, id DESC
            """).params(inicio, fim).query((rs, i) -> new Movement(rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getLong(3),
                rs.getLong(4), rs.getLong(5), rs.getLong(6))).list();
    }

    default int bloquear() {
        return acesso().db().sql("LOCK TABLE ledger_entry, savings_movement IN SHARE ROW EXCLUSIVE MODE").update();
    }

    default long registrar(LocalDate dia, long valor, BigDecimal percentual, long bruto, long iof, long ir, long conta) {
        return acesso().db().sql("""
            INSERT INTO savings_movement(movement_date, cents, cdi_percent, gross_cents, iof_cents, ir_cents, account_id)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
            """)
            .params(dia, valor, percentual, bruto, iof, ir, conta).query(Long.class).single();
    }

    default int definirMeta(long valor) {
        return acesso().db().sql("""
            INSERT INTO savings_goal(cents) VALUES (?)
            ON CONFLICT (singleton) DO UPDATE SET cents = excluded.cents
            """).params(valor).update();
    }

    default List<Evento> eventos(LocalDate limite) {
        return acesso().db().sql("""
            SELECT id, movement_date, cents, cdi_percent, gross_cents, gross_cents-iof_cents-ir_cents FROM savings_movement
            WHERE movement_date <= ? ORDER BY movement_date, id
            """).params(limite).query((rs, i) -> new Evento(rs.getLong(1),
                rs.getObject(2, LocalDate.class), rs.getLong(3), rs.getBigDecimal(4), rs.getLong(5), rs.getLong(6))).list();
    }
}
