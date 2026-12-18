package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import br.com.financeiro.service.Contas.*;
import java.math.BigInteger;

@FunctionalInterface
public interface ContasRepository extends RepositorioJdbc {

    public record CadastroConta(long id,String nome,String banco,String tipo,String cor) {}
    public record Total(String categoria,BigInteger valor) {}

    default Optional<String> bloquear(long id) {
        return acesso().db().sql("SELECT name FROM bank_account WHERE id=? FOR UPDATE").params(id).query(String.class)
            .optional();
    }

    default List<Total> totais(long id, LocalDate ate) {
        return acesso().db().sql("""
            SELECT category, sum(cents) FROM ledger_entry WHERE account_id=? AND entry_date<=? GROUP BY category
            UNION ALL SELECT 'Rendimentos',coalesce(sum(gross_cents-iof_cents-ir_cents-cents),0)
              FROM savings_movement WHERE account_id=? AND movement_date<=?
            UNION ALL SELECT 'Rendimentos',coalesce(sum(cents),0) FROM bank_change WHERE account_id=? AND movement_date<=?
            """).params(id,ate,id,ate,id,ate).query((rs,i)->new Total(rs.getString(1),rs.getBigDecimal(2).toBigIntegerExact())).list();
    }

    default List<CadastroConta> contas() {
        return acesso().db().sql("SELECT * FROM bank_account ORDER BY id").query((rs,i)->new CadastroConta(rs.getLong("id"),rs.getString("name"),
                rs.getString("bank"),rs.getString("kind"),rs.getString("color"))).list();
    }

    default List<Mudanca> extrato(LocalDate inicio, LocalDate fim) {
        return acesso().db().sql("SELECT * FROM bank_change WHERE movement_date BETWEEN ? AND ? ORDER BY movement_date DESC,id DESC")
            .params(inicio, fim).query((rs,i)->new Mudanca(rs.getLong("account_id"),
                rs.getObject("movement_date",LocalDate.class),rs.getString("description"),rs.getLong("cents"))).list();
    }

    default long criar(String nome, String banco, String tipo, String cor) {
        return acesso().db().sql("INSERT INTO bank_account(name,bank,kind,color) VALUES (?,?,?,?) RETURNING id")
            .params(nome, banco, tipo, cor).query(Long.class).single();
    }

    default int editar(String nome, String banco, String tipo, String cor, long id) {
        return acesso().db().sql("UPDATE bank_account SET name=?,bank=?,kind=?,color=? WHERE id=?")
            .params(nome, banco, tipo, cor, id).update();
    }

    default int movimentar(long id, LocalDate data, String descricao, long valor, UUID ref) {
        return acesso().db().sql("INSERT INTO bank_change(account_id,movement_date,description,cents,transfer_id) VALUES (?,?,?,?,?)")
            .params(id, data, descricao, valor, ref).update();
    }
}
