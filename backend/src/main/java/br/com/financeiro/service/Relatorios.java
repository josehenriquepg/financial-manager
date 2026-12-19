package br.com.financeiro.service;

import br.com.financeiro.repository.RelatoriosRepository;
import br.com.financeiro.service.AnaliseMensal.Metricas;
import br.com.financeiro.service.AnaliseMensal.Relatorio;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import static br.com.financeiro.service.AnaliseMensal.local;

/**
 *
 * @author josé henrique
 */
@Service
public class Relatorios {
    public enum Origem { LOCAL, IA }
    public record Registro(String periodo, Origem origem, Instant criado, Metricas metricas, Relatorio relatorio) {}
    public record Historico(boolean iaDisponivel,List<Registro> registros) {}
    private final RelatoriosRepository repository;
    private final Investimentos investimentos;
    private final ConsultorIA ia;
    private final ChavesGemini chaves;
    private final ObjectMapper json;

    Relatorios(RelatoriosRepository repository,Investimentos investimentos,ConsultorIA ia,ObjectMapper json,ChavesGemini chaves) {
        this.chaves=chaves;
        this.repository = repository;
        this.investimentos=investimentos;
        this.ia=ia;
        this.json=json;
    }

    /** Retorna a última versão por mês e origem, sem chamada ao provedor. */
    public Historico historico(boolean anual) {
        var lista=repository.historico(chave(anual));
        return new Historico(chaves.configurada(),lista);
    }

    /** Mantém o histórico mensal existente e separa a janela anual dentro do schema do usuário. */
    private String chave(boolean anual){return Investimentos.USUARIO+(anual?"-12":"");}

    /** Serializa pedidos no servidor local único e reaproveita o resultado para métricas idênticas. */
    public synchronized Registro gerar(YearMonth mes,Origem origem,boolean anual) {
        var id=chave(anual);
        var dados=investimentos.resumo(mes,anual);
        var bytes=json.writeValueAsBytes(origem==Origem.IA ? List.of(ia.versao(),dados) : dados);
        String hash;
        try {
            hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
        var salvo=repository.buscar(id,mes.atDay(1),origem.name(),hash);
        if (salvo.isPresent()) return salvo.get();
        var resultado=origem==Origem.IA ? ia.gerar(dados,anual,chaves.obter()) : local(dados,anual);
        return repository.salvar(id,mes.atDay(1),origem.name(),hash,json.writeValueAsString(dados),
                json.writeValueAsString(resultado));
    }
}
