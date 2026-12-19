package br.com.financeiro;

import br.com.financeiro.service.Sessao;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 *
 * @author josé henrique
 */
@Configuration
public class UsuarioBanco {
    private static final ThreadLocal<Long> ATUAL = new ThreadLocal<>();

    public static long atual() {
        var id = ATUAL.get();
        if (id == null) throw new IllegalStateException("Sessão ausente.");
        return id;
    }

    public static void selecionar(long id) { ATUAL.set(id); }
    public static void limpar() { ATUAL.remove(); }

    /** O primeiro usuário mantém o schema original. Nenhum nome de schema vem da requisição. */
    public static String schema(long id) {
        if (id<1) throw new IllegalArgumentException("Usuário inválido.");
        return id==1 ? "public" : "finance_"+id;
    }

    /** Define explicitamente o schema em cada empréstimo do pool, inclusive nas transações. */
    @Bean(destroyMethod="close")
    HikariDataSource dataSource(@Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String user,@Value("${spring.datasource.password}") String password) {
        var ds=new HikariDataSource(){
            @Override public Connection getConnection() throws SQLException {
                var conn=super.getConnection();
                try {
                    var id=ATUAL.get();
                    conn.setSchema(id==null ? "public" : schema(id));
                    return conn;
                } catch(SQLException ex) {conn.close(); throw ex;}
            }
        };
        ds.addDataSourceProperty("logServerErrorDetail", "false");
        ds.setJdbcUrl(url);
        ds.setUsername(user);
        ds.setPassword(password);
        ds.setSchema("public");
        return ds;
    }

    @Bean
    ApplicationRunner atualizarUsuarios(Sessao sessao) {
        return args -> {
            sessao.inicializar(1);
            for (long id : sessao.adicionais()) sessao.inicializar(id);
        };
    }
}
