package br.com.financeiro.service;

import br.com.financeiro.repository.CdiHistoricoRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Consulta somente datas públicas. Valores, percentuais contratados e saldos nunca saem do gerenciador.
 *
 * @author josé henrique
 */
@Service
class CdiHistorico {
    private static final String SGS = "https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados?formato=json";
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
        .withResolverStyle(ResolverStyle.STRICT);
    private final CdiHistoricoRepository repository;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final System.Logger LOG = System.getLogger(CdiHistorico.class.getName());

    /** Recebe a conexão do cache e o conversor JSON do Spring. */
    CdiHistorico(CdiHistoricoRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    record Cotacao(String data, String valor) {}
    record Serie(NavigableMap<LocalDate,BigDecimal> taxas, LocalDate pendente) {}

    Serie estimar(Serie serie, LocalDate fim) {
        var taxas = new TreeMap<>(serie.taxas());
        var limite = serie.pendente().minusDays(10);
        repository.taxas(limite, serie.pendente()).stream()
            .filter(t -> CalendarioFinanceiro.diasUteis(t.getKey(), t.getKey().plusDays(1)) > 0)
            .forEach(t -> taxas.putIfAbsent(t.getKey(), t.getValue()));
        var ultima = taxas.lowerKey(serie.pendente());
        for (var dia = serie.pendente(); dia.isBefore(fim); dia = dia.plusDays(1)) {
            if (CalendarioFinanceiro.diasUteis(dia, dia.plusDays(1)) == 0) continue;
            if (taxas.containsKey(dia)) ultima = dia;
            else taxas.put(dia, ultima != null && !ultima.isBefore(dia.minusDays(10))
                    ? taxas.get(ultima) : BigDecimal.ZERO);
        }
        return new Serie(taxas, serie.pendente());
    }

    /** Busca somente períodos faltantes, em janelas de até um ano e fora dos bloqueios financeiros. */
    synchronized Serie obter(LocalDate inicio, LocalDate fim) {
        var taxas = new TreeMap<LocalDate,BigDecimal>();
        if (inicio == null || !inicio.isBefore(fim)) return new Serie(taxas, null);
        repository.taxas(inicio, fim)
            .stream().filter(t -> CalendarioFinanceiro.diasUteis(t.getKey(), t.getKey().plusDays(1)) > 0)
            .forEach(t -> taxas.put(t.getKey(),t.getValue()));
        LocalDate consultadoAte = inicio.minusDays(1);
        for (var dia = inicio; dia.isBefore(fim); dia = dia.plusDays(1)) {
            if (taxas.containsKey(dia) || CalendarioFinanceiro.diasUteis(dia, dia.plusDays(1)) == 0) continue;
            if (dia.isAfter(consultadoAte)) {
                consultadoAte = dia.plusYears(1).isBefore(fim) ? dia.plusYears(1).minusDays(1) : fim.minusDays(1);
                try {
                    baixar(dia.minusDays(10), consultadoAte, taxas);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return new Serie(taxas, dia);
                } catch (IOException | RuntimeException ex) {
                    LOG.log(System.Logger.Level.WARNING, "Consulta do CDI indisponível.");
                }
            }
            if (!taxas.containsKey(dia)) return new Serie(taxas, dia);
        }
        return new Serie(taxas, null);
    }

    /** Valida a resposta antes de gravar e mantém imutáveis taxas já usadas em fechamentos. */
    private void baixar(LocalDate inicio, LocalDate fim, Map<LocalDate,BigDecimal> taxas)
            throws IOException, InterruptedException {
        var uri = URI.create(SGS + "&dataInicial=" + BR.format(inicio) + "&dataFinal=" + BR.format(fim));
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) return;
        if (response.statusCode() != 200) throw new IOException("SGS HTTP " + response.statusCode());
        var dados = new TreeMap<LocalDate,BigDecimal>();
        for (var item : json.readValue(response.body(), Cotacao[].class)) {
            var dia = LocalDate.parse(item.data(), BR);
            var taxa = new BigDecimal(item.valor());
            if (dia.isBefore(inicio) || dia.isAfter(fim) || taxa.signum() < 0 || taxa.scale() > 10
                    || dados.put(dia, taxa) != null) throw new IOException("Cotação inesperada do SGS");
        }
        for (var item : dados.entrySet()) {
            repository.guardar(item.getKey(),item.getValue());
            if (CalendarioFinanceiro.diasUteis(item.getKey(), item.getKey().plusDays(1)) > 0)
                taxas.putIfAbsent(item.getKey(),item.getValue());
        }
    }
}
