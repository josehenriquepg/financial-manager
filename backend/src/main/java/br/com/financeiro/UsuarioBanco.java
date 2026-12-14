package br.com.financeiro;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.*;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration
class UsuarioBanco {
    static final ThreadLocal<Long> ATUAL = new ThreadLocal<>();

    /** O primeiro usuário mantém o schema original. Nenhum nome de schema vem da requisição. */
    static String schema(long id) {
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
        ds.setJdbcUrl(url);
        ds.setUsername(user);
        ds.setPassword(password);
        ds.setSchema("public");
        return ds;
    }

    /** Cria ou atualiza as tabelas financeiras de um usuário adicional dentro da transação. */
    static void preparar(Connection conn,long id) throws SQLException {
        if(id==1) return;
        var nome=schema(id);
        try(var st=conn.createStatement()) {
            st.execute("CREATE SCHEMA IF NOT EXISTS "+nome);
            st.execute("SET LOCAL search_path TO "+nome);
            new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).populate(conn);
        }
    }

    /** Reaplica o esquema idempotente às carteiras adicionais na inicialização. */
    @Bean
    ApplicationRunner atualizarUsuarios(DataSource ds, JdbcClient db) {
        return args -> {
            for(var id:db.sql("SELECT id FROM public.finance_user WHERE id>1").query(Long.class).list()){
                try(var conn=ds.getConnection()){
                    conn.setAutoCommit(false);
                    preparar(conn,id);
                    conn.commit();
                }
            }
        };
    }
}
