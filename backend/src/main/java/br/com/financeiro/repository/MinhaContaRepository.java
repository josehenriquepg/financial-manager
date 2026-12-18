package br.com.financeiro.repository;

@FunctionalInterface
public interface MinhaContaRepository extends RepositorioJdbc {

    default int alterarNome(String nome, long id) {
        return acesso().db().sql("UPDATE public.finance_user SET nome=? WHERE id=?").params(nome, id).update();
    }
}
