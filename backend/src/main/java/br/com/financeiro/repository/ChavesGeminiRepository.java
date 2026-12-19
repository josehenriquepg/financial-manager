package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.UsuarioPersistido;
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
public interface ChavesGeminiRepository extends JpaRepository<UsuarioPersistido, Long>, Apoio {

    @Query(value = """
            SELECT gemini_secret IS NOT NULL
            FROM public.finance_user
            WHERE id = :id
            """, nativeQuery = true)
    boolean configurada(@Param("id") long id);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE public.finance_user
            SET gemini_secret = :segredo
            WHERE id = :id
            """, nativeQuery = true)
    int salvarDados(
            @Param("segredo") byte[] segredo,
            @Param("id") long id);

    default int salvar(byte[] segredo, long id) {
        return salvarDados(cifra().token(id, segredo, true), id);
    }

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE public.finance_user
            SET gemini_secret = NULL
            WHERE id = :id
            """, nativeQuery = true)
    int remover(@Param("id") long id);

    @Query(value = """
            SELECT gemini_secret
            FROM public.finance_user
            WHERE id = :id AND gemini_secret IS NOT NULL
            """, nativeQuery = true)
    Optional<byte[]> obterDados(@Param("id") long id);

    default Optional<byte[]> obter(long id) {
        return obterDados(id).map(v -> cifra().token(id, v, false));
    }
}
