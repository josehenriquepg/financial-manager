package br.com.financeiro.repository;

import java.time.*;
import java.util.*;
import java.math.BigDecimal;

@FunctionalInterface
public interface CdiHistoricoRepository extends RepositorioJdbc {

    default List<Map.Entry<LocalDate, BigDecimal>> taxas(LocalDate inicio, LocalDate fim) {
        return acesso().db().sql("SELECT rate_date, percent_day FROM cdi_daily WHERE rate_date >= ? AND rate_date < ?")
            .params(inicio, fim).query((rs, n) -> Map.entry(rs.getObject(1,LocalDate.class),rs.getBigDecimal(2))).list();
    }

    default int guardar(LocalDate data, BigDecimal taxa) {
        return acesso().db().sql("INSERT INTO cdi_daily(rate_date, percent_day) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(data, taxa).update();
    }
}
