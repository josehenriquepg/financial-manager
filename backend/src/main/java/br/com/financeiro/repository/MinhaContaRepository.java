package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.UsuarioPersistido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface MinhaContaRepository extends JpaRepository<UsuarioPersistido, Long> {

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE public.finance_user
            SET nome = :nome
            WHERE id = :id
            """, nativeQuery = true)
    int alterarNome(
            @Param("nome") String nome,
            @Param("id") long id);
}
