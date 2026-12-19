package br.com.financeiro.service;

import br.com.financeiro.repository.InvestimentosRepository;
import br.com.financeiro.repository.LedgerRepository;
import br.com.financeiro.service.AnaliseMensal.Fluxo;
import br.com.financeiro.service.AnaliseMensal.Metricas;
import br.com.financeiro.service.Carteira.Ativo;
import br.com.financeiro.service.Carteira.Cadastro;
import br.com.financeiro.service.Carteira.Classe;
import br.com.financeiro.service.Carteira.Painel;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static br.com.financeiro.service.AnaliseMensal.agregar;
import static br.com.financeiro.service.Carteira.calcular;
import static br.com.financeiro.service.Carteira.validarMetas;

/**
 *
 * @author josé henrique
 */
@Service
public class Investimentos {
    static final String USUARIO = "local";
    private final InvestimentosRepository repository;
    private final SavingsService savings;
    private final LedgerRepository ledger;

    Investimentos(InvestimentosRepository repository, SavingsService savings, LedgerRepository ledger) {
        this.repository = repository;
        this.savings=savings;
        this.ledger=ledger;
    }

    /** Recupera apenas posições manuais. O principal do cofrinho é contabilizado separadamente. */
    private List<Ativo> ativos() {
        return repository.ativos();
    }

    public UUID criar(Cadastro ativo) {
        var id=UUID.randomUUID();
        salvar(id,null,ativo);
        return id;
    }

    public void atualizar(UUID id,long version,Cadastro ativo) {
        conferir(salvar(id,version,ativo));
    }

    public void remover(UUID id,long version) {
        conferir(excluir(id,version));
    }

    /** Evita sobrescrever edições de outra aba. */
    private void conferir(boolean alterado) {
        if (!alterado) throw new ResponseStatusException(HttpStatus.CONFLICT,"Posição alterada ou removida. Recarregue a carteira.");
    }

    /** Salva a posição completa com controle otimista de versão. Não gera lançamento em conta. */
    private boolean salvar(UUID id, Long versao, Cadastro a) {
        a.validar();
        var cadastro = new Cadastro(a.nome().strip(), a.ticker(), a.classe(), a.instituicao().strip(),
                a.quantidade(), a.precoMedio(), a.valorAtual(), a.liquidez(), a.rentabilidadeEsperada());
        return repository.salvar(id, versao, cadastro);
    }

    /** Remove somente a posição na versão exibida ao usuário. */
    private boolean excluir(UUID id,long versao) {
        return repository.excluir(id,versao)==1;
    }

    /** Substitui as metas em uma transação indivisível. */
    @Transactional
    public void definir(Map<Classe,BigDecimal> metas) {
        validarMetas(metas);
        for (var c:Classe.values())
            repository.definir(c.name(),metas.get(c));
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
        repository.metas()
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
    public Painel painel(YearMonth mes) {
        return painel(fluxo(mes));
    }

    /** O aplicativo tem um único usuário local. A projeção externa exclui identificadores e ativos. */
    Metricas gerarResumoFinanceiroParaIA(String userId,int mes,int ano) {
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
