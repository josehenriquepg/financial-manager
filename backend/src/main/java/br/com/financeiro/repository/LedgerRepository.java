package br.com.financeiro.repository;

import br.com.financeiro.service.Ledger.Entry;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;

@FunctionalInterface
public interface LedgerRepository extends RepositorioJdbc {
    RowMapper<Entry> ROW = (rs, index) -> new Entry(
        rs.getObject("id", UUID.class), rs.getObject("entry_date", LocalDate.class),
        rs.getString("category"), rs.getString("description"), rs.getLong("cents"), rs.getLong("version"),rs.getLong("account_id"),rs.getBoolean("managed"));

    public record Total(String categoria, java.math.BigInteger valor) {}

    default List<Total> totaisAte(LocalDate date) {
        return acesso().db().sql("""
            SELECT category, sum(cents) AS total FROM ledger_entry
            WHERE entry_date <= ? GROUP BY category
            UNION ALL SELECT 'Rendimentos', coalesce(sum(gross_cents-iof_cents-ir_cents),0)
            FROM savings_movement WHERE movement_date <= ?
            UNION ALL SELECT 'Rendimentos', coalesce(sum(cents),0) FROM bank_change WHERE movement_date <= ?
            """).params(date,date,date).query((rs, i) -> new Total(
                rs.getString("category"), rs.getBigDecimal("total").toBigIntegerExact())).list();
    }

    /** Soma conciliações e aberturas. Transferências entre contas se anulam. */
    default java.math.BigInteger ajustes(YearMonth inicio,YearMonth mes) {
        return acesso().db().sql("SELECT coalesce(sum(cents),0) FROM bank_change WHERE movement_date BETWEEN ? AND ?")
            .params(inicio.atDay(1),mes.atEndOfMonth()).query(java.math.BigDecimal.class).single().toBigIntegerExact();
    }

    /** Busca os lançamentos do período, começando pelos mais recentes. */
    default List<Entry> list(YearMonth month) { return list(month,month); }

    /** Inclui todas as competências entre os extremos do intervalo. */
    default List<Entry> list(YearMonth inicio,YearMonth month) {
        return acesso().db().sql("""
            SELECT * FROM ledger_entry WHERE entry_date BETWEEN ? AND ?
            ORDER BY entry_date DESC, created_at DESC, id
            """).params(inicio.atDay(1), month.atEndOfMonth()).query(ROW).list();
    }

    /** Localiza um lançamento pelo identificador, sem alterar os dados. */
    default Optional<Entry> find(UUID id) {
        return acesso().db().sql("SELECT * FROM ledger_entry WHERE id = ?").param(id).query(ROW).optional();
    }

    /** Grava o lançamento e devolve a versão inicial atribuída pelo banco. */
    default Entry insert(Entry item) {
        return acesso().db().sql("""
            INSERT INTO ledger_entry(id, entry_date, category, description, cents,account_id,managed)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *
            """).params(item.id(), item.date(), item.category(), item.description(), item.cents(),item.accountId(),item.managed())
            .query(ROW).single();
    }

    /** Atualiza somente a versão consultada e devolve a nova versão se houver sucesso. */
    default Optional<Entry> update(Entry item) {
        return acesso().db().sql("""
            UPDATE ledger_entry SET entry_date=?, category=?, description=?, cents=?, account_id=?, version=version+1
            WHERE id=? AND version=? AND NOT managed RETURNING *
            """).params(item.date(), item.category(), item.description(), item.cents(), item.accountId(),item.id(), item.version())
            .query(ROW).optional();
    }

    /** Exclui somente se o identificador e a versão ainda coincidirem. */
    default boolean delete(UUID id, long version) {
        return acesso().db().sql("DELETE FROM ledger_entry WHERE id=? AND version=? AND NOT managed").params(id, version).update() == 1;
    }
}
