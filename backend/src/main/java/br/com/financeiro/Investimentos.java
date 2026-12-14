package br.com.financeiro;

import java.math.*;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static br.com.financeiro.Carteira.*;
import static br.com.financeiro.AnaliseMensal.*;

@Service
class Investimentos {
    static final String USUARIO = "local";
    private final JdbcClient db;
    private final SavingsService savings;
    private final LedgerRepository ledger;

    Investimentos(JdbcClient db, SavingsService savings, LedgerRepository ledger) {
        this.db=db;
        this.savings=savings;
        this.ledger=ledger;
    }

    /** Recupera apenas posições manuais. O principal do cofrinho é contabilizado separadamente. */
    List<Ativo> ativos() {
        return db.sql("SELECT * FROM investment_asset ORDER BY nome,id").query((rs,i) ->
            new Ativo(rs.getObject("id",UUID.class),rs.getLong("version"),
                new Cadastro(rs.getString("nome"),rs.getString("ticker"),Classe.valueOf(rs.getString("classe")),
                    rs.getString("instituicao"),rs.getBigDecimal("quantidade"),rs.getBigDecimal("preco_medio"),
                    rs.getBigDecimal("valor_atual"),rs.getString("liquidez"),rs.getBigDecimal("rentabilidade_esperada")),
                rs.getBigDecimal("valor_investido"))).list();
    }

    /** Salva a posição completa com controle otimista de versão. Não gera lançamento em conta. */
    boolean salvar(UUID id, Long versao, Cadastro a) {
        a.validar();
        String sql = versao==null ? """
            INSERT INTO investment_asset(nome,ticker,classe,instituicao,quantidade,preco_medio,
                valor_atual,liquidez,rentabilidade_esperada,id) VALUES (?,?,?,?,?,?,?,?,?,?)
            """ : """
            UPDATE investment_asset SET nome=?,ticker=?,classe=?,instituicao=?,quantidade=?,preco_medio=?,
                valor_atual=?,liquidez=?,rentabilidade_esperada=?,version=version+1 WHERE id=? AND version=?
            """;
        var query = db.sql(sql).params(a.nome().strip(),a.ticker(),a.classe().name(),a.instituicao().strip(),
            a.quantidade(),a.precoMedio(),a.valorAtual(),a.liquidez(),a.rentabilidadeEsperada(),id);
        if (versao!=null) query.param(versao);
        return query.update()==1;
    }

    /** Remove somente a posição na versão exibida ao usuário. */
    boolean excluir(UUID id,long versao) {
        return db.sql("DELETE FROM investment_asset WHERE id=? AND version=?").params(id,versao).update()==1;
    }

    /** Substitui as metas em uma transação indivisível. */
    @Transactional
    public void definir(Map<Classe,BigDecimal> metas) {
        validarMetas(metas);
        for (var c:Classe.values())
            db.sql("""
                INSERT INTO allocation_target(classe,percentual) VALUES (?,?)
                ON CONFLICT(classe) DO UPDATE SET percentual=excluded.percentual
                """).params(c.name(),metas.get(c)).update();
    }

    /** Agrega o fluxo selecionado e as três competências anteriores. */
    private Fluxo fluxo(YearMonth mes) {
        return agregar(savings.summary(mes,""),IntStream.rangeClosed(1,3)
            .mapToObj(i -> ledger.list(mes.minusMonths(i))).toList());
    }

    /** Usa a carteira atual e o fluxo do mês escolhido. Enquanto o CDI estiver incompleto,
     * não usa a parcela pendente do cofrinho como reserva imediatamente resgatável. */
    private Painel painel(Fluxo fluxo) {
        var metas = new EnumMap<Classe,BigDecimal>(Classe.class);
        db.sql("SELECT classe,percentual FROM allocation_target").query((rs,i) ->
            Map.entry(Classe.valueOf(rs.getString(1)),rs.getBigDecimal(2))).list()
            .forEach(e -> metas.put(e.getKey(),e.getValue()));
        var posicoes = ativos();
        var reserva = savings.historico(YearMonth.now(ZoneId.of("America/Sao_Paulo")));
        var bruto = reserva.bruto()==null ? reserva.principal() : reserva.bruto();
        boolean pendente = reserva.pendente()!=null;
        var indicadores = calcular(posicoes,reserva.principal(),bruto,pendente ? BigDecimal.ZERO : reserva.liquido(),
            pendente,metas,fluxo.mediaGastos(),fluxo.disponivel());
        return new Painel(posicoes,bruto,indicadores);
    }

    /** Monta a visão detalhada local. */
    Painel painel(YearMonth mes) {
        return painel(fluxo(mes));
    }

    /** O aplicativo tem um único usuário local. A projeção externa exclui identificadores e ativos. */
    public Metricas gerarResumoFinanceiroParaIA(String userId,int mes,int ano) {
        if (!USUARIO.equals(userId)) throw new IllegalArgumentException("Usuário desconhecido.");
        return resumo(YearMonth.of(ano,mes),false);
    }

    /** A visão anual compara o período com os doze meses imediatamente anteriores. */
    Metricas resumo(YearMonth mes,boolean anual){
        var fluxo=anual?agregar(savings.summary(mes,"",true),
            List.of(ledger.list(mes.minusMonths(23),mes.minusMonths(12))),true):fluxo(mes);
        return new Metricas(fluxo,painel(fluxo).indicadores());
    }
}
