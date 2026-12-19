package br.com.financeiro.service;

import br.com.financeiro.service.RendimentoCdi.Aporte;
import br.com.financeiro.service.SavingsService.Evento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 *
 * @author josé henrique
 */
class RendimentoCdiTest {
    private static final BigDecimal CDI = new BigDecimal("0.1115");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private final RendimentoCdi calculadora = new RendimentoCdi(CDI, Set.of());

    private Aporte aporte(String data) {
        return new Aporte(1, new BigDecimal("10000"), LocalDate.parse(data), CEM);
    }

    @Test void dezDiasComIofEIr() {
        var p = calculadora.calcular(aporte("2026-05-07"), LocalDate.parse("2026-05-17"));
        assertEquals(10, p.diasCorridos());
        assertEquals(7, p.diasUteis());
        assertEquals(new BigDecimal("29.41"), p.rendimentoBruto());
        assertEquals(new BigDecimal("19.41"), p.iof());
        assertEquals(new BigDecimal("2.25"), p.ir());
        assertEquals(new BigDecimal("10007.75"), p.saldoLiquido());
    }

    @Test void maisDeTrintaDiasSemIof() {
        var p = calculadora.calcular(aporte("2026-05-06"), LocalDate.parse("2026-06-07"));
        assertEquals(22, p.diasUteis());
        assertEquals(new BigDecimal("92.71"), p.rendimentoBruto());
        assertEquals(0, p.iof().signum());
        assertEquals(new BigDecimal("20.86"), p.ir());
        assertEquals(new BigDecimal("0.96"), RendimentoCdi.aliquotaIof(1));
        assertEquals(new BigDecimal("0.03"), RendimentoCdi.aliquotaIof(29));
        assertEquals(0, RendimentoCdi.aliquotaIof(30).signum());
    }

    @Test void limitesDoIr() {
        int[] dias = {180,181,360,361,720,721};
        int[] taxas = {225,200,200,175,175,150};
        for (int i=0; i<dias.length; i++) {
            var lote = aporte("2024-01-02");
            var p = calculadora.calcular(lote, lote.dataAplicacao().plusDays(dias[i]));
            assertEquals(BigDecimal.valueOf(taxas[i],3), p.aliquotaIr());
        }
    }

    @Test void fechamentoExcluiPrincipalEFuturos() {
        var antigo = aporte("2026-01-02");
        var novo = new Aporte(2, CEM, LocalDate.parse("2026-05-07"), BigDecimal.valueOf(120));
        var futuro = new Aporte(3, CEM, LocalDate.parse("2026-06-01"), CEM);
        var mes = YearMonth.of(2026,5);
        var fim = RendimentoCdi.consolidar(List.of(antigo, novo, futuro), CDI, mes);
        var inicio = calculadora.calcular(antigo, LocalDate.parse("2026-04-30"));
        assertEquals(2, fim.lotes().size());
        assertEquals(fim.saldoBruto().subtract(inicio.saldoBruto()).subtract(CEM), fim.rendimentoBrutoMes());
        assertEquals(fim.saldoLiquido().subtract(inicio.saldoLiquido()).subtract(CEM), fim.rendimentoLiquidoMes());
        assertEquals(fim.saldoBruto().subtract(fim.iof()).subtract(fim.ir()), fim.saldoLiquido());
        assertTrue(fim.lotes().get(1).rendimentoBruto().compareTo(calculadora.calcular(
            new Aporte(2, CEM, novo.dataAplicacao(), CEM), mes.atEndOfMonth()).rendimentoBruto()) > 0);
    }

    @Test void calendarioEDataInicial() {
        var dia = LocalDate.parse("2026-02-13");
        assertEquals(1, CalendarioFinanceiro.diasUteis(dia, dia.plusDays(5)));
        assertEquals(0, CalendarioFinanceiro.diasUteis(dia, dia.plusDays(5), List.of(dia,dia,dia.plusDays(1))));
        assertEquals(0, calculadora.calcular(aporte(dia.toString()),dia).rendimentoBruto().signum());
        assertThrows(IllegalArgumentException.class, () -> CalendarioFinanceiro.diasUteis(dia,dia.minusDays(1)));
    }

    @Test void resgateParcialPreservaDataDoSegundoLote() {
        var data = LocalDate.parse("2026-05-07");
        var fim = SavingsService.projetar(List.of(new Evento(1,data,10000,CEM),
            new Evento(2,data.plusDays(1),10000,CEM), new Evento(3,data.plusDays(10),-15000,CEM)),
            YearMonth.from(data), calculadora);
        assertEquals(1, fim.lotes().size());
        var lote = fim.lotes().getFirst().aporte();
        assertEquals(2,lote.id());
        assertEquals(new BigDecimal("50.00"), lote.valorAplicado());
        assertEquals(data.plusDays(1),lote.dataAplicacao());
        assertTrue(fim.rendimentoBrutoMes().compareTo(fim.lotes().getFirst().rendimentoBruto()) > 0);
    }

    @Test void resgateDeLoteAntigoNaoDivideArredondamentoAnterior() {
        var data = LocalDate.parse("2026-04-29");
        var saida = LocalDate.parse("2026-05-04");
        var mes = YearMonth.from(saida);
        var fim = SavingsService.projetar(List.of(new Evento(1,data,1600,CEM),
            new Evento(2,saida,-800,CEM)), mes, calculadora);
        var original = new Aporte(1, BigDecimal.valueOf(16), data, CEM);
        var parte = new Aporte(1, BigDecimal.valueOf(8), data, CEM);
        var abertura = calculadora.calcular(original, mes.atDay(1).minusDays(1));
        var retirado = calculadora.calcular(parte, saida);
        assertEquals(new BigDecimal("0.01"), abertura.rendimentoBruto());
        assertEquals(fim.saldoBruto().add(retirado.saldoBruto()).subtract(abertura.saldoBruto()),
            fim.rendimentoBrutoMes());
        assertEquals(fim.saldoLiquido().add(retirado.saldoLiquido()).subtract(abertura.saldoLiquido()),
            fim.rendimentoLiquidoMes());
    }
}
