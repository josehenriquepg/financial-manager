package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import br.com.financeiro.service.Cartoes.*;

@FunctionalInterface
public interface CartoesRepository extends RepositorioJdbc {

    default List<Cartao> cartoes() {
        return acesso().db().sql("SELECT * FROM credit_card ORDER BY id").query((rs,i)->new Cartao(rs.getLong("id"),
            rs.getString("name"),rs.getString("color"),rs.getLong("limit_cents"),rs.getInt("closing_day"),
            rs.getInt("due_day"))).list();
    }

    default List<Long> bloquear(long id) {
        return acesso().db().sql("SELECT id FROM credit_card WHERE id=? FOR UPDATE").params(id).query(Long.class).list();
    }

    default List<Item> itens(long id) {
        return acesso().db().sql("""
            SELECT i.*,c.description,c.category,c.recurring,c.active FROM card_item i
            JOIN card_charge c ON c.id=i.charge_id WHERE c.card_id=? ORDER BY i.due_date,i.purchase_date,i.id
            """).params(id).query((rs,i)->new Item(rs.getLong("id"),rs.getLong("charge_id"),rs.getString("description"),
                rs.getString("category"),rs.getObject("purchase_date",LocalDate.class),rs.getObject("due_date",LocalDate.class),
                rs.getInt("seq"),rs.getInt("parts"),rs.getLong("cents"),rs.getLong("paid"),rs.getBoolean("refunded"),
                rs.getBoolean("recurring"),rs.getBoolean("active"))).list();
    }

    default long criar(String nome, String cor, long limite, int fechamento, int vencimento) {
        return acesso().db().sql("INSERT INTO credit_card(name,color,limit_cents,closing_day,due_day) VALUES (?,?,?,?,?) RETURNING id")
            .params(nome, cor, limite, fechamento, vencimento).query(Long.class).single();
    }

    default long compra(long id, String descricao, String categoria, LocalDate data, boolean recorrente) {
        return acesso().db().sql("""
            INSERT INTO card_charge(card_id,description,category,purchased,recurring)
            VALUES(?,?,?,?,?) RETURNING id
            """).params(id, descricao, categoria, data, recorrente).query(Long.class).single();
    }

    default int parcela(long compra, int numero, int parcelas, LocalDate data, LocalDate vencimento, long valor) {
        return acesso().db().sql("INSERT INTO card_item(charge_id,seq,parts,purchase_date,due_date,cents) VALUES (?,?,?,?,?,?)")
                .params(compra, numero, parcelas, data, vencimento, valor).update();
    }

    default int pagar(long valor, long item) {
        return acesso().db().sql("UPDATE card_item SET paid=paid+? WHERE id=?").params(valor, item).update();
    }

    default int estornar(long item) {
        return acesso().db().sql("UPDATE card_item SET refunded=true WHERE id=?").params(item).update();
    }

    default int antecipar(LocalDate vencimento, long item) {
        return acesso().db().sql("UPDATE card_item SET due_date=? WHERE id=?").params(vencimento, item).update();
    }

    default int cancelar(long id, long compra) {
        return acesso().db().sql("UPDATE card_charge SET active=false WHERE card_id=? AND id=? AND recurring AND active")
            .params(id, compra).update();
    }

    default int cancelarFuturas(long compra, LocalDate data) {
        return acesso().db().sql("UPDATE card_item SET refunded=true WHERE charge_id=? AND purchase_date>?").params(compra, data).update();
    }
}
