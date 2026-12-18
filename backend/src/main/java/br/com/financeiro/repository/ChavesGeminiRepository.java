package br.com.financeiro.repository;

import java.util.Optional;

@FunctionalInterface
public interface ChavesGeminiRepository extends RepositorioJdbc {

    default boolean configurada(long id) {
        return acesso().db().sql("SELECT gemini_secret IS NOT NULL FROM public.finance_user WHERE id=?")
            .params(id).query(Boolean.class).single();
    }

    default int salvar(byte[] segredo, long id) {
        return acesso().db().sql("UPDATE public.finance_user SET gemini_secret=? WHERE id=?").params(segredo, id).update();
    }

    default int remover(long id) {
        return acesso().db().sql("UPDATE public.finance_user SET gemini_secret=NULL WHERE id=?").params(id).update();
    }

    default Optional<byte[]> obter(long id) {
        return acesso().db().sql("SELECT gemini_secret FROM public.finance_user WHERE id=? AND gemini_secret IS NOT NULL")
            .params(id).query((rs,i)->rs.getBytes(1)).optional();
    }
}
