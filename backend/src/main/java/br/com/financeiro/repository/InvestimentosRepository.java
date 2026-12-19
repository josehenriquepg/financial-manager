package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroInvestimentos;
import br.com.financeiro.service.Carteira.Ativo;
import br.com.financeiro.service.Carteira.Cadastro;
import br.com.financeiro.service.Carteira.Classe;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
public interface InvestimentosRepository extends JpaRepository<RegistroInvestimentos, UUID>, Apoio {

    default boolean salvar(UUID id, Long versao, Cadastro a) {
        var nome = cifra().gravar("investment_asset.nome", a.nome());
        var instituicao = cifra().gravar("investment_asset.instituicao", a.instituicao());
        return versao == null
                ? inserir(nome, a.ticker(), a.classe().name(), instituicao, a.quantidade(),
                        a.precoMedio(), a.valorAtual(), a.liquidez(), a.rentabilidadeEsperada(), id) == 1
                : atualizar(nome, a.ticker(), a.classe().name(), instituicao, a.quantidade(),
                        a.precoMedio(), a.valorAtual(), a.liquidez(), a.rentabilidadeEsperada(), id, versao) == 1;
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO investment_asset(nome, ticker, classe, instituicao, quantidade, preco_medio, valor_atual,
                liquidez, rentabilidade_esperada, id)
            VALUES (:nome, :ticker, :classe, :instituicao, :quantidade, :precoMedio, :valorAtual, :liquidez,
                :rentabilidadeEsperada, :id)
            """, nativeQuery = true)
    int inserir(
            @Param("nome") String nome,
            @Param("ticker") String ticker,
            @Param("classe") String classe,
            @Param("instituicao") String instituicao,
            @Param("quantidade") BigDecimal quantidade,
            @Param("precoMedio") BigDecimal precoMedio,
            @Param("valorAtual") BigDecimal valorAtual,
            @Param("liquidez") String liquidez,
            @Param("rentabilidadeEsperada") BigDecimal rentabilidadeEsperada,
            @Param("id") UUID id);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE investment_asset
            SET nome = :nome, ticker = :ticker, classe = :classe, instituicao = :instituicao, quantidade =
                :quantidade, preco_medio = :precoMedio, valor_atual = :valorAtual, liquidez = :liquidez,
                rentabilidade_esperada = :rentabilidadeEsperada, version = version + 1
            WHERE id = :id AND version = :versao
            """, nativeQuery = true)
    int atualizar(
            @Param("nome") String nome,
            @Param("ticker") String ticker,
            @Param("classe") String classe,
            @Param("instituicao") String instituicao,
            @Param("quantidade") BigDecimal quantidade,
            @Param("precoMedio") BigDecimal precoMedio,
            @Param("valorAtual") BigDecimal valorAtual,
            @Param("liquidez") String liquidez,
            @Param("rentabilidadeEsperada") BigDecimal rentabilidadeEsperada,
            @Param("id") UUID id,
            @Param("versao") long versao);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE investment_asset
            SET valor_atual = :total, version = version + 1
            WHERE id = :id AND version = :versao
            """, nativeQuery = true)
    int atualizarValorDados(
            @Param("id") UUID id,
            @Param("versao") long versao,
            @Param("total") BigDecimal total);

    default boolean atualizarValor(UUID id, long versao, BigDecimal total) {
        return atualizarValorDados(id, versao, total) == 1;
    }

    @Query(value = """
            SELECT id, version, nome, ticker, classe, instituicao, quantidade, preco_medio, valor_atual, liquidez,
                rentabilidade_esperada, valor_investido
            FROM investment_asset
            ORDER BY nome, id
            """, nativeQuery = true)
    List<Object[]> ativosDados();

    default List<Ativo> ativos() {
        return ativosDados().stream().map(r -> new Ativo(
                        (UUID) r[0],
                        ((Number) r[1]).longValue(),
                        new Cadastro(cifra().ler("investment_asset.nome", (String) r[2]),
                        (String) r[3],
                        Classe.valueOf((String) r[4]),
                        cifra().ler("investment_asset.instituicao", (String) r[5]),
                        (BigDecimal) r[6],
                        (BigDecimal) r[7],
                        (BigDecimal) r[8],
                        (String) r[9],
                        (BigDecimal) r[10]),
                        (BigDecimal) r[11])).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            DELETE FROM investment_asset
            WHERE id = :id AND version = :versao
            """, nativeQuery = true)
    int excluir(
            @Param("id") UUID id,
            @Param("versao") long versao);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO allocation_target(classe, percentual)
            VALUES (:classe, :percentual)
            ON CONFLICT(classe) DO UPDATE SET percentual = excluded.percentual
            """, nativeQuery = true)
    int definir(
            @Param("classe") String classe,
            @Param("percentual") BigDecimal percentual);

    @Query(value = """
            SELECT classe, percentual
            FROM allocation_target
            """, nativeQuery = true)
    List<Object[]> metasDados();

    default List<Map.Entry<Classe, BigDecimal>> metas() {
        return metasDados().stream().map(r -> Map.entry(
                        Classe.valueOf((String) r[0]),
                        (BigDecimal) r[1])).toList();
    }
}
