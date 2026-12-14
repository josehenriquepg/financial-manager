package br.com.financeiro;

import br.com.financeiro.Ledger.Entry;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class LedgerRepository {
    private final JdbcClient db;
    private static final RowMapper<Entry> ROW = (rs, index) -> new Entry(
        rs.getObject("id", UUID.class), rs.getObject("entry_date", LocalDate.class),
        rs.getString("category"), rs.getString("description"), rs.getLong("cents"), rs.getLong("version"),rs.getLong("account_id"),rs.getBoolean("managed"));

    /** Recebe o cliente JDBC configurado para o PostgreSQL da aplicação. */
    LedgerRepository(JdbcClient db) {
        this.db = db;
    }

    /** Calcula receitas menos despesas até a data inclusiva, agrupando por categoria no banco.
     * As transferências são descontadas separadamente para preservar a classificação original. */
    java.math.BigInteger resultThrough(LocalDate date) {
        return db.sql("""
            SELECT category, sum(cents) AS total FROM ledger_entry
            WHERE entry_date <= ? GROUP BY category
            UNION ALL SELECT 'Rendimentos', coalesce(sum(gross_cents-iof_cents-ir_cents),0)
            FROM savings_movement WHERE movement_date <= ?
            UNION ALL SELECT 'Rendimentos', coalesce(sum(cents),0) FROM bank_change WHERE movement_date <= ?
            """).params(date,date,date).query((rs, i) -> {
                var total = rs.getBigDecimal("total").toBigIntegerExact();
                return switch (Ledger.CATEGORIES.get(rs.getString("category"))) {
                    case "Receita" -> total;
                    case "Despesa" -> total.negate();
                    default -> throw new IllegalStateException("Categoria inválida no banco.");
                };
            }).list().stream().reduce(java.math.BigInteger.ZERO, java.math.BigInteger::add);
    }

    /** Soma conciliações e aberturas. Transferências entre contas se anulam. */
    java.math.BigInteger ajustes(YearMonth inicio,YearMonth mes) {
        return db.sql("SELECT coalesce(sum(cents),0) FROM bank_change WHERE movement_date BETWEEN ? AND ?")
            .params(inicio.atDay(1),mes.atEndOfMonth()).query(java.math.BigDecimal.class).single().toBigIntegerExact();
    }

    /** Busca os lançamentos do período, começando pelos mais recentes. */
    List<Entry> list(YearMonth month) { return list(month,month); }

    /** Inclui todas as competências entre os extremos do intervalo. */
    List<Entry> list(YearMonth inicio,YearMonth month) {
        return db.sql("""
            SELECT * FROM ledger_entry WHERE entry_date BETWEEN ? AND ?
            ORDER BY entry_date DESC, created_at DESC, id
            """).params(inicio.atDay(1), month.atEndOfMonth()).query(ROW).list();
    }

    /** Localiza um lançamento pelo identificador, sem alterar os dados. */
    Optional<Entry> find(UUID id) {
        return db.sql("SELECT * FROM ledger_entry WHERE id = ?").param(id).query(ROW).optional();
    }

    /** Grava o lançamento e devolve a versão inicial atribuída pelo banco. */
    Entry insert(Entry item) {
        return db.sql("""
            INSERT INTO ledger_entry(id, entry_date, category, description, cents,account_id,managed)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING *
            """).params(item.id(), item.date(), item.category(), item.description(), item.cents(),item.accountId(),item.managed())
            .query(ROW).single();
    }

    /** Atualiza somente a versão consultada e devolve a nova versão se houver sucesso. */
    Optional<Entry> update(Entry item) {
        return db.sql("""
            UPDATE ledger_entry SET entry_date=?, category=?, description=?, cents=?, account_id=?, version=version+1
            WHERE id=? AND version=? AND NOT managed RETURNING *
            """).params(item.date(), item.category(), item.description(), item.cents(), item.accountId(),item.id(), item.version())
            .query(ROW).optional();
    }

    /** Exclui somente se o identificador e a versão ainda coincidirem. */
    boolean delete(UUID id, long version) {
        return db.sql("DELETE FROM ledger_entry WHERE id=? AND version=? AND NOT managed").params(id, version).update() == 1;
    }
}
