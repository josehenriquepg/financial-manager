package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.UsuarioPersistido;
import br.com.financeiro.service.Backup.Resumo;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface BackupRepository extends JpaRepository<UsuarioPersistido, Long>, Apoio {

    public record Senha(byte[] salt,byte[] hash) {}

    default List<String> tabelas() {
        return List.of("bank_account", "bank_change", "ledger_entry", "savings_movement", "savings_goal",
                "cdi_daily", "investment_asset", "allocation_target", "financial_report", "credit_card",
                "card_charge", "card_item", "financial_plan", "schedule", "statement_link");
    }

    @Transactional
    default void restaurar(Map<String, String> dados) {
        limpar();
        for (String tabela : tabelas()) {
            importar(tabela, cifra().backup(json(), tabela, dados.get(tabela), true));
        }
    }

    default String exportar(String tabela) {
        return cifra().backup(json(), tabela, consultar(tabela), false);
    }

    default Senha credencial(long id) {
        Object[] r = credenciais(id).getFirst();
        return new Senha((byte[]) r[0], (byte[]) r[1]);
    }

    default Resumo conferir(String lancamentos, String contas, String regras) {
        Object[] r = quantidades(lancamentos, contas, regras).getFirst();
        return new Resumo((Integer) r[0], (Integer) r[1], (Integer) r[2]);
    }

    @Transactional
    @Modifying
    @Query(value = """
            TRUNCATE bank_account, bank_change, ledger_entry, savings_movement, savings_goal, cdi_daily,
                investment_asset, allocation_target, financial_report, credit_card, card_charge, card_item,
                financial_plan, schedule, statement_link RESTART IDENTITY
            """, nativeQuery = true)
    void limpar();

    @Transactional
    @Modifying
    @Query(value = """
            CALL importar_backup(:tabela, cast(:dados as jsonb))
            """, nativeQuery = true)
    void importar(
            @Param("tabela") String tabela,
            @Param("dados") String dados);

    @Query(value = """
            SELECT exportar_backup(:tabela)
            """, nativeQuery = true)
    String consultar(@Param("tabela") String tabela);

    @Query(value = """
            SELECT salt, senha
            FROM public.finance_user
            WHERE id = :id
            """, nativeQuery = true)
    List<Object[]> credenciais(@Param("id") long id);

    @Query(value = """
            SELECT jsonb_array_length(cast(:lancamentos as jsonb)) AS entradas, jsonb_array_length(cast(:contas as
                jsonb)) AS contas, jsonb_array_length(cast(:regras as jsonb)) AS regras
            """, nativeQuery = true)
    List<Object[]> quantidades(
            @Param("lancamentos") String lancamentos,
            @Param("contas") String contas,
            @Param("regras") String regras);

    @Query(value = """
            SELECT EXISTS(SELECT 1
            FROM bank_account
            WHERE id = 0)
            """, nativeQuery = true)
    boolean contaPrincipal();
}
