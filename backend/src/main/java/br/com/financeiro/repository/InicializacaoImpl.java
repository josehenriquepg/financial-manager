package br.com.financeiro.repository;

import br.com.financeiro.UsuarioBanco;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
class InicializacaoImpl implements Inicializacao {
    private final JdbcTemplate jdbc;

    InicializacaoImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void prepararSchema(long id) {
        if (id != 1) {
            jdbc.execute((ConnectionCallback<Void>) conn -> {
                String nome = UsuarioBanco.schema(id);
                try (var st = conn.createStatement()) {
                    st.execute("CREATE SCHEMA IF NOT EXISTS " + nome);
                    st.execute("SET LOCAL search_path TO " + nome);
                    new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).populate(conn);
                }
                return null;
            });
        }
    }
}
