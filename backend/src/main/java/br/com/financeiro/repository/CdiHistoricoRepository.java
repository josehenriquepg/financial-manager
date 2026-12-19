package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroCdiHistorico;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface CdiHistoricoRepository extends JpaRepository<RegistroCdiHistorico, LocalDate>, Apoio {

    @Query(value = """
            SELECT rate_date, percent_day
            FROM cdi_daily
            WHERE rate_date >= :inicio AND rate_date < :fim
            """, nativeQuery = true)
    List<Object[]> taxasDados(
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    default List<Map.Entry<LocalDate, BigDecimal>> taxas(LocalDate inicio, LocalDate fim) {
        return taxasDados(inicio, fim).stream().map(r -> Map.entry(
                        data(r[0]),
                        (BigDecimal) r[1])).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO cdi_daily(rate_date, percent_day)
            VALUES (:data, :taxa)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int guardar(
            @Param("data") LocalDate data,
            @Param("taxa") BigDecimal taxa);
}
