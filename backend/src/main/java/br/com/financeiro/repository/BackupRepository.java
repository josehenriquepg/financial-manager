package br.com.financeiro.repository;

import java.util.*;
import br.com.financeiro.service.Backup.*;

@FunctionalInterface
public interface BackupRepository extends RepositorioJdbc {

    // Ordem respeita as chaves estrangeiras. Dados de acesso e outros schemas ficam fora do arquivo.
    default List<String> tabelas() {
        return List.of("bank_account", "bank_change", "ledger_entry",
            "savings_movement", "savings_goal", "cdi_daily", "investment_asset", "allocation_target",
            "financial_report", "credit_card", "card_charge", "card_item", "financial_plan", "schedule", "statement_link");

    }

    public record Senha(byte[] salt,byte[] hash) {}

    default void restaurar(Map<String,String> dados) {
        acesso().db().sql("TRUNCATE " + String.join(",", tabelas()) + " RESTART IDENTITY").update();
        for (String tabela : tabelas()) {
            String campos = acesso().db().sql("""
                SELECT string_agg(quote_ident(column_name),',' ORDER BY ordinal_position)
                FROM information_schema.columns WHERE table_schema=current_schema()
                AND table_name=? AND is_generated='NEVER'
                """).param(tabela).query(String.class).single();
            acesso().db().sql("INSERT INTO " + tabela + " (" + campos + ") OVERRIDING SYSTEM VALUE SELECT " + campos
                    + " FROM jsonb_populate_recordset(NULL::" + tabela + ",?::jsonb)").param(dados.get(tabela)).update();
            if (Set.of("bank_account", "bank_change", "savings_movement", "credit_card", "card_charge", "card_item").contains(tabela)) {
                long proximo = acesso().db().sql("SELECT greatest(coalesce(max(id),0),0)+1 FROM " + tabela).query(Long.class).single();
                acesso().db().sql("ALTER TABLE " + tabela + " ALTER COLUMN id RESTART WITH " + proximo).update();
            }
        }
    }

    default Senha credencial(long id) {
        return acesso().db().sql("SELECT salt,senha FROM public.finance_user WHERE id=?")
                .params(id).query((rs,i) -> new Senha(rs.getBytes(1),rs.getBytes(2))).single();
    }

    default String exportar(String tabela) {
        return acesso().db().sql("SELECT coalesce(jsonb_agg(t),'[]'::jsonb)::text FROM " + tabela + " t")
                    .query(String.class).single();
    }

    default Resumo conferir(String lancamentos, String contas, String regras) {
        return acesso().db().sql("SELECT jsonb_array_length(?::jsonb),jsonb_array_length(?::jsonb),jsonb_array_length(?::jsonb)")
                .params(lancamentos, contas, regras).query((rs, i) -> new Resumo(rs.getInt(1), rs.getInt(2), rs.getInt(3))).single();
    }

    default boolean contaPrincipal() {
        return acesso().db().sql("SELECT EXISTS(SELECT 1 FROM bank_account WHERE id=0)").query(Boolean.class).single();
    }
}
