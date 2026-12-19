package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.Chave;
import br.com.financeiro.repository.Modelos.RegistroRelatorios;
import br.com.financeiro.service.AnaliseMensal.Metricas;
import br.com.financeiro.service.AnaliseMensal.Relatorio;
import br.com.financeiro.service.Relatorios.Origem;
import br.com.financeiro.service.Relatorios.Registro;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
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
public interface RelatoriosRepository extends JpaRepository<RegistroRelatorios, Chave>, Apoio {

    private Registro ler(Object[] r) {
        return new Registro(YearMonth.from(data(r[0])).toString(), Origem.valueOf((String) r[1]),
                Instant.parse((String) r[2]), json().readValue((String) r[3], Metricas.class),
                json().readValue((String) r[4], Relatorio.class));
    }

    @Query(value = """
            SELECT DISTINCT ON (periodo, origem) periodo, origem, to_char(criado AT TIME ZONE 'UTC',
                'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') AS instante, cast(metricas as text) AS metricas, cast(relatorio as text) AS relatorio
            FROM financial_report
            WHERE usuario = :usuario
            ORDER BY periodo DESC, origem, criado DESC
            """, nativeQuery = true)
    List<Object[]> listar(@Param("usuario") String usuario);

    default List<Registro> historico(String usuario) {
        return listar(usuario).stream().map(this::ler).toList();
    }

    @Query(value = """
            SELECT periodo, origem, to_char(criado AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') AS
                instante, cast(metricas as text) AS metricas, cast(relatorio as text) AS relatorio
            FROM financial_report
            WHERE usuario = :usuario AND periodo = :mes AND origem = :origem AND assinatura = :hash
            """, nativeQuery = true)
    List<Object[]> consultar(
            @Param("usuario") String usuario,
            @Param("mes") LocalDate mes,
            @Param("origem") String origem,
            @Param("hash") String hash);

    default Optional<Registro> buscar(String usuario, LocalDate mes, String origem, String hash) {
        return consultar(usuario, mes, origem, hash).stream().findFirst().map(this::ler);
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO financial_report(usuario, periodo, origem, assinatura, metricas, relatorio)
            VALUES (:usuario, :mes, :origem, :hash, cast(:dados as jsonb), cast(:resultado as jsonb))
            """, nativeQuery = true)
    int inserir(
            @Param("usuario") String usuario,
            @Param("mes") LocalDate mes,
            @Param("origem") String origem,
            @Param("hash") String hash,
            @Param("dados") String dados,
            @Param("resultado") String resultado);

    @Transactional
    default Registro salvar(String usuario, LocalDate mes, String origem, String hash, String dados, String resultado) {
        inserir(usuario, mes, origem, hash, dados, resultado);
        return buscar(usuario, mes, origem, hash).orElseThrow();
    }
}
