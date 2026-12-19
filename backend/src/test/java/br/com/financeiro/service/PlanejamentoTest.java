package br.com.financeiro.service;

import java.time.YearMonth;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 *
 * @author josé henrique
 */
class PlanejamentoTest {
    @Test void incluiPrazoEArredondaParaCima(){
        var mes=YearMonth.of(2026,12);
        assertEquals(334L,Planejamento.parcela(1000,mes,mes.plusMonths(2)));
        assertEquals(1000L,Planejamento.parcela(1000,mes,mes));
        assertNull(Planejamento.parcela(1000,mes,mes.minusMonths(1)));
        assertEquals(0L,Planejamento.parcela(-1,mes,mes.minusMonths(1)));
    }
    @Test void taxas(){
        assertNull(Planejamento.taxa(-50,0));
        assertEquals("-33.33",Planejamento.taxa(-1,3).toString());
        assertEquals("125.00",Planejamento.taxa(125,100).toString());
    }
}
