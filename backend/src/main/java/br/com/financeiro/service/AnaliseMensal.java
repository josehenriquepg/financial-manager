package br.com.financeiro.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;
import static java.math.RoundingMode.HALF_UP;

// Agregações puras. Descrições são usadas só para identificar repetições dentro desta rotina.

/**
 *
 * @author josé henrique
 */
public final class AnaliseMensal {
    private AnaliseMensal() {}


    public record Gasto(String categoria, BigDecimal valorAtual, BigDecimal mediaAnterior,
            BigDecimal variacaoPercentual, BigDecimal excesso) {

    }

    public record Recorrente(String categoria, int quantidade, BigDecimal total) {

    }

    public record Fluxo(BigDecimal receita, BigDecimal despesa, BigDecimal taxaPoupanca,
            BigDecimal saldoMes, BigDecimal disponivel, BigDecimal mediaGastos,
            List<Gasto> top5, List<Recorrente> recorrentes) {

    }

    public record Metricas(Fluxo fluxo, Carteira.Indicadores carteira) {

    }

    public record Score(int pontos, String classificacao) {

    }

    public record Alerta(String categoria, String motivo, BigDecimal economiaPotencialMensal) {

    }

    public record Plano(Carteira.Classe classeAtivo, BigDecimal valorSugerido, String justificativa) {

    }

    public record Ideia(String alternativa, String justificativa, String risco, String proximoPasso) {

    }

    public record Relatorio(Score scoreSaudeFinanceira, String diagnosticoGeral, List<Alerta> alertasGastos,
            List<Plano> planoAcaoInvestimentos, List<String> metasProximoMes, String avisoLegal, List<Ideia> ideiasInvestimento) {

        // Relatórios anteriores à integração com Gemini não possuem a lista de ideias.
        public Relatorio {
            ideiasInvestimento = ideiasInvestimento == null ? List.of() : List.copyOf(ideiasInvestimento);
        }
    }
    static final String AVISO = "Conteúdo educativo. As sugestões não constituem recomendação oficial de valores mobiliários.";

    // Agrupa apenas despesas com categorias conhecidas, em reais.
    private static Map<String, BigDecimal> porCategoria(List<Ledger.Entry> linhas) {
        var totais = new TreeMap<String, BigDecimal>();
        for (var e : linhas) {
            if ("Despesa".equals(Ledger.CATEGORIES.get(e.category()))) {
                totais.merge(e.category(), valueOf(e.cents(), 2), BigDecimal::add);
            }
        }
        return totais;
    }

    // Obtém uma chave local para recorrência sem enviar estabelecimentos ou texto livre à IA.
    private static String chave(Ledger.Entry e) {
        return e.category() + "|" + e.description().strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    // Compara o mês com os três meses civis imediatamente anteriores, contando meses vazios como zero.
    static Fluxo agregar(Ledger.Summary atual, List<List<Ledger.Entry>> anteriores) {
        if (anteriores.size() != 3) {
            throw new IllegalArgumentException("Informe três meses anteriores.");
        }
        return agregar(atual, anteriores, false);
    }

    // Compara totais anuais equivalentes e mantém reserva e economia em base mensal.
    static Fluxo agregar(Ledger.Summary atual, List<List<Ledger.Entry>> anteriores, boolean anual) {
        var historico = porCategoria(anteriores.stream().flatMap(List::stream).toList());
        var media = anual ? new BigDecimal(atual.expense(), 2).divide(valueOf(12), 2, HALF_UP)
                : historico.values().stream().reduce(ZERO, BigDecimal::add).divide(valueOf(3), 2, HALF_UP);
        var top = porCategoria(atual.rows()).entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed()).limit(5).map(e -> {
            var base = historico.getOrDefault(e.getKey(), ZERO).divide(valueOf(anual ? 1 : 3), 2, HALF_UP);
            var delta = e.getValue().subtract(base);
            return new Gasto(e.getKey(), e.getValue(), base, Carteira.percentual(delta, base),
                    base.signum() == 0 ? ZERO : delta.max(ZERO).divide(valueOf(anual ? 12 : 1), 2, HALF_UP));
        }).toList();
        var contagem = new HashMap<String, Integer>();
        var periodos = anual ? atual.rows().stream().collect(Collectors.groupingBy(
                e -> YearMonth.from(e.date()))).values() : anteriores;
        for (var mes : periodos) {
            mes.stream().map(AnaliseMensal::chave).distinct()
                    .forEach(k -> contagem.merge(k, 1, Integer::sum));
        }
        var repetidos = atual.rows().stream().filter(e -> "Despesa".equals(Ledger.CATEGORIES.get(e.category())))
                .filter(e -> "Assinaturas".equals(e.category()) || contagem.getOrDefault(chave(e), 0) >= 2).toList();
        var recorrentes = porCategoria(repetidos).entrySet().stream().map(e -> new Recorrente(e.getKey(),
                (int) repetidos.stream().filter(r -> r.category().equals(e.getKey())).count(), e.getValue())).toList();
        var receita = new BigDecimal(atual.income(), 2);
        var despesa = new BigDecimal(atual.expense(), 2);
        var sobra = receita.subtract(despesa);
        var disponivel = sobra.min(new BigDecimal(atual.balance(), 2)).min(new BigDecimal(atual.savings().availableToday(), 2))
                .min(sobra.subtract(new BigDecimal(atual.savings().net(), 2).max(ZERO))).max(ZERO);
        return new Fluxo(receita, despesa, receita.signum() == 0 ? null : sobra.divide(receita, 6, HALF_UP),
                sobra, disponivel, media, top, recorrentes);
    }

    // Índice educativo: 30 pontos de equilíbrio, até 40 de poupança e até 30 de cobertura.
    private static Score pontuar(Metricas m) {
        var f = m.fluxo();
        int pontos = f.receita().signum() > 0 && f.saldoMes().signum() >= 0 ? 30 : 0;
        if (f.taxaPoupanca() != null) {
            pontos += f.taxaPoupanca().max(ZERO).multiply(valueOf(200)).min(valueOf(40)).intValue();
        }
        var cobertura = m.carteira().mesesCobertos();
        if (cobertura != null) {
            pontos += cobertura.multiply(valueOf(5)).min(valueOf(30)).intValue();
        }
        return new Score(pontos, pontos < 30 ? "Crítico" : pontos < 55 ? "Atenção" : pontos < 80 ? "Saudável" : "Excelente");
    }

    // Produz a referência matemática e um relatório local sem acesso à rede.
    static Relatorio local(Metricas m) {
        return local(m, false);
    }

    static Relatorio local(Metricas m, boolean anual) {
        var f = m.fluxo();
        var alertas = f.top5().stream().filter(g -> g.excesso().signum() > 0)
                .sorted(Comparator.comparing(Gasto::excesso).reversed())
                .map(g -> new Alerta(g.categoria(), anual ? "Acima dos 12 meses anteriores. Diferença dividida por 12." : "Acima da média dos três meses anteriores.", g.excesso())).toList();
        var plano = m.carteira().alocacao().stream().filter(a -> a.aporteSugerido().signum() > 0)
                .map(a -> new Plano(a.classe(), a.aporteSugerido(), "Parcela da sobra para aproximar a carteira da meta.")).toList();
        String texto = f.receita().signum() == 0 && f.despesa().signum() == 0 ? "Sem movimentações no período. O índice tem dados insuficientes."
                : f.saldoMes().signum() < 0 ? "As despesas superaram as receitas. Priorize o equilíbrio antes de novos aportes."
                : "O período fechou sem déficit. Confira a reserva e os gastos por categoria.";
        var metas = List.of("Conferir os lançamentos uma vez por semana.",
                alertas.isEmpty() ? "Revisar uma despesa recorrente até o dia 15."
                : "Revisar os gastos de " + alertas.getFirst().categoria() + " até o dia 10.",
                plano.isEmpty() ? "Revisar as quatro metas de alocação até o fim do mês."
                : "Conferir a sobra disponível antes do primeiro aporte do mês.");
        return new Relatorio(pontuar(m), texto, alertas, plano, metas, AVISO, List.of());
    }
}
