package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroLedger;
import br.com.financeiro.service.Ledger.Entry;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface LedgerRepository extends JpaRepository<RegistroLedger, UUID>, Apoio {

    public record Total(String categoria, BigInteger valor) {}

    @Query(value = """
            SELECT category, sum(cents) AS total
            FROM ledger_entry
            WHERE entry_date <= :date
            GROUP BY category
            UNION ALL
            SELECT 'Rendimentos', coalesce(sum(gross_cents-iof_cents-ir_cents), 0)
            FROM savings_movement
            WHERE movement_date <= :date
            UNION ALL
            SELECT 'Rendimentos', coalesce(sum(cents), 0)
            FROM bank_change
            WHERE movement_date <= :date
            """, nativeQuery = true)
    List<Object[]> totaisAteDados(@Param("date") LocalDate date);

    default List<Total> totaisAte(LocalDate date) {
        return totaisAteDados(date).stream().map(r -> new Total(
                        (String) r[0],
                        ((BigDecimal) r[1]).toBigIntegerExact())).toList();
    }

    @Query(value = """
            SELECT coalesce(sum(cents), 0)
            FROM bank_change
            WHERE movement_date BETWEEN :inicio AND :fim
            """, nativeQuery = true)
    BigDecimal ajustesDados(
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    default BigInteger ajustes(YearMonth inicio,YearMonth mes) {
        return ajustesDados(inicio.atDay(1), mes.atEndOfMonth()).toBigIntegerExact();
    }

    default List<Entry> list(YearMonth month) {
        return list(month, month);
    }

    @Query(value = """
            SELECT id, entry_date, category, description, cents, version, account_id, managed
            FROM ledger_entry
            WHERE entry_date BETWEEN :inicio AND :fim
            ORDER BY entry_date DESC, created_at DESC, id
            """, nativeQuery = true)
    List<Object[]> listDados(
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    default List<Entry> list(YearMonth inicio,YearMonth month) {
        return listDados(inicio.atDay(1), month.atEndOfMonth()).stream().map(r -> new Entry(
                        (UUID) r[0],
                        data(r[1]),
                        (String) r[2],
                        cifra().ler("ledger_entry.description", (String) r[3]),
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).longValue(),
                        ((Number) r[6]).longValue(),
                        (Boolean) r[7])).toList();
    }

    @Query(value = """
            SELECT id, entry_date, category, description, cents, version, account_id, managed
            FROM ledger_entry
            WHERE id = :id
            """, nativeQuery = true)
    List<Object[]> findDados(@Param("id") UUID id);

    default Optional<Entry> find(UUID id) {
        return findDados(id).stream().findFirst().map(r -> new Entry(
                        (UUID) r[0],
                        data(r[1]),
                        (String) r[2],
                        cifra().ler("ledger_entry.description", (String) r[3]),
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).longValue(),
                        ((Number) r[6]).longValue(),
                        (Boolean) r[7]));
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO ledger_entry(entry_date, category, description, cents, account_id, id, managed)
            VALUES (:data, :categoria, :descricao, :valor, :conta, :id, :gerenciado)
            """, nativeQuery = true)
    int inserir(
            @Param("data") LocalDate data,
            @Param("categoria") String categoria,
            @Param("descricao") String descricao,
            @Param("valor") long valor,
            @Param("conta") long conta,
            @Param("id") UUID id,
            @Param("gerenciado") boolean gerenciado);

    @Transactional
    default Entry insert(Entry item) {
        inserir(item.date(), item.category(), cifra().gravar("ledger_entry.description", item.description()),
                item.cents(), item.accountId(), item.id(), item.managed());
        return find(item.id()).orElseThrow();
    }

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE ledger_entry
            SET entry_date = :data, category = :categoria, description = :descricao, cents = :valor, account_id = :conta,
                version = version + 1
            WHERE id = :id AND version = :versao AND NOT managed
            """, nativeQuery = true)
    int atualizar(
            @Param("data") LocalDate data,
            @Param("categoria") String categoria,
            @Param("descricao") String descricao,
            @Param("valor") long valor,
            @Param("conta") long conta,
            @Param("id") UUID id,
            @Param("versao") long versao);

    @Transactional
    default Optional<Entry> update(Entry item) {
        return atualizar(item.date(), item.category(), cifra().gravar("ledger_entry.description", item.description()),
                item.cents(), item.accountId(), item.id(), item.version()) == 1 ? find(item.id()) : Optional.empty();
    }

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM ledger_entry
            WHERE id = :id AND version = :version AND NOT managed
            """, nativeQuery = true)
    int deleteDados(
            @Param("id") UUID id,
            @Param("version") long version);

    default boolean delete(UUID id, long version) {
        return deleteDados(id, version) == 1;
    }
}
