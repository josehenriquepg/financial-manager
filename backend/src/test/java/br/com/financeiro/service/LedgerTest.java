package br.com.financeiro.service;

import br.com.financeiro.service.Ledger.Input;
import br.com.financeiro.service.Ledger.Savings;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 *
 * @author josé henrique
 */
class LedgerTest {
    private final UUID id = UUID.randomUUID();

    @Test void amounts() {
        assertEquals(125090, Ledger.parseAmount("1.250,90"));
        assertEquals(123400, Ledger.parseAmount("1.234"));
        assertEquals(1, Ledger.parseAmount("0.01"));
        assertEquals(150, Ledger.parseAmount("1,5"));
        for (String value : List.of("0", "-2", "1,234", "1.245.67", "1e2", "90071992547409,92"))
            assertThrows(IllegalArgumentException.class, () ->
                new Input("2024-02-29","Saúde","Teste",null,value).validate(id,0));
    }

    @Test void validation() {
        for (var item : List.of(new Input("2023-02-29","Saúde","A",1L,null),
                new Input("2024-02-29","Saúde"," ",1L,null),
                new Input("2024-02-29","X","A",1L,null),
                new Input("2024-02-29","Saúde","A",1L,"1")))
            assertThrows(IllegalArgumentException.class, () -> item.validate(id,0));
        assertThrows(IllegalArgumentException.class, () -> Ledger.month("2024-13"));
    }

    @Test void searchKeepsTotals() {
        var salary = new Input("2024-12-31","Salário"," Empresa ",10L,null).validate(id,0);
        var bill = new Input("2024-12-01","Saúde","Farmácia",11L,null).validate(UUID.randomUUID(),0);
        var result = Ledger.summarize(Ledger.month("2024-12"), List.of(salary,bill),"SAÚDE", BigInteger.ZERO, reserve(0));
        assertEquals("Empresa", salary.description());
        assertEquals(List.of(bill), result.rows());
        assertEquals(-1, result.balance().longValueExact());
        assertEquals("2025-01", result.nextMonth());
    }

    private Savings reserve(long net) {
        return new Savings(BigInteger.TEN, BigInteger.valueOf(net), BigInteger.ZERO, LocalDate.now(), null, List.of());
    }

    @Test void openingAndTransfers() {
        var month = Ledger.month("2025-01");
        var empty = Ledger.summarize(month, List.of(), "", BigInteger.valueOf(-25), reserve(0));
        assertEquals(-25, empty.balance().intValueExact());
        assertEquals("2024-12", empty.previousMonth());
        var deposit = Ledger.summarize(month, List.of(), "", BigInteger.TEN, reserve(4));
        assertEquals(BigInteger.valueOf(6), deposit.balance());
        var withdrawal = Ledger.summarize(month.plusMonths(1), List.of(), "", deposit.balance(), reserve(-4));
        assertEquals(BigInteger.TEN, withdrawal.balance());
        assertEquals(BigInteger.ZERO, withdrawal.income());
        assertEquals(BigInteger.ZERO, deposit.expense());
    }

    @Test void transferLimits() {
        var ten = BigInteger.TEN;
        assertEquals(10, SavingsService.signedAmount("DEPOSIT","0,10",ten,BigInteger.ZERO));
        assertEquals(-10, SavingsService.signedAmount("WITHDRAW","0,10",BigInteger.ZERO,ten));
        for (String type : List.of("DEPOSIT","WITHDRAW")) {
            for (String value : List.of("0", "-1", "0,11"))
                assertThrows(IllegalArgumentException.class, () -> SavingsService.signedAmount(type,value,ten,ten));
        }
    }

    @Test void novasCategoriasMantemClassificacaoDoHistorico() {
        assertEquals("Receita", Ledger.CATEGORIES.get("Salário"));
        assertEquals("Despesa", Ledger.CATEGORIES.get("Moradia"));
        assertTrue(Ledger.CATEGORIES.keySet().stream().allMatch(name -> name.length() <= 40));
        var renda = new Input("2026-12-01","Freelance","Projeto",10000L,null).validate(id,0);
        var gasto = new Input("2026-12-02","Farmácia","Compra",2500L,null).validate(UUID.randomUUID(),0);
        var resumo = Ledger.summarize(Ledger.month("2026-12"),List.of(renda,gasto),"",BigInteger.ZERO,reserve(0));
        assertEquals(7500, resumo.balance().intValueExact());
    }
}
