package br.com.financeiro.repository;

import br.com.financeiro.UsuarioBanco;

import br.com.financeiro.service.Sessao.*;
import java.util.*;
import java.sql.*;
import org.springframework.jdbc.core.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@FunctionalInterface
public interface SessaoRepository extends RepositorioJdbc {

    default List<Long> adicionais() {
        return acesso().db().sql("SELECT id FROM public.finance_user WHERE id>1").query(Long.class).list();
    }

    default void preparar(long id) {
        acesso().jdbc().execute((ConnectionCallback<Void>) conn -> {
            preparar(conn,id);
            return null;
        });
    }

    /** Cria ou atualiza as tabelas financeiras de um usuário adicional dentro da transação. */
    private static void preparar(Connection conn,long id) throws SQLException {
        if(id==1) return;
        var nome=UsuarioBanco.schema(id);
        try(var st=conn.createStatement()) {
            st.execute("CREATE SCHEMA IF NOT EXISTS "+nome);
            st.execute("SET LOCAL search_path TO "+nome);
            new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).populate(conn);
        }
    }

    default boolean primeiro() {
        return acesso().db().sql("SELECT EXISTS(SELECT 1 FROM public.finance_user WHERE id=1 AND senha IS NULL)").query(Boolean.class).single();
    }

    default int bloquearUsuarios() {
        return acesso().db().sql("LOCK TABLE public.finance_user IN EXCLUSIVE MODE").update();
    }

    default long proximoId() {
        return acesso().db().sql("SELECT coalesce(max(id),0)+1 FROM public.finance_user").query(Long.class).single();
    }

    default long contarEmail(String email) {
        return acesso().db().sql("SELECT count(*) FROM public.finance_user WHERE email=?").params(email).query(Long.class).single();
    }

    default int ativar(String nome, String email, byte[] salt, byte[] hash) {
        return acesso().db().sql("UPDATE public.finance_user SET nome=?,email=?,salt=?,senha=? WHERE id=1 AND senha IS NULL")
                .params(nome, email, salt, hash).update();
    }

    default int cadastrar(long id, String nome, String email, byte[] salt, byte[] hash) {
        return acesso().db().sql("INSERT INTO public.finance_user(id,nome,email,salt,senha) VALUES (?,?,?,?,?)")
                .params(id, nome, email, salt, hash).update();
    }

    default Optional<Credencial> credencial(String e) {
        return acesso().db().sql("SELECT * FROM public.finance_user WHERE email=?").params(e).query((rs,i)->new Credencial(new Usuario(rs.getLong("id"),rs.getString("nome"),e),
                rs.getBytes("salt"),rs.getBytes("senha"))).optional();
    }

    default List<Usuario> usuarios() {
        return acesso().db().sql("SELECT id,nome,email FROM public.finance_user ORDER BY id")
            .query((rs,i)->new Usuario(rs.getLong(1),rs.getString(2),rs.getString(3))).list();
    }
}
