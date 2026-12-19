package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroExtrato;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface ExtratoRepository extends JpaRepository<RegistroExtrato, UUID>, Apoio {

    default Optional<Long> conta(long conta, boolean gravar) {
        return gravar ? bloquearConta(conta) : consultarConta(conta);
    }

    @Query(value = """
            SELECT id
            FROM bank_account
            WHERE id = :conta FOR UPDATE
            """, nativeQuery = true)
    Optional<Long> bloquearConta(@Param("conta") long conta);

    @Query(value = """
            SELECT id
            FROM bank_account
            WHERE id = :conta
            """, nativeQuery = true)
    Optional<Long> consultarConta(@Param("conta") long conta);

    @Query(value = """
            SELECT fingerprint
            FROM statement_link
            WHERE account_id = :conta
            """, nativeQuery = true)
    List<String> vinculadosDados(@Param("conta") long conta);

    default List<String> vinculados(long conta) {
        return vinculadosDados(conta).stream().map(v -> cifra().ler("statement_link.fingerprint", v)).toList();
    }

    @Query(value = """
            SELECT e.category, e.description, s.fingerprint
            FROM ledger_entry e
            LEFT
            JOIN statement_link s ON s.entry_id = e.id
            WHERE e.account_id = :conta AND e.entry_date = :data AND e.cents = :valor
            """, nativeQuery = true)
    List<Object[]> categoriasDados(
            @Param("conta") long conta,
            @Param("data") LocalDate data,
            @Param("valor") long valor);

    default List<String> categorias(long conta, LocalDate data, long valor, String descricao, boolean identificado) {
        return categoriasDados(conta, data, valor).stream()
                .filter(r -> !identificado || r[2] == null ||
                        !cifra().ler("statement_link.fingerprint", (String) r[2]).startsWith("ofx:"))
                .filter(r -> descricao.equalsIgnoreCase(cifra().ler("ledger_entry.description", (String) r[1])))
                .map(r -> (String) r[0]).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO statement_link(entry_id, account_id, fingerprint)
            VALUES (:id, :conta, :chave)
            """, nativeQuery = true)
    int vincularDados(
            @Param("id") UUID id,
            @Param("conta") long conta,
            @Param("chave") String chave);

    default int vincular(UUID id, long conta, String chave) {
        return vincularDados(id, conta, cifra().gravar("statement_link.fingerprint", chave));
    }
}
