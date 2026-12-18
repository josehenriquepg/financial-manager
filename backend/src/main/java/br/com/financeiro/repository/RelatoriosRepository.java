package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import br.com.financeiro.service.Relatorios.*;
import br.com.financeiro.service.AnaliseMensal.*;

@FunctionalInterface
public interface RelatoriosRepository extends RepositorioJdbc {
    String COLUNAS = "periodo, origem, criado, metricas, relatorio";

    /** Reconstrói a fotografia original, sem recalcular o patrimônio histórico. */
    private Registro ler(java.sql.ResultSet rs,int linha) throws java.sql.SQLException {
        return new Registro(YearMonth.from(rs.getObject(1,LocalDate.class)).toString(),
            Origem.valueOf(rs.getString(2)),rs.getTimestamp(3).toInstant(),
            acesso().json().readValue(rs.getString(4),Metricas.class),acesso().json().readValue(rs.getString(5),Relatorio.class));
    }

    default List<Registro> historico(String usuario) {
        return acesso().db().sql("SELECT DISTINCT ON (periodo,origem) "+COLUNAS+
            " FROM financial_report WHERE usuario=? ORDER BY periodo DESC,origem,criado DESC")
            .params(usuario).query(this::ler).list();
    }

    default Optional<Registro> buscar(String usuario, LocalDate mes, String origem, String hash) {
        return acesso().db().sql("SELECT "+COLUNAS+" FROM financial_report WHERE usuario=? AND periodo=? AND origem=? AND assinatura=?")
            .params(usuario, mes, origem, hash).query(this::ler).optional();
    }

    default Registro salvar(String usuario, LocalDate mes, String origem, String hash, String dados, String resultado) {
        return acesso().db().sql("""
            INSERT INTO financial_report(usuario,periodo,origem,assinatura,metricas,relatorio)
            VALUES (?,?,?,?,cast(? as jsonb),cast(? as jsonb))
            RETURNING periodo,origem,criado,metricas,relatorio
            """).params(usuario, mes, origem, hash, dados, resultado).query(this::ler).single();
    }
}
