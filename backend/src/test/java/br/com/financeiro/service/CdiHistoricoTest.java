package br.com.financeiro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 *
 * @author josé henrique
 */
class CdiHistoricoTest {
    private static final LocalDate DIA = LocalDate.parse("2025-01-02");
    private final RendimentoCdi.Aporte lote = new RendimentoCdi.Aporte(1, new BigDecimal("10000.00"),
        DIA, new BigDecimal("120"));
    private final NavigableMap<LocalDate,BigDecimal> taxas = new TreeMap<>(Map.of(
        DIA, new BigDecimal("0.045513"), DIA.plusDays(1), new BigDecimal("0.05")));

    @Test void capitalizaPercentuaisDiariosSemReanualizar() {
        var posicao = new RendimentoCdi(taxas).calcular(lote, DIA.plusDays(4));
        assertEquals(2, posicao.diasUteis());
        assertEquals(new BigDecimal("11.46"),posicao.rendimentoBruto());
        assertEquals(new BigDecimal("9.86"),posicao.iof());
        assertEquals(new BigDecimal("0.36"),posicao.ir());
    }

    @Test void resgateParcialCobraSomenteSobrePrincipalRetirado() {
        var serie = new CdiHistorico.Serie(taxas,null);
        var juros = SavingsService.resgatar(List.of(lote),500000,DIA.plusDays(4),serie);
        assertEquals(573, juros.bruto());
        assertEquals(493, juros.iof());
        assertEquals(18, juros.ir());
        var restante = SavingsService.abertos(List.of(
            new SavingsService.Evento(1,DIA,1000000,lote.percentualCdi()),
            new SavingsService.Evento(2,DIA.plusDays(4),-500000,BigDecimal.ZERO)));
        assertEquals(new BigDecimal("5000.00"), restante.getFirst().valorAplicado());
        assertEquals(DIA, restante.getFirst().dataAplicacao());
    }

    @Test void rejeitaLacunaAntesDeLiquidar() {
        var serie = new CdiHistorico.Serie(taxas,DIA.plusDays(4));
        assertThrows(IllegalArgumentException.class, () ->
            SavingsService.resgatar(List.of(lote),1,DIA.plusDays(5),serie));
        assertThrows(IllegalArgumentException.class, () -> new RendimentoCdi(taxas).calcular(lote,DIA.plusDays(5)));
    }

    @Test void resgateNoMesmoDiaNaoGeraImposto() {
        var serie = new CdiHistorico.Serie(new TreeMap<>(),null);
        assertEquals(new SavingsService.Juros(0,0,0),SavingsService.resgatar(List.of(lote),1000000,DIA,serie));
    }
}
