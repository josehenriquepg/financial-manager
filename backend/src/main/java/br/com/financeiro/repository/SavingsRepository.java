package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroSavings;
import br.com.financeiro.service.Ledger.Movement;
import br.com.financeiro.service.SavingsService.Evento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface SavingsRepository extends JpaRepository<RegistroSavings, Long>, Apoio {

    @Query(value = """
            SELECT coalesce(sum(cents), 0)
            FROM savings_movement
            WHERE movement_date <= :data
            """, nativeQuery = true)
    BigDecimal acumulado(@Param("data") LocalDate data);

    @Query(value = """
            SELECT cents
            FROM savings_goal
            """, nativeQuery = true)
    Optional<Long> meta();

    @Query(value = """
            SELECT id, movement_date, cents, gross_cents, iof_cents, ir_cents
            FROM savings_movement
            WHERE movement_date BETWEEN :inicio AND :fim
            ORDER BY movement_date DESC, id DESC
            """, nativeQuery = true)
    List<Object[]> movimentosDados(
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    default List<Movement> movimentos(LocalDate inicio, LocalDate fim) {
        return movimentosDados(inicio, fim).stream().map(r -> new Movement(
                        ((Number) r[0]).longValue(),
                        data(r[1]),
                        ((Number) r[2]).longValue(),
                        ((Number) r[3]).longValue(),
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).longValue())).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            LOCK TABLE ledger_entry, savings_movement IN SHARE ROW EXCLUSIVE MODE
            """, nativeQuery = true)
    int bloquear();

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO savings_movement(movement_date, cents, cdi_percent, gross_cents, iof_cents, ir_cents,
                account_id)
            VALUES (:dia, :valor, :percentual, :bruto, :iof, :ir, :conta)
            """, nativeQuery = true)
    int registrarDados(
            @Param("dia") LocalDate dia,
            @Param("valor") long valor,
            @Param("percentual") BigDecimal percentual,
            @Param("bruto") long bruto,
            @Param("iof") long iof,
            @Param("ir") long ir,
            @Param("conta") long conta);

    @Query(value = """
            SELECT currval(pg_get_serial_sequence('savings_movement', 'id'))
            """, nativeQuery = true)
    long registrarId();

    @Transactional
    default long registrar(LocalDate dia, long valor, BigDecimal percentual, long bruto, long iof, long ir, long conta) {
        registrarDados(dia, valor, percentual, bruto, iof, ir, conta);
        return registrarId();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO savings_goal(cents)
            VALUES (:valor)
            ON CONFLICT (singleton) DO UPDATE
            SET cents = excluded.cents
            """, nativeQuery = true)
    int definirMeta(@Param("valor") long valor);

    @Query(value = """
            SELECT id, movement_date, cents, cdi_percent, gross_cents, gross_cents-iof_cents-ir_cents
            FROM savings_movement
            WHERE movement_date <= :limite
            ORDER BY movement_date, id
            """, nativeQuery = true)
    List<Object[]> eventosDados(@Param("limite") LocalDate limite);

    default List<Evento> eventos(LocalDate limite) {
        return eventosDados(limite).stream().map(r -> new Evento(
                        ((Number) r[0]).longValue(),
                        data(r[1]),
                        ((Number) r[2]).longValue(),
                        (BigDecimal) r[3],
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).longValue())).toList();
    }
}
