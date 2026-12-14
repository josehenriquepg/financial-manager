package br.com.financeiro;

import java.time.*;
import java.util.*;
import java.security.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import static br.com.financeiro.AnaliseMensal.*;

@Service
class Relatorios {
    enum Origem { LOCAL, IA }
    record Registro(String periodo, Origem origem, Instant criado, Metricas metricas, Relatorio relatorio) {}
    record Historico(boolean iaDisponivel,List<Registro> registros) {}
    private final JdbcClient db;
    private final Investimentos investimentos;
    private final ConsultorIA ia;
    private final ChavesGemini chaves;
    private final ObjectMapper json;
    private static final String COLUNAS = "periodo, origem, criado, metricas, relatorio";

    Relatorios(JdbcClient db,Investimentos investimentos,ConsultorIA ia,ObjectMapper json,ChavesGemini chaves) {
        this.chaves=chaves;
        this.db=db;
        this.investimentos=investimentos;
        this.ia=ia;
        this.json=json;
    }

    /** Reconstrói a fotografia original, sem recalcular o patrimônio histórico. */
    private Registro ler(java.sql.ResultSet rs,int linha) throws java.sql.SQLException {
        return new Registro(YearMonth.from(rs.getObject(1,LocalDate.class)).toString(),
            Origem.valueOf(rs.getString(2)),rs.getTimestamp(3).toInstant(),
            json.readValue(rs.getString(4),Metricas.class),json.readValue(rs.getString(5),Relatorio.class));
    }

    /** Retorna a última versão por mês e origem, sem chamada ao provedor. */
    Historico historico(boolean anual) {
        var lista=db.sql("SELECT DISTINCT ON (periodo,origem) "+COLUNAS+
            " FROM financial_report WHERE usuario=? ORDER BY periodo DESC,origem,criado DESC")
            .param(chave(anual)).query(this::ler).list();
        return new Historico(chaves.configurada(),lista);
    }

    /** Mantém o histórico mensal existente e separa a janela anual dentro do schema do usuário. */
    private String chave(boolean anual){return Investimentos.USUARIO+(anual?"-12":"");}

    /** Serializa pedidos no servidor local único e reaproveita o resultado para métricas idênticas. */
    synchronized Registro gerar(YearMonth mes,Origem origem,boolean anual) {
        var id=chave(anual);
        var dados=investimentos.resumo(mes,anual);
        var bytes=json.writeValueAsBytes(origem==Origem.IA ? List.of(ia.versao(),dados) : dados);
        String hash;
        try {
            hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
        var salvo=db.sql("SELECT "+COLUNAS+" FROM financial_report WHERE usuario=? AND periodo=? AND origem=? AND assinatura=?")
            .params(id,mes.atDay(1),origem.name(),hash).query(this::ler).optional();
        if (salvo.isPresent()) return salvo.get();
        var resultado=origem==Origem.IA ? ia.gerar(dados,anual,chaves.obter()) : local(dados,anual);
        return db.sql("""
            INSERT INTO financial_report(usuario,periodo,origem,assinatura,metricas,relatorio)
            VALUES (?,?,?,?,cast(? as jsonb),cast(? as jsonb))
            RETURNING periodo,origem,criado,metricas,relatorio
            """).params(id,mes.atDay(1),origem.name(),hash,json.writeValueAsString(dados),
                json.writeValueAsString(resultado)).query(this::ler).single();
    }
}
