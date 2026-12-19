package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroPlanejamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
public interface PlanejamentoRepository extends JpaRepository<RegistroPlanejamento, UUID>, Apoio {

    public record Movimento(LocalDate data,String categoria,long total) {}

    public record Registro(UUID id,String tipo,String nome,LocalDate data,long alvo,long guardado,long versao) {}

    @Query(value = """
            SELECT cast(date_trunc('month', entry_date) as date) AS periodo, category, sum(cents) AS total
            FROM ledger_entry
            WHERE entry_date BETWEEN :de AND :ate
            GROUP BY 1, 2
            UNION ALL
            SELECT cast(date_trunc('month', movement_date) as date), 'Rendimentos',
                sum(gross_cents-iof_cents-ir_cents)
            FROM savings_movement
            WHERE movement_date BETWEEN :de AND :ate
            GROUP BY 1
            """, nativeQuery = true)
    List<Object[]> movimentosDados(
            @Param("de") LocalDate de,
            @Param("ate") LocalDate ate);

    default List<Movimento> movimentos(LocalDate de, LocalDate ate) {
        return movimentosDados(de, ate).stream().map(r -> new Movimento(
                        data(r[0]),
                        (String) r[1],
                        ((BigDecimal) r[2]).longValueExact())).toList();
    }

    @Query(value = """
            SELECT id, kind, label, period, target, saved, version
            FROM financial_plan
            WHERE kind = 'goal' OR period = :periodo
            ORDER BY kind, period, label
            """, nativeQuery = true)
    List<Object[]> planosDados(@Param("periodo") LocalDate periodo);

    default List<Registro> planos(LocalDate periodo) {
        return planosDados(periodo).stream().map(r -> new Registro(
                        (UUID) r[0],
                        (String) r[1],
                        (String) r[2],
                        data(r[3]),
                        ((Number) r[4]).longValue(),
                        ((Number) r[5]).longValue(),
                        ((Number) r[6]).longValue())).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO financial_plan(id, kind, label, period, target, saved)
            VALUES (:id, :tipo, :nome, :data, :alvo, :valor)
            """, nativeQuery = true)
    int criar(
            @Param("id") UUID id,
            @Param("tipo") String tipo,
            @Param("nome") String nome,
            @Param("data") LocalDate data,
            @Param("alvo") long alvo,
            @Param("valor") long valor);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE financial_plan
            SET label = :nome, period = :data, target = :alvo, saved = :valor, version = version + 1
            WHERE id = :id AND version = :versao AND kind = :tipo
            """, nativeQuery = true)
    int editar(
            @Param("nome") String nome,
            @Param("data") LocalDate data,
            @Param("alvo") long alvo,
            @Param("valor") long valor,
            @Param("id") UUID id,
            @Param("versao") long versao,
            @Param("tipo") String tipo);

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM financial_plan
            WHERE id = :id AND version = :versao
            """, nativeQuery = true)
    int excluir(
            @Param("id") UUID id,
            @Param("versao") long versao);
}
