package br.com.financeiro.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Calendário nacional de referência para operações de renda fixa.
 *
 * @author josé henrique
 */
final class CalendarioFinanceiro {
    private CalendarioFinanceiro() {}

    /** Conta dias úteis da aplicação (inclusive) até a referência (exclusive). */
    static int diasUteis(LocalDate inicio, LocalDate fim) {
        return diasUteis(inicio, fim, Set.of());
    }

    /** Soma feriados adicionais aos nacionais, sem descontar duas vezes fins de semana. */
    static int diasUteis(LocalDate inicio, LocalDate fim, Collection<LocalDate> adicionais) {
        if (fim.isBefore(inicio)) throw new IllegalArgumentException("Período invertido.");
        long dias = ChronoUnit.DAYS.between(inicio, fim);
        int uteis = Math.toIntExact(dias / 7 * 5);
        for (int i = 0; i < dias % 7; i++)
            if (semana(inicio.plusDays(i))) uteis++;
        Set<LocalDate> feriados = new HashSet<>(adicionais);
        for (int ano = inicio.getYear(); ano <= fim.getYear(); ano++) {
            LocalDate pascoa = pascoa(ano);
            feriados.addAll(List.of(LocalDate.of(ano, 1, 1), pascoa.minusDays(48),
                pascoa.minusDays(47), pascoa.minusDays(2), LocalDate.of(ano, 4, 21),
                LocalDate.of(ano, 5, 1), pascoa.plusDays(60), LocalDate.of(ano, 9, 7),
                LocalDate.of(ano, 10, 12), LocalDate.of(ano, 11, 2),
                LocalDate.of(ano, 11, 15), LocalDate.of(ano, 12, 25)));
            if (ano >= 2024) feriados.add(LocalDate.of(ano, 11, 20));
        }
        for (LocalDate dia : feriados)
            if (!dia.isBefore(inicio) && dia.isBefore(fim) && semana(dia)) uteis--;
        return uteis;
    }

    /** Identifica os dias de segunda a sexta. */
    private static boolean semana(LocalDate dia) {
        return dia.getDayOfWeek().getValue() <= 5;
    }

    /** Calcula a Páscoa gregoriana pelo algoritmo de Meeus para determinar feriados móveis. */
    private static LocalDate pascoa(int ano) {
        int a = ano % 19, b = ano / 100, c = ano % 100;
        int f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - b / 4 - g + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(ano, n / 31, n % 31 + 1);
    }
}
