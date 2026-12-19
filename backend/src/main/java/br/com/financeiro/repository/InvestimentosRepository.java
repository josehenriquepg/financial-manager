package br.com.financeiro.repository;

import java.util.*;
import java.math.BigDecimal;
import br.com.financeiro.service.Carteira.*;

@FunctionalInterface
public interface InvestimentosRepository extends RepositorioJdbc {

    default boolean salvar(UUID id, Long versao, Cadastro a) {
        String sql = versao==null ? """
            INSERT INTO investment_asset(nome,ticker,classe,instituicao,quantidade,preco_medio,
                valor_atual,liquidez,rentabilidade_esperada,id) VALUES (?,?,?,?,?,?,?,?,?,?)
            """ : """
            UPDATE investment_asset SET nome=?,ticker=?,classe=?,instituicao=?,quantidade=?,preco_medio=?,
                valor_atual=?,liquidez=?,rentabilidade_esperada=?,version=version+1 WHERE id=? AND version=?
            """;
        var query = acesso().db().sql(sql).params(a.nome(),a.ticker(),a.classe().name(),a.instituicao(),
            a.quantidade(),a.precoMedio(),a.valorAtual(),a.liquidez(),a.rentabilidadeEsperada(),id);
        if (versao!=null) query.param(versao);
        return query.update()==1;
    }

    default boolean atualizarValor(UUID id, long versao, BigDecimal total) {
        return acesso().db().sql("UPDATE investment_asset SET valor_atual=?, version=version+1 WHERE id=? AND version=?")
                .params(total, id, versao).update()==1;
    }

    default List<Ativo> ativos() {
        return acesso().db().sql("SELECT * FROM investment_asset ORDER BY nome,id").query((rs,i) ->
            new Ativo(rs.getObject("id",UUID.class),rs.getLong("version"),
                new Cadastro(rs.getString("nome"),rs.getString("ticker"),Classe.valueOf(rs.getString("classe")),
                    rs.getString("instituicao"),rs.getBigDecimal("quantidade"),rs.getBigDecimal("preco_medio"),
                    rs.getBigDecimal("valor_atual"),rs.getString("liquidez"),rs.getBigDecimal("rentabilidade_esperada")),
                rs.getBigDecimal("valor_investido"))).list();
    }

    default int excluir(UUID id, long versao) {
        return acesso().db().sql("DELETE FROM investment_asset WHERE id=? AND version=?").params(id, versao).update();
    }

    default int definir(String classe, BigDecimal percentual) {
        return acesso().db().sql("""
                INSERT INTO allocation_target(classe,percentual) VALUES (?,?)
                ON CONFLICT(classe) DO UPDATE SET percentual=excluded.percentual
                """).params(classe, percentual).update();
    }

    default List<Map.Entry<Classe, BigDecimal>> metas() {
        return acesso().db().sql("SELECT classe,percentual FROM allocation_target").query((rs,i) ->
            Map.entry(Classe.valueOf(rs.getString(1)),rs.getBigDecimal(2))).list();
    }
}
