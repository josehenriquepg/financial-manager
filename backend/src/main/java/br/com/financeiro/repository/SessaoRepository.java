package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.UsuarioPersistido;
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
public interface SessaoRepository extends JpaRepository<UsuarioPersistido, Long> {

    @Query(value = """
            SELECT id
            FROM public.finance_user
            WHERE id > 1
            """, nativeQuery = true)
    List<Long> adicionais();

    @Query(value = """
            SELECT id
            FROM public.finance_user
            WHERE octet_length(senha)=32 FOR UPDATE
            """, nativeQuery = true)
    List<Long> legadas();

    @Query(value = """
            SELECT senha
            FROM public.finance_user
            WHERE id = :id
            """, nativeQuery = true)
    byte[] legado(@Param("id") long id);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE public.finance_user
            SET senha = :hash
            WHERE id = :id
            """, nativeQuery = true)
    void atualizarHash(
            @Param("id") long id,
            @Param("hash") byte[] hash);

    @Query(value = """
            SELECT EXISTS(SELECT 1
            FROM public.finance_user
            WHERE id = 1 AND senha IS NULL)
            """, nativeQuery = true)
    boolean primeiro();

    @Transactional
    @Modifying
    @Query(value = """
            LOCK TABLE public.finance_user IN EXCLUSIVE MODE
            """, nativeQuery = true)
    int bloquearUsuarios();

    @Query(value = """
            SELECT coalesce(max(id), 0)+1
            FROM public.finance_user
            """, nativeQuery = true)
    long proximoId();

    @Query(value = """
            SELECT count(*)
            FROM public.finance_user
            WHERE email = :email
            """, nativeQuery = true)
    long contarEmail(@Param("email") String email);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE public.finance_user
            SET nome = :nome, email = :email, salt = :salt, senha = :hash
            WHERE id = 1 AND senha IS NULL
            """, nativeQuery = true)
    int ativar(
            @Param("nome") String nome,
            @Param("email") String email,
            @Param("salt") byte[] salt,
            @Param("hash") byte[] hash);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO public.finance_user(id, nome, email, salt, senha)
            VALUES (:id, :nome, :email, :salt, :hash)
            """, nativeQuery = true)
    int cadastrar(
            @Param("id") long id,
            @Param("nome") String nome,
            @Param("email") String email,
            @Param("salt") byte[] salt,
            @Param("hash") byte[] hash);

    @Query(value = """
            SELECT id, nome, salt, senha
            FROM public.finance_user
            WHERE email = :e
            """, nativeQuery = true)
    List<Object[]> credencialDados(@Param("e") String e);

    default Optional<Credencial> credencial(String e) {
        return credencialDados(e).stream().findFirst().map(r -> new Credencial(
                new Usuario(((Number) r[0]).longValue(), (String) r[1], e), (byte[]) r[2], (byte[]) r[3]));
    }

    @Query(value = """
            SELECT id, nome, email
            FROM public.finance_user
            ORDER BY id
            """, nativeQuery = true)
    List<Object[]> usuariosDados();

    default List<Usuario> usuarios() {
        return usuariosDados().stream().map(r -> new Usuario(
                        ((Number) r[0]).longValue(),
                        (String) r[1],
                        (String) r[2])).toList();
    }
}
