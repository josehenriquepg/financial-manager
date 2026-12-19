package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.EstadoCifra;
import br.com.financeiro.service.Sessao.Credencial;
import br.com.financeiro.service.Sessao.Usuario;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface MigracaoRepository extends JpaRepository<EstadoCifra, Integer>, Inicializacao, Apoio {

    @Transactional
    default void preparar(long id) {
        prepararSchema(id);
        bloquear();
        var prova = prova();
        if (prova.isPresent()) {
            if (!"ok".equals(cifra().transformar(id, "check", prova.get(), false))) {
                throw new IllegalStateException("Chave de criptografia inválida.");
            }
            return;
        }
        ampliarBankAccount();
        for (Object[] r : lerBankAccount()) {
            protegerBankAccount((String) r[0],
                    cifra().transformar(id, "bank_account.name", (String) r[1], true),
                    cifra().transformar(id, "bank_account.bank", (String) r[2], true));
        }
        ampliarBankChange();
        for (Object[] r : lerBankChange()) {
            protegerBankChange((String) r[0],
                    cifra().transformar(id, "bank_change.description", (String) r[1], true));
        }
        ampliarCreditCard();
        for (Object[] r : lerCreditCard()) {
            protegerCreditCard((String) r[0],
                    cifra().transformar(id, "credit_card.name", (String) r[1], true));
        }
        ampliarCardCharge();
        for (Object[] r : lerCardCharge()) {
            protegerCardCharge((String) r[0],
                    cifra().transformar(id, "card_charge.description", (String) r[1], true));
        }
        ampliarLedgerEntry();
        for (Object[] r : lerLedgerEntry()) {
            protegerLedgerEntry((String) r[0],
                    cifra().transformar(id, "ledger_entry.description", (String) r[1], true));
        }
        ampliarSchedule();
        for (Object[] r : lerSchedule()) {
            protegerSchedule((String) r[0],
                    cifra().transformar(id, "schedule.description", (String) r[1], true));
        }
        ampliarInvestmentAsset();
        for (Object[] r : lerInvestmentAsset()) {
            protegerInvestmentAsset((String) r[0],
                    cifra().transformar(id, "investment_asset.nome", (String) r[1], true),
                    cifra().transformar(id, "investment_asset.instituicao", (String) r[2], true));
        }
        ampliarStatementLink();
        for (Object[] r : lerStatementLink()) {
            protegerStatementLink((String) r[0],
                    cifra().transformar(id, "statement_link.fingerprint", (String) r[1], true));
        }
        if (id == 1) {
            for (Object[] r : segredos()) {
                long usuario = ((Number) r[0]).longValue();
                protegerSegredo(usuario, cifra().token(usuario, (byte[]) r[1], true));
            }
        }
        registrar(cifra().transformar(id, "check", "ok", true));
    }

    @Modifying
    @Query(value = """
            LOCK TABLE crypto_state IN EXCLUSIVE MODE
            """, nativeQuery = true)
    void bloquear();

    @Query(value = """
            SELECT proof FROM crypto_state WHERE version = 1
            """, nativeQuery = true)
    Optional<String> prova();

    @Modifying
    @Query(value = """
            INSERT INTO crypto_state(version, proof) VALUES (1, :prova)
            """, nativeQuery = true)
    void registrar(@Param("prova") String prova);

    @Query(value = """
            SELECT id, gemini_secret FROM public.finance_user WHERE gemini_secret IS NOT NULL
            """, nativeQuery = true)
    List<Object[]> segredos();

    @Modifying
    @Query(value = """
            UPDATE public.finance_user SET gemini_secret = :token WHERE id = :id
            """, nativeQuery = true)
    void protegerSegredo(@Param("id") long id, @Param("token") byte[] token);

    @Modifying
    @Query(value = """
            ALTER TABLE bank_account ALTER COLUMN name TYPE text, ALTER COLUMN bank TYPE text
            """, nativeQuery = true)
    void ampliarBankAccount();

    @Query(value = """
            SELECT cast(id as text) AS chave, name, bank FROM bank_account
            """, nativeQuery = true)
    List<Object[]> lerBankAccount();

    @Modifying
    @Query(value = """
            UPDATE bank_account SET name = :name, bank = :bank
            WHERE id = cast(:id as bigint)
            """, nativeQuery = true)
    void protegerBankAccount(
            @Param("id") String id,
            @Param("name") String name,
            @Param("bank") String bank);

    @Modifying
    @Query(value = """
            ALTER TABLE bank_change ALTER COLUMN description TYPE text
            """, nativeQuery = true)
    void ampliarBankChange();

    @Query(value = """
            SELECT cast(id as text) AS chave, description FROM bank_change
            """, nativeQuery = true)
    List<Object[]> lerBankChange();

    @Modifying
    @Query(value = """
            UPDATE bank_change SET description = :description
            WHERE id = cast(:id as bigint)
            """, nativeQuery = true)
    void protegerBankChange(
            @Param("id") String id,
            @Param("description") String description);

    @Modifying
    @Query(value = """
            ALTER TABLE credit_card ALTER COLUMN name TYPE text
            """, nativeQuery = true)
    void ampliarCreditCard();

    @Query(value = """
            SELECT cast(id as text) AS chave, name FROM credit_card
            """, nativeQuery = true)
    List<Object[]> lerCreditCard();

    @Modifying
    @Query(value = """
            UPDATE credit_card SET name = :name
            WHERE id = cast(:id as bigint)
            """, nativeQuery = true)
    void protegerCreditCard(
            @Param("id") String id,
            @Param("name") String name);

    @Modifying
    @Query(value = """
            ALTER TABLE card_charge ALTER COLUMN description TYPE text
            """, nativeQuery = true)
    void ampliarCardCharge();

    @Query(value = """
            SELECT cast(id as text) AS chave, description FROM card_charge
            """, nativeQuery = true)
    List<Object[]> lerCardCharge();

    @Modifying
    @Query(value = """
            UPDATE card_charge SET description = :description
            WHERE id = cast(:id as bigint)
            """, nativeQuery = true)
    void protegerCardCharge(
            @Param("id") String id,
            @Param("description") String description);

    @Modifying
    @Query(value = """
            ALTER TABLE ledger_entry ALTER COLUMN description TYPE text
            """, nativeQuery = true)
    void ampliarLedgerEntry();

    @Query(value = """
            SELECT cast(id as text) AS chave, description FROM ledger_entry
            """, nativeQuery = true)
    List<Object[]> lerLedgerEntry();

    @Modifying
    @Query(value = """
            UPDATE ledger_entry SET description = :description
            WHERE id = cast(:id as uuid)
            """, nativeQuery = true)
    void protegerLedgerEntry(
            @Param("id") String id,
            @Param("description") String description);

    @Modifying
    @Query(value = """
            ALTER TABLE schedule ALTER COLUMN description TYPE text
            """, nativeQuery = true)
    void ampliarSchedule();

    @Query(value = """
            SELECT cast(id as text) AS chave, description FROM schedule
            """, nativeQuery = true)
    List<Object[]> lerSchedule();

    @Modifying
    @Query(value = """
            UPDATE schedule SET description = :description
            WHERE id = cast(:id as uuid)
            """, nativeQuery = true)
    void protegerSchedule(
            @Param("id") String id,
            @Param("description") String description);

    @Modifying
    @Query(value = """
            ALTER TABLE investment_asset ALTER COLUMN nome TYPE text, ALTER COLUMN instituicao TYPE text
            """, nativeQuery = true)
    void ampliarInvestmentAsset();

    @Query(value = """
            SELECT cast(id as text) AS chave, nome, instituicao FROM investment_asset
            """, nativeQuery = true)
    List<Object[]> lerInvestmentAsset();

    @Modifying
    @Query(value = """
            UPDATE investment_asset SET nome = :nome, instituicao = :instituicao
            WHERE id = cast(:id as uuid)
            """, nativeQuery = true)
    void protegerInvestmentAsset(
            @Param("id") String id,
            @Param("nome") String nome,
            @Param("instituicao") String instituicao);

    @Modifying
    @Query(value = """
            ALTER TABLE statement_link ALTER COLUMN fingerprint TYPE text
            """, nativeQuery = true)
    void ampliarStatementLink();

    @Query(value = """
            SELECT cast(entry_id as text) AS chave, fingerprint FROM statement_link
            """, nativeQuery = true)
    List<Object[]> lerStatementLink();

    @Modifying
    @Query(value = """
            UPDATE statement_link SET fingerprint = :fingerprint
            WHERE entry_id = cast(:id as uuid)
            """, nativeQuery = true)
    void protegerStatementLink(
            @Param("id") String id,
            @Param("fingerprint") String fingerprint);
}
