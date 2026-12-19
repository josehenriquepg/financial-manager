package br.com.financeiro.service;

import br.com.financeiro.repository.LedgerRepository;
import br.com.financeiro.repository.SavingsRepository;
import br.com.financeiro.service.Ledger.Movement;
import br.com.financeiro.service.Ledger.Savings;
import br.com.financeiro.service.Ledger.Summary;
import br.com.financeiro.service.RendimentoCdi.Aporte;
import br.com.financeiro.service.RendimentoCdi.Fechamento;
import br.com.financeiro.service.RendimentoCdi.Posicao;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
@Service
public class SavingsService {
    private final CdiHistorico cdi;
    private final Contas contas;
    private final LedgerRepository ledger;
    private final SavingsRepository repository;
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    /** Compartilha a conexão transacional com o repositório de lançamentos. */
    SavingsService(LedgerRepository ledger, SavingsRepository repository, CdiHistorico cdi, Contas contas) {
        this.contas=contas;
        this.cdi = cdi;
        this.ledger = ledger;
        this.repository = repository;
    }

    private BigInteger resultThrough(LocalDate date) {
        return ledger.totaisAte(date).stream().map(total -> switch (Ledger.CATEGORIES.get(total.categoria())) {
            case "Receita" -> total.valor();
            case "Despesa" -> total.valor().negate();
            default -> throw new IllegalStateException("Categoria inválida no banco.");
        }).reduce(BigInteger.ZERO, BigInteger::add);
    }

    /** Soma depósitos e resgates até a data indicada. */
    private BigInteger savedThrough(LocalDate date) {
        return repository.acumulado(date).toBigIntegerExact();
    }

    /** Monta uma fotografia consistente do período, inclusive quando não há lançamentos.
     * O fechamento anterior já desconta a reserva acumulada naquela data.
     * O disponível de hoje exclui lançamentos futuros e é usado somente para transferências. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(YearMonth month, String query) {
        return summary(month,query,false);
    }

    /** Calcula o saldo inicial uma só vez, antes do primeiro dia da janela. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(YearMonth month,String query,boolean annual) {
        var inicio=annual?month.minusMonths(11):month;
        var today = LocalDate.now(ZONE);
        var before = inicio.atDay(1).minusDays(1);
        var previous = savedThrough(before);
        var opening = resultThrough(before).subtract(previous);
        var saved = savedThrough(month.atEndOfMonth());
        var available = resultThrough(today).subtract(savedThrough(today));
        var goal = repository.meta().orElse(null);
        var history = repository.movimentos(inicio.atDay(1), month.atEndOfMonth());
        var savings = new Savings(saved, saved.subtract(previous), available, today, goal, history);
        return Ledger.summarize(month, ledger.list(inicio,month), query, opening, savings, ledger.ajustes(inicio,month));
    }

    /** Converte a quantia para centavos positivos e confere o limite suportado pela interface. */
    private static long amount(String value) {
        if (value == null) throw new IllegalArgumentException("Informe o valor.");
        long cents = Ledger.parseAmount(value);
        if (cents <= 0 || cents > Ledger.MAX_CENTS)
            throw new IllegalArgumentException("Informe um valor positivo dentro do limite permitido.");
        return cents;
    }

    /** Determina o sinal da transferência e impede usar mais do que existe na conta de origem. */
    static long signedAmount(String type, String value, BigInteger available, BigInteger saved) {
        long cents = amount(value);
        if ("DEPOSIT".equals(type)) {
            if (available.compareTo(BigInteger.valueOf(cents)) < 0)
                throw new IllegalArgumentException("Saldo disponível insuficiente para guardar esse valor.");
            return cents;
        }
        if ("WITHDRAW".equals(type)) {
            if (saved.compareTo(BigInteger.valueOf(cents)) < 0)
                throw new IllegalArgumentException("O resgate ultrapassa o saldo do cofrinho.");
            return -cents;
        }
        throw new IllegalArgumentException("Selecione guardar ou resgatar.");
    }

    /** Serializa transferências e bloqueia alterações nos lançamentos durante a conferência.
     * Um único registro com sinal altera conta e reserva em sentidos opostos, sem gerar receita ou despesa. */
    @Transactional
    public Movement transfer(String type, String value, BigDecimal percentualCdi, CdiHistorico.Serie serie, long conta) {
        contas.bloquear(conta);
        repository.bloquear();
        var today = LocalDate.now(ZONE);
        var saved = savedThrough(today);
        long cents = signedAmount(type, value, contas.saldo(conta,today), saved);
        var percentual = percentualCdi == null ? BigDecimal.valueOf(100) : percentualCdi;
        RendimentoCdi.validarPercentual(percentual);
        var juros = cents < 0 ? resgatar(abertos(eventos(today)), -cents, today, serie) : new Juros(0,0,0);
        long id = repository.registrar(today, cents, percentual, juros.bruto(), juros.iof(), juros.ir(),conta);
        return new Movement(id, today, cents, juros.bruto(), juros.iof(), juros.ir());
    }

    /** Salva a meta pessoal. Ela serve de referência e não limita depósitos ou resgates. */
    public void goal(String value) {
        repository.definirMeta(amount(value));
    }

    /** Lê todo o histórico até o fechamento para respeitar a idade de cada fração ainda investida. */
    Fechamento projection(YearMonth month, BigDecimal cdiAnual) {
        return projetar(eventos(month.atEndOfMonth()), month, new RendimentoCdi(cdiAnual, Set.of()));
    }

    /** Recupera o principal movimentado em ordem cronológica estável. */
    private List<Evento> eventos(LocalDate limite) {
        return repository.eventos(limite);

    }

    public record Evento(long id, LocalDate data, long centavos, BigDecimal percentual, long bruto, long liquido) {
        Evento(long id, LocalDate data, long centavos, BigDecimal percentual) {
            this(id,data,centavos,percentual,0,0);
        }
    }

    /** Consome o principal mais antigo primeiro (PEPS). Preserva a data e taxa de frações remanescentes.
     * Os juros simulados das frações retiradas entram no resultado até o dia de saída, sem crédito real. */
    static Fechamento projetar(List<Evento> eventos, YearMonth mes, RendimentoCdi calculadora) {
        var fila = new ArrayDeque<Aporte>();
        var realizado = BigDecimal.ZERO;
        var liquido = BigDecimal.ZERO;
        var anterior = mes.atDay(1).minusDays(1);
        for (var evento : eventos) {
            if (evento.centavos() > 0) {
                fila.add(new Aporte(evento.id(), BigDecimal.valueOf(evento.centavos(), 2),
                    evento.data(), evento.percentual()));
                continue;
            }
            var falta = BigDecimal.valueOf(-evento.centavos(), 2);
            while (falta.signum() > 0) {
                var lote = fila.removeFirst();
                var parte = falta.min(lote.valorAplicado());
                var sobra = lote.valorAplicado().subtract(parte);
                if (sobra.signum() > 0)
                    fila.addFirst(new Aporte(lote.id(), sobra, lote.dataAplicacao(), lote.percentualCdi()));
                if (evento.data().isAfter(anterior)) {
                    var retirado = new Aporte(lote.id(), parte, lote.dataAplicacao(), lote.percentualCdi());
                    var saida = calculadora.calcular(retirado, evento.data());
                    realizado = realizado.add(saida.rendimentoBruto());
                    liquido = liquido.add(saida.rendimentoLiquido());
                    if (!lote.dataAplicacao().isAfter(anterior)) {
                        // Subtrai a posição anterior inteira e repõe a sobra que fechar() já desconta.
                        // Assim o arredondamento da divisão não reescreve o fechamento anterior.
                        var inicio = calculadora.calcular(lote, anterior);
                        realizado = realizado.subtract(inicio.rendimentoBruto());
                        liquido = liquido.subtract(inicio.rendimentoLiquido());
                        if (sobra.signum() > 0) {
                            var restante = calculadora.calcular(fila.getFirst(), anterior);
                            realizado = realizado.add(restante.rendimentoBruto());
                            liquido = liquido.add(restante.rendimentoLiquido());
                        }
                    }
                }
                falta = falta.subtract(parte);
            }
        }
        var fim = calculadora.fechar(List.copyOf(fila), mes);
        return new Fechamento(fim.saldoBruto(), fim.saldoLiquido(), fim.rendimentoBrutoMes().add(realizado),
            fim.rendimentoLiquidoMes().add(liquido), fim.iof(), fim.ir(), fim.lotes());
    }

    record Juros(long bruto, long iof, long ir) {}
    public record PosicaoReal(LocalDate referencia, LocalDate ultimaTaxa, LocalDate pendente,
        BigDecimal principal, BigDecimal bruto, BigDecimal liquido, BigDecimal iof, BigDecimal ir,
        BigDecimal ganhoBrutoMes, BigDecimal ganhoLiquidoMes, List<Posicao> lotes) {}

    /** Reconstrói os lotes disponíveis sem reprocessar créditos já liquidados. */
    static List<Aporte> abertos(List<Evento> eventos) {
        var fila = new ArrayDeque<Aporte>();
        for (var evento : eventos) {
            var valor = BigDecimal.valueOf(evento.centavos(), 2);
            if (valor.signum() > 0) {
                fila.add(new Aporte(evento.id(), valor, evento.data(), evento.percentual()));
                continue;
            }
            while (valor.signum() < 0) {
                var lote = fila.removeFirst();
                valor = valor.add(lote.valorAplicado());
                if (valor.signum() > 0)
                    fila.addFirst(new Aporte(lote.id(), valor, lote.dataAplicacao(), lote.percentualCdi()));
            }
        }
        return List.copyOf(fila);
    }

    /** Busca a série antes de iniciar a transação. O principal será conferido novamente sob bloqueio. */
    CdiHistorico.Serie prepararResgate() {
        var hoje = LocalDate.now(ZONE);
        var lotes = abertos(eventos(hoje));
        return cdi.obter(lotes.isEmpty() ? null : lotes.getFirst().dataAplicacao(), hoje);
    }

    /** Calcula impostos sobre cada fração retirada e conserva o principal ainda investido. */
    static Juros resgatar(List<Aporte> lotes, long principal, LocalDate hoje, CdiHistorico.Serie serie) {
        if (serie == null || serie.pendente() != null)
            throw new IllegalArgumentException("CDI incompleto. Aguarde a publicação e tente novamente.");
        var calc = new RendimentoCdi(serie.taxas());
        var falta = BigDecimal.valueOf(principal, 2);
        long bruto = 0, iof = 0, ir = 0;
        for (var lote : lotes) {
            if (falta.signum() == 0) break;
            var parte = lote.valorAplicado().min(falta);
            var p = calc.calcular(new Aporte(lote.id(), parte, lote.dataAplicacao(), lote.percentualCdi()), hoje);
            bruto = Math.addExact(bruto, p.rendimentoBruto().movePointRight(2).longValueExact());
            iof = Math.addExact(iof, p.iof().movePointRight(2).longValueExact());
            ir = Math.addExact(ir, p.ir().movePointRight(2).longValueExact());
            falta = falta.subtract(parte);
        }
        if (falta.signum() != 0) throw new IllegalArgumentException("Principal insuficiente.");
        return new Juros(bruto, iof, ir);
    }

    /** Fecha o mês até hoje, separando juros ainda provisionados dos efetivamente resgatados. */
    PosicaoReal historico(YearMonth mes) {
        var hoje = LocalDate.now(ZONE);
        var fim = mes.atEndOfMonth().isAfter(hoje) ? hoje : mes.atEndOfMonth();
        var inicio = mes.atDay(1).minusDays(1);
        var eventos = eventos(fim);
        var lotes = abertos(eventos);
        var antigos = abertos(eventos.stream().filter(e -> !e.data().isAfter(inicio)).toList());
        var desde = !antigos.isEmpty() ? antigos.getFirst().dataAplicacao()
            : lotes.isEmpty() ? null : lotes.getFirst().dataAplicacao();
        var serie = cdi.obter(desde, fim);
        var ultima = serie.taxas().isEmpty() ? null : serie.taxas().lastKey();
        var principal = lotes.stream().map(Aporte::valorAplicado).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (serie.pendente() != null) serie = cdi.estimar(serie, fim);
        var corte = fim;
        var calc = new RendimentoCdi(serie.taxas());
        BigDecimal bruto = principal, liquido = principal, iof = BigDecimal.ZERO, ir = BigDecimal.ZERO;
        var posicoes = new ArrayList<Posicao>();
        for (var lote : lotes) {
            var p = calc.calcular(lote, lote.dataAplicacao().isAfter(corte) ? lote.dataAplicacao() : corte);
            posicoes.add(p);
            bruto = bruto.add(p.rendimentoBruto());
            liquido = liquido.add(p.rendimentoLiquido());
            iof = iof.add(p.iof());
            ir = ir.add(p.ir());
        }
        var ganho = bruto.subtract(principal);
        var livre = liquido.subtract(principal);
        for (var lote : antigos) {
            var p = calc.calcular(lote, inicio);
            ganho = ganho.subtract(p.rendimentoBruto());
            livre = livre.subtract(p.rendimentoLiquido());
        }
        for (var evento : eventos) {
            if (evento.data().isAfter(inicio)) {
                ganho = ganho.add(BigDecimal.valueOf(evento.bruto(),2));
                livre = livre.add(BigDecimal.valueOf(evento.liquido(),2));
            }
        }
        return new PosicaoReal(corte,ultima,serie.pendente(),principal,bruto,liquido,iof,ir,ganho,livre,posicoes);
    }
}
