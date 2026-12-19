package br.com.financeiro.service;

import br.com.financeiro.service.AnaliseMensal.Ideia;
import br.com.financeiro.service.AnaliseMensal.Metricas;
import br.com.financeiro.service.AnaliseMensal.Plano;
import br.com.financeiro.service.AnaliseMensal.Relatorio;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static br.com.financeiro.service.AnaliseMensal.AVISO;
import static br.com.financeiro.service.AnaliseMensal.local;

/** Envia somente sinais agregados e recebe textos. Valores e percentuais ficam no servidor local.
 *
 * @author josé henrique
 */
@Service
class ConsultorIA {
    private static final String PROMPT = """
        Você é um educador financeiro brasileiro. Escreva em português do Brasil, com linguagem simples e direta.
        Interprete somente os indicadores apresentados. Não faça cálculos. Não invente renda, despesas,
        patrimônio, rentabilidade, preço, taxa, notícias, perfil de risco, objetivos ou prazos do usuário.
        Escreva um diagnóstico de até três frases curtas e três metas distintas e verificáveis para o próximo mês.
        Em ideiasInvestimento, proponha de uma a três alternativas concretas para estudar e ações práticas.
        Para cada alternativa, conecte a justificativa a um sinal do diagnóstico e explique em que
        situação ela deixaria de fazer sentido. Dê alternativas distintas, evitando repetir a mesma justificativa.
        Em risco, descreva um cenário adverso e a consequência prática para quem precisa do dinheiro.
        Em proximoPasso, diga onde conferir as condições e quais dois critérios comparar para o mesmo prazo.
        Exemplos de critérios: carência e prazo de crédito do resgate, custos e valor líquido simulado,
        concentração da carteira e oscilação. Evite frases vagas, superlativos e suposições de garantia.
        Escreva no máximo duas frases curtas por campo. Não declare que uma opção é ideal ou sem risco.
        Se não houver sobra, priorize organizar o orçamento, sem sugerir compras ou novos aportes.
        Se faltar histórico, explique quais dados levantar antes de decidir. Se a reserva estiver baixa ou
        incerta, priorize estudar liquidez e segurança, por exemplo Tesouro Selic e CDB com liquidez diária.
        Com reserva e verba disponíveis, considere as classes do plano; em renda variável, compare ações
        de empresas com ETFs diversificados e explique como avaliar endividamento, resultados e concentração.
        Se não houver meta, sugira definir objetivo, horizonte e tolerância a perdas antes de escolher produtos.
        Para cripto, destaque volatilidade e custódia. Não indique ordens de compra ou venda, não prometa
        ganhos e não dê cotações ou valores monetários. Os exemplos são educativos, sem recomendação individual.
        Se o CDI estiver pendente, sinalize que a cobertura da reserva pode estar incompleta.
        Responda apenas no JSON solicitado, sem Markdown.
        """;

    private final ObjectMapper json;
    private final String modelo;
    private final JsonNode schema;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    ConsultorIA(ObjectMapper json,
                @Value("${GEMINI_MODEL:gemini-3.1-flash-lite}") String modelo) throws IOException {
        this.json=json;
        this.modelo=modelo;
        this.schema=json.readTree(new ClassPathResource("diagnostico.schema.json").getContentAsByteArray());
    }


    /** Separa o cache do provedor anterior e de outras versões de modelo e prompt. */
    String versao() { return "gemini-ideias-v2:"+modelo; }

    /** Reduz a cobertura a uma faixa sem transmitir saldos ou prazos exatos. */
    private String cobertura(Metricas m) {
        var meses=m.carteira().mesesCobertos();
        if (meses==null) return "sem histórico suficiente";
        if (meses.compareTo(BigDecimal.valueOf(3))<0) return "abaixo de três meses";
        return meses.compareTo(BigDecimal.valueOf(6))<0 ? "três a seis meses" : "seis meses ou mais";
    }

    /** Lista explícita de sinais permitidos. Nunca serializa o relatório ou o fluxo completo. */
    String corpo(Metricas m) {return corpo(m,false);}

    private String corpo(Metricas m,boolean anual) {
        var base=local(m,anual);
        var f=m.fluxo();
        var sinais=Map.of(
            "classificacao",base.scoreSaudeFinanceira().classificacao(),
            "resultado",f.receita().signum()==0 && f.despesa().signum()==0 ? "sem registros" :
                f.saldoMes().signum()<0 ? "déficit" : f.saldoMes().signum()==0 ? "equilíbrio" : "superávit",
            "sobraDisponivel",f.disponivel().signum()>0,
            "reserva",cobertura(m),
            "cdiPendente",m.carteira().cdiPendente(),
            "haDespesasAcimaDaMedia",!base.alertasGastos().isEmpty(),
            "taxaPoupanca",f.taxaPoupanca()==null?"indefinida":f.taxaPoupanca().signum()<=0?"sem poupança":"positiva",
            "haRecorrencias",!f.recorrentes().isEmpty(),
            "metasDefinidas",m.carteira().alocacao().stream().anyMatch(a->a.meta()!=null),
            "classesDoPlano",base.planoAcaoInvestimentos().stream().map(Plano::classeAtivo).toList());
        var config=Map.of("responseMimeType","application/json","responseJsonSchema",schema);
        return json.writeValueAsString(Map.of(
            "systemInstruction",Map.of("parts",List.of(Map.of("text",PROMPT+(anual?" O diagnóstico abrange 12 meses. Compare com os 12 anteriores e proponha ações para o próximo mês.":"")))),
            "contents",List.of(Map.of("role","user","parts",List.of(Map.of("text",json.writeValueAsString(sinais))))),
            "generationConfig",config));
    }

    /** Faz uma única chamada sob demanda. A credencial segue no cabeçalho, sem aparecer na URL. */
    Relatorio gerar(Metricas metricas,boolean anual,String chave) {
        if (chave==null||chave.isBlank()) throw new IllegalStateException("Configure o Gemini em Minha conta.");
        if (!modelo.matches("[A-Za-z0-9._-]+")) throw new IllegalStateException("Confira GEMINI_MODEL.");
        try {
            var url="https://generativelanguage.googleapis.com/v1beta/models/"+modelo+":generateContent";
            var req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("x-goog-api-key",chave).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corpo(metricas,anual))).build();
            var resposta=client.send(req,HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode()==429) throw new IllegalStateException("Cota do Gemini atingida. Tente mais tarde ou use o diagnóstico local.");
            if (resposta.statusCode()!=200) throw new IllegalStateException("Gemini indisponível (HTTP "+resposta.statusCode()+"). Confira a chave e o modelo.");
            return interpretar(resposta.body(),local(metricas,anual));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Análise interrompida.");
        } catch (IOException ex) {
            throw new IllegalStateException("Falha na conexão com o Gemini. Use o diagnóstico local ou tente novamente.");
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Resposta inválida do Gemini. O relatório não foi salvo.");
        }
    }

    record Texto(String diagnosticoGeral,List<String> metasProximoMes,List<Ideia> ideiasInvestimento) {}

    /** Rejeita texto vazio e conteúdos excessivos. */
    private static boolean valido(String texto) {
        return texto!=null && !texto.isBlank() && texto.length()<=900;
    }

    /** Aceita somente geração completa e recompõe o relatório com os cálculos locais imutáveis. */
    Relatorio interpretar(String resposta,Relatorio base) {
        var candidato=json.readTree(resposta).path("candidates").path(0);
        if (!"STOP".equals(candidato.path("finishReason").asText()))
            throw new IllegalArgumentException("Geração incompleta.");
        var buffer=new StringBuilder();
        for (var parte:candidato.path("content").path("parts"))
            if (!parte.path("thought").asBoolean(false) && parte.has("text")) buffer.append(parte.path("text").asText());
        if (buffer.isEmpty()) throw new IllegalArgumentException("Sem texto.");
        var texto=json.readValue(buffer.toString(),Texto.class);
        var metas=texto.metasProximoMes();
        var ideias=texto.ideiasInvestimento();
        if (!valido(texto.diagnosticoGeral()) || texto.diagnosticoGeral().lines().count()>3 ||
            metas==null || metas.size()!=3 || !metas.stream().allMatch(ConsultorIA::valido) ||
            ideias==null || ideias.isEmpty() || ideias.size()>3 ||
            ideias.stream().anyMatch(i->i==null || !valido(i.alternativa()) || !valido(i.justificativa())
                || !valido(i.risco()) || !valido(i.proximoPasso())))
            throw new IllegalArgumentException("Conteúdo incompleto.");
        return new Relatorio(base.scoreSaudeFinanceira(),texto.diagnosticoGeral(),base.alertasGastos(),
            base.planoAcaoInvestimentos(),metas,AVISO,ideias);
    }
}
