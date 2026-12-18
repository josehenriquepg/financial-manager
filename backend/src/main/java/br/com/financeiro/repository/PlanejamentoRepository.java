package br.com.financeiro.repository;

import java.time.*;
import java.util.*;

@FunctionalInterface
public interface PlanejamentoRepository extends RepositorioJdbc {

    public record Movimento(LocalDate data,String categoria,long total) {}
    public record Registro(UUID id,String tipo,String nome,LocalDate data,long alvo,long guardado,long versao) {}

    default List<Movimento> movimentos(LocalDate de, LocalDate ate) {
        return acesso().db().sql("""
            SELECT date_trunc('month',entry_date)::date AS periodo, category, sum(cents) AS total
            FROM ledger_entry WHERE entry_date BETWEEN ? AND ? GROUP BY 1,2
            UNION ALL
            SELECT date_trunc('month',movement_date)::date, 'Rendimentos', sum(gross_cents-iof_cents-ir_cents)
            FROM savings_movement WHERE movement_date BETWEEN ? AND ? GROUP BY 1
            """).params(de,ate,de,ate)
            .query((rs,i)->new Movimento(rs.getDate(1).toLocalDate(),rs.getString(2),
                    rs.getBigDecimal(3).longValueExact())).list();
    }

    default List<Registro> planos(LocalDate periodo) {
        return acesso().db().sql("SELECT * FROM financial_plan WHERE kind='goal' OR period=? ORDER BY kind,period,label")
            .params(periodo).query((rs,i)->new Registro(rs.getObject("id",UUID.class),
                    rs.getString("kind"),rs.getString("label"),rs.getDate("period").toLocalDate(),
                    rs.getLong("target"),rs.getLong("saved"),rs.getLong("version"))).list();
    }

    default int criar(UUID id, String tipo, String nome, LocalDate data, long alvo, long valor) {
        return acesso().db().sql("INSERT INTO financial_plan(id,kind,label,period,target,saved) VALUES(?,?,?,?,?,?)")
                .params(id, tipo, nome, data, alvo, valor).update();
    }

    default int editar(String nome, LocalDate data, long alvo, long valor, UUID id, long versao, String tipo) {
        return acesso().db().sql("UPDATE financial_plan SET label=?,period=?,target=?,saved=?,version=version+1 WHERE id=? AND version=? AND kind=?")
                .params(nome, data, alvo, valor, id, versao, tipo).update();
    }

    default int excluir(UUID id, long versao) {
        return acesso().db().sql("DELETE FROM financial_plan WHERE id=? AND version=?").params(id, versao).update();
    }
}
