package br.com.financeiro.service;

import br.com.financeiro.repository.InvestimentosRepository;
import br.com.financeiro.service.Carteira.Classe;
import br.com.financeiro.service.CotacaoService.Atualizacao;
import br.com.financeiro.service.CotacaoService.Preco;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 *
 * @author josé henrique
 */
@Service
class CotacaoServiceImpl implements CotacaoService {
    private final InvestimentosRepository repository;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final Map<String, Preco> cache = new LinkedHashMap<>();
    private final Map<String, Instant> pausa = new HashMap<>();

    CotacaoServiceImpl(InvestimentosRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Override
    public Preco consultar(String ticker, Classe classe) {
        boolean cripto = classe == Classe.CRIPTO;
        if (!cripto && classe != Classe.RENDA_VARIÁVEL)
            throw new IllegalArgumentException("Classe sem cotação automática.");
        String codigo = ticker.strip().toUpperCase(Locale.ROOT);
        if (!cripto && codigo.endsWith(".SA")) codigo = codigo.substring(0,codigo.length()-3);
        if (!codigo.matches("[A-Z0-9]{1,16}")) throw new IllegalArgumentException("Ticker inválido.");
        String simbolo = codigo + (cripto ? "BRL" : ".SA");
        return buscar(codigo, simbolo, cripto);
    }

    private synchronized Preco buscar(String codigo, String simbolo, boolean cripto) {
        Instant agora = Instant.now();
        Preco anterior = cache.get(simbolo);
        if (anterior != null && anterior.consultadoEm().plusSeconds(300).isAfter(agora)) return anterior;
        String base = cripto ? "https://api.binance.com/api/v3/ticker/price?symbol="
                : "https://query1.finance.yahoo.com/v8/finance/chart/";
        if (pausa.getOrDefault(base, Instant.EPOCH).isAfter(agora)) throw indisponivel();
        try {
            URI uri = URI.create(base + simbolo + (cripto ? "" : "?interval=1d&range=5d"));
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                    .header("User-Agent","Mozilla/5.0 MeuFinanceiro/1.0").GET().build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()==429) pausa.put(base, agora.plusSeconds(120));
            if (response.statusCode()!=200) throw indisponivel();
            var root = json.readTree(response.body());
            var dados = cripto ? root : root.at("/chart/result/0/meta");
            if (!simbolo.equals(dados.path("symbol").asString("")) ||
                    (!cripto && !"BRL".equals(dados.path("currency").asString("")))) throw indisponivel();
            var campo = dados.path(cripto ? "price" : "regularMarketPrice");
            var valor = campo.isNumber() ? campo.decimalValue() : new BigDecimal(campo.asString(""));
            if (valor.signum()<=0) throw indisponivel();
            var preco = new Preco(codigo,valor,Instant.now());
            if (cache.size()>=512) cache.remove(cache.keySet().iterator().next());
            cache.put(simbolo,preco);
            return preco;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw indisponivel();
        } catch (IOException | JacksonException | NumberFormatException e) {
            throw indisponivel();
        }
    }

    private ResponseStatusException indisponivel() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Cotação indisponível em reais.");
    }

    @Override
    public Atualizacao atualizar() {
        var falhas = new ArrayList<String>();
        int atualizados = 0;
        Instant ultima = null;
        for (var ativo : repository.ativos()) {
            var a = ativo.dados();
            if (a.ticker()==null || a.ticker().isBlank() ||
                    (a.classe()!=Classe.RENDA_VARIÁVEL && a.classe()!=Classe.CRIPTO)) continue;
            try {
                var preco = consultar(a.ticker(),a.classe());
                var total = preco.valorBRL().multiply(a.quantidade()).setScale(2,RoundingMode.HALF_UP);
                if (total.precision()>18 || total.signum()==0 ||
                        (total.compareTo(a.valorAtual())!=0 && !repository.atualizarValor(ativo.id(),ativo.versao(),total))) {
                    falhas.add(a.ticker());
                    continue;
                }
                atualizados++;
                if (ultima==null || preco.consultadoEm().isAfter(ultima)) ultima=preco.consultadoEm();
            } catch (IllegalArgumentException | ResponseStatusException e) {
                falhas.add(a.ticker());
            }
        }
        return new Atualizacao(atualizados,List.copyOf(falhas),ultima);
    }
}
