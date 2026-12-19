package br.com.financeiro.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.TWO;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;

/** Simulação pura em reais. A taxa anual é uma fração (0.1115) e o percentual do lote é 100, 102 etc.
 *
 * @author josé henrique
 */
public final class RendimentoCdi {
    private static final MathContext MC = MathContext.DECIMAL128;
    private static final int[] IOF = {96,93,90,86,83,80,76,73,70,66,63,60,56,53,50,
        46,43,40,36,33,30,26,23,20,16,13,10,6,3};
    private final BigDecimal diaria;
    private final NavigableMap<LocalDate,BigDecimal> historico;

    /** Usa taxas percentuais diárias já publicadas pelo SGS, sem anualizar ou aplicar outra raiz. */
    RendimentoCdi(NavigableMap<LocalDate,BigDecimal> taxas) {
        historico = new TreeMap<>(taxas);
        diaria = null;
        feriados = Set.of();
    }
    private final Set<LocalDate> feriados;

    public record Aporte(long id, BigDecimal valorAplicado, LocalDate dataAplicacao, BigDecimal percentualCdi) {
        /** Rejeita principal inválido e frações inferiores ao centavo. */
        public Aporte {
            if (valorAplicado == null || valorAplicado.signum() <= 0 || dataAplicacao == null)
                throw new IllegalArgumentException("Informe valor positivo e data do aporte.");
            valorAplicado = valorAplicado.setScale(2, RoundingMode.UNNECESSARY);
            validarPercentual(percentualCdi);
        }
    }

    public record Posicao(Aporte aporte, long diasCorridos, int diasUteis, BigDecimal aliquotaIof,
        BigDecimal aliquotaIr, BigDecimal rendimentoBruto, BigDecimal iof, BigDecimal ir,
        BigDecimal rendimentoLiquido, BigDecimal saldoBruto, BigDecimal saldoLiquido) {}

    public record Fechamento(BigDecimal saldoBruto, BigDecimal saldoLiquido,
        BigDecimal rendimentoBrutoMes, BigDecimal rendimentoLiquidoMes,
        BigDecimal iof, BigDecimal ir, List<Posicao> lotes) {}

    /** Confere o percentual contratado e a precisão da coluna numeric(12,6). */
    static void validarPercentual(BigDecimal percentual) {
        if (percentual == null || percentual.signum() < 0 || percentual.scale() > 6
                || percentual.compareTo(valueOf(1000000)) >= 0)
            throw new IllegalArgumentException("Percentual do CDI inválido. Use até seis casas decimais.");
    }

    /** Obtém a raiz de ordem 252 por bisseção decimal uma vez por simulação, sem conversão para double. */
    RendimentoCdi(BigDecimal cdiAnual, Collection<LocalDate> adicionais) {
        if (cdiAnual == null || cdiAnual.signum() < 0 || cdiAnual.compareTo(valueOf(100)) > 0)
            throw new IllegalArgumentException("Taxa CDI anual inválida.");
        historico = null;
        feriados = Set.copyOf(adicionais);
        BigDecimal alvo = ONE.add(cdiAnual);
        BigDecimal min = ONE, max = TWO;
        for (int i = 0; i < 120 && cdiAnual.signum() != 0; i++) {
            var meio = min.add(max).divide(TWO, MC);
            if (meio.pow(252, MC).compareTo(alvo) <= 0) min = meio;
            else max = meio;
        }
        diaria = min.subtract(ONE);
    }

    /** Retorna a alíquota como fração. No próprio dia não há juros tributáveis. */
    static BigDecimal aliquotaIof(long dias) {
        return dias < 1 || dias >= 30 ? ZERO : valueOf(IOF[(int)dias - 1], 2);
    }

    /** Seleciona a faixa de IR pelo prazo corrido, incluindo os limites de 180, 360 e 720 dias. */
    private static BigDecimal aliquotaIr(long dias) {
        return valueOf(dias <= 180 ? 225 : dias <= 360 ? 200 : dias <= 720 ? 175 : 150, 3);
    }

    /** Arredonda cada rubrica monetária uma única vez por lote na data da consulta. */
    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    /** Capitaliza somente nos dias úteis e calcula o IR depois de deduzir o IOF. */
    Posicao calcular(Aporte aporte, LocalDate referencia) {
        long dias = ChronoUnit.DAYS.between(aporte.dataAplicacao(), referencia);
        int uteis = CalendarioFinanceiro.diasUteis(aporte.dataAplicacao(), referencia, feriados);
        var percentual = aporte.percentualCdi().movePointLeft(2);
        BigDecimal fator = ONE;
        if (historico == null) {
            fator = ONE.add(diaria.multiply(percentual, MC)).pow(uteis, MC);
        } else {
            var serie = historico.subMap(aporte.dataAplicacao(), true, referencia, false);
            if (serie.size() != uteis) throw new IllegalArgumentException("Série do CDI incompleta para o aporte.");
            for (var taxa : serie.values())
                fator = fator.multiply(ONE.add(taxa.movePointLeft(2).multiply(percentual, MC)), MC);
        }
        var principal = aporte.valorAplicado();
        var bruto = dinheiro(principal.multiply(fator.subtract(ONE), MC));
        var iof = dinheiro(bruto.multiply(aliquotaIof(dias)));
        var ir = dinheiro(bruto.subtract(iof).multiply(aliquotaIr(dias)));
        var liquido = bruto.subtract(iof).subtract(ir);
        return new Posicao(aporte, dias, uteis, aliquotaIof(dias), aliquotaIr(dias),
            bruto, iof, ir, liquido, principal.add(bruto), principal.add(liquido));
    }

    /** Consolida uma carteira sem resgates usando os feriados nacionais. */
    static Fechamento consolidar(List<Aporte> aportes, BigDecimal cdiAnual, YearMonth mes) {
        return new RendimentoCdi(cdiAnual, Set.of()).fechar(aportes, mes);
    }

    /** Compara apenas juros acumulados. O principal de novos aportes nunca entra no ganho mensal. */
    Fechamento fechar(List<Aporte> aportes, YearMonth mes) {
        var inicio = mes.atDay(1).minusDays(1);
        var fim = mes.atEndOfMonth();
        BigDecimal bruto = ZERO, liquido = ZERO, ganho = ZERO, ganhoLiquido = ZERO, iof = ZERO, ir = ZERO;
        var lotes = new ArrayList<Posicao>();
        var ids = new HashSet<Long>();
        for (var aporte : aportes) {
            if (!ids.add(aporte.id())) throw new IllegalArgumentException("Identificador de aporte repetido.");
            if (aporte.dataAplicacao().isAfter(fim)) continue;
            var atual = calcular(aporte, fim);
            lotes.add(atual);
            bruto = bruto.add(atual.saldoBruto());
            liquido = liquido.add(atual.saldoLiquido());
            iof = iof.add(atual.iof());
            ir = ir.add(atual.ir());
            ganho = ganho.add(atual.rendimentoBruto());
            ganhoLiquido = ganhoLiquido.add(atual.rendimentoLiquido());
            if (!aporte.dataAplicacao().isAfter(inicio)) {
                var anterior = calcular(aporte, inicio);
                ganho = ganho.subtract(anterior.rendimentoBruto());
                ganhoLiquido = ganhoLiquido.subtract(anterior.rendimentoLiquido());
            }
        }
        return new Fechamento(bruto, liquido, ganho, ganhoLiquido, iof, ir, List.copyOf(lotes));
    }
}
