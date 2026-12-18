package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import br.com.financeiro.service.Agenda.*;

@FunctionalInterface
public interface AgendaRepository extends RepositorioJdbc {

    default List<Regra> listar(boolean vencidas) {
        String filtro = vencidas
                ? "WHERE next_date <= (now() AT TIME ZONE 'America/Sao_Paulo')::date ORDER BY id FOR UPDATE"
                : "ORDER BY next_date NULLS LAST,description";
        return acesso().db().sql("SELECT * FROM schedule " + filtro).query((rs, i) -> new Regra(
                rs.getObject("id", UUID.class), rs.getObject("first_date", LocalDate.class),
                rs.getObject("last_date", LocalDate.class), rs.getObject("next_date", LocalDate.class),
                rs.getString("frequency"), rs.getString("description"), rs.getString("category"),
                rs.getLong("cents"), rs.getLong("account_id"))).list();
    }

    default int inserir(UUID id, LocalDate inicio, LocalDate fim, LocalDate proxima, String frequencia, String descricao, String categoria, long valor, long conta) {
        return acesso().db().sql("INSERT INTO schedule(id,first_date,last_date,next_date,frequency,description,category,cents,account_id) VALUES(?,?,?,?,?,?,?,?,?)")
                .params(id, inicio, fim, proxima, frequencia, descricao, categoria, valor, conta).update();
    }

    default int excluir(UUID id) {
        return acesso().db().sql("DELETE FROM schedule WHERE id=?").params(id).update();
    }

    default int avancar(LocalDate dia, UUID id) {
        return acesso().db().sql("UPDATE schedule SET next_date=? WHERE id=?").params(dia, id).update();
    }

    default List<Long> usuariosAtivos() {
        return acesso().db().sql("SELECT id FROM public.finance_user WHERE senha IS NOT NULL").query(Long.class).list();
    }
}
