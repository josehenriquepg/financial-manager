package br.com.financeiro;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Consulta somente datas públicas. Valores, percentuais contratados e saldos nunca saem do gerenciador. */
@Service
class CdiHistorico {
    private static final String SGS = "https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados?formato=json";
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
        .withResolverStyle(ResolverStyle.STRICT);
    private final JdbcClient db;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final System.Logger LOG = System.getLogger(CdiHistorico.class.getName());

    /** Recebe a conexão do cache e o conversor JSON do Spring. */
    CdiHistorico(JdbcClient db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    record Cotacao(String data, String valor) {}
    record Serie(NavigableMap<LocalDate,BigDecimal> taxas, LocalDate pendente) {}

    /** Busca somente períodos faltantes, em janelas de até um ano e fora dos bloqueios financeiros. */
    synchronized Serie obter(LocalDate inicio, LocalDate fim) {
        var taxas = new TreeMap<LocalDate,BigDecimal>();
        if (inicio == null || !inicio.isBefore(fim)) return new Serie(taxas, null);
        db.sql("SELECT rate_date, percent_day FROM cdi_daily WHERE rate_date >= ? AND rate_date < ?")
            .params(inicio, fim).query((rs, n) -> taxas.put(rs.getObject(1,LocalDate.class),
                rs.getBigDecimal(2))).list();
        LocalDate consultadoAte = inicio.minusDays(1);
        for (var dia = inicio; dia.isBefore(fim); dia = dia.plusDays(1)) {
            if (taxas.containsKey(dia) || CalendarioFinanceiro.diasUteis(dia, dia.plusDays(1)) == 0) continue;
            if (dia.isAfter(consultadoAte)) {
                consultadoAte = dia.plusYears(1).isBefore(fim) ? dia.plusYears(1).minusDays(1) : fim.minusDays(1);
                try {
                    baixar(dia, consultadoAte, taxas);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return new Serie(taxas, dia);
                } catch (java.io.IOException | RuntimeException ex) {
                    LOG.log(System.Logger.Level.WARNING, "Consulta do CDI indisponível: " + ex.getMessage());
                }
            }
            if (!taxas.containsKey(dia)) return new Serie(taxas, dia);
        }
        return new Serie(taxas, null);
    }

    /** Valida a resposta antes de gravar e mantém imutáveis taxas já usadas em fechamentos. */
    private void baixar(LocalDate inicio, LocalDate fim, Map<LocalDate,BigDecimal> taxas)
            throws java.io.IOException, InterruptedException {
        var uri = URI.create(SGS + "&dataInicial=" + BR.format(inicio) + "&dataFinal=" + BR.format(fim));
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new java.io.IOException("SGS HTTP " + response.statusCode());
        var dados = new TreeMap<LocalDate,BigDecimal>();
        for (var item : json.readValue(response.body(), Cotacao[].class)) {
            var dia = LocalDate.parse(item.data(), BR);
            var taxa = new BigDecimal(item.valor());
            if (dia.isBefore(inicio) || dia.isAfter(fim) || taxa.signum() < 0 || taxa.scale() > 10
                    || dados.put(dia, taxa) != null) throw new java.io.IOException("Cotação inesperada do SGS");
        }
        for (var item : dados.entrySet()) {
            db.sql("INSERT INTO cdi_daily(rate_date, percent_day) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(item.getKey(),item.getValue()).update();
            taxas.putIfAbsent(item.getKey(),item.getValue());
        }
    }
}
