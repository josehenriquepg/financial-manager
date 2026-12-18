package br.com.financeiro.repository;

import java.time.*;
import java.util.*;

@FunctionalInterface
public interface ExtratoRepository extends RepositorioJdbc {

    default Optional<Long> conta(long conta, boolean gravar) {
        return acesso().db().sql("SELECT id FROM bank_account WHERE id=?"+(gravar?" FOR UPDATE":""))
            .param(conta).query(Long.class).optional();
    }

    default boolean vinculado(long conta, String chave) {
        return acesso().db().sql("SELECT EXISTS(SELECT 1 FROM statement_link WHERE account_id=? AND fingerprint=?)")
                .params(conta, chave).query(Boolean.class).single();
    }

    default List<String> categorias(long conta, LocalDate data, long valor, String descricao, boolean identificado) {
        return acesso().db().sql("""
                SELECT e.category FROM ledger_entry e LEFT JOIN statement_link s ON s.entry_id=e.id
                WHERE e.account_id=? AND e.entry_date=? AND e.cents=? AND lower(e.description)=lower(?)
                AND (NOT ? OR s.fingerprint IS NULL OR s.fingerprint NOT LIKE 'ofx:%')
                """).params(conta, data, valor, descricao, identificado).query(String.class).list();
    }

    default int vincular(UUID id, long conta, String chave) {
        return acesso().db().sql("INSERT INTO statement_link(entry_id,account_id,fingerprint) VALUES(?,?,?)")
                    .params(id, conta, chave).update();
    }
}
