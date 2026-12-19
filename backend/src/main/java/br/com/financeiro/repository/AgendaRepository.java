package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroAgenda;
import br.com.financeiro.service.Agenda.Regra;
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
public interface AgendaRepository extends JpaRepository<RegistroAgenda, UUID>, Apoio {

    @Query(value = """
            SELECT id, first_date, last_date, next_date, frequency, description, category, cents, account_id
            FROM schedule
            WHERE next_date <= cast(now() AT TIME ZONE 'America/Sao_Paulo' as date)
            ORDER BY id FOR UPDATE
            """, nativeQuery = true)
    List<Object[]> vencidas();

    @Query(value = """
            SELECT id, first_date, last_date, next_date, frequency, description, category, cents, account_id
            FROM schedule
            ORDER BY next_date NULLS LAST, description
            """, nativeQuery = true)
    List<Object[]> todas();

    default List<Regra> listar(boolean vencidas) {
        return (vencidas ? vencidas() : todas()).stream().map(r -> new Regra(
                        (UUID) r[0],
                        data(r[1]),
                        data(r[2]),
                        data(r[3]),
                        (String) r[4],
                        cifra().ler("schedule.description", (String) r[5]),
                        (String) r[6],
                        ((Number) r[7]).longValue(),
                        ((Number) r[8]).longValue())).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO schedule(id, first_date, last_date, next_date, frequency, description, category, cents,
                account_id)
            VALUES (:id, :inicio, :fim, :proxima, :frequencia, :descricao, :categoria, :valor, :conta)
            """, nativeQuery = true)
    int inserirDados(
            @Param("id") UUID id,
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim,
            @Param("proxima") LocalDate proxima,
            @Param("frequencia") String frequencia,
            @Param("descricao") String descricao,
            @Param("categoria") String categoria,
            @Param("valor") long valor,
            @Param("conta") long conta);

    default int inserir(UUID id, LocalDate inicio, LocalDate fim, LocalDate proxima, String frequencia, String descricao, String categoria, long valor, long conta) {
        return inserirDados(id, inicio, fim, proxima, frequencia, cifra().gravar("schedule.description", descricao), categoria, valor, conta);
    }

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM schedule
            WHERE id = :id
            """, nativeQuery = true)
    int excluir(@Param("id") UUID id);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE schedule
            SET next_date = :dia
            WHERE id = :id
            """, nativeQuery = true)
    int avancar(
            @Param("dia") LocalDate dia,
            @Param("id") UUID id);

    @Query(value = """
            SELECT id
            FROM public.finance_user
            WHERE senha IS NOT NULL
            """, nativeQuery = true)
    List<Long> usuariosAtivos();
}
