package br.com.financeiro.service;

import br.com.financeiro.service.AnaliseMensal.Ideia;
import br.com.financeiro.service.AnaliseMensal.Metricas;
import br.com.financeiro.service.Carteira.Alocacao;
import br.com.financeiro.service.Carteira.Classe;
import br.com.financeiro.service.Carteira.Indicadores;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static br.com.financeiro.service.AnaliseMensal.agregar;
import static br.com.financeiro.service.AnaliseMensal.local;
import static br.com.financeiro.service.Carteira.Classe.CRIPTO;
import static br.com.financeiro.service.Carteira.Classe.OUTROS;
import static br.com.financeiro.service.Carteira.Classe.RENDA_FIXA;
import static br.com.financeiro.service.Carteira.Classe.RENDA_VARIÁVEL;
import static br.com.financeiro.service.Carteira.calcular;
import static br.com.financeiro.service.Carteira.validarMetas;
import static java.math.BigDecimal.TEN;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 *
 * @author josé henrique
 */
class PatrimonioTest {
    private final Map<Classe,BigDecimal> metas=Map.of(RENDA_FIXA,valueOf(60),RENDA_VARIÁVEL,valueOf(30),
        CRIPTO,TEN,OUTROS,ZERO);

    private Indicadores carteira(BigDecimal verba) {
        return calcular(List.of(),valueOf(500),valueOf(600),valueOf(580),false,metas,valueOf(100),verba);
    }

    @Test void equilibrioSemVendaECoberturaLiquida() {
        var c=carteira(valueOf(100));
        assertEquals(400,c.aporteIdeal().intValueExact());
        assertEquals(300,c.alocacao().get(1).paraEquilibrar().intValueExact());
        assertEquals(75,c.alocacao().get(1).aporteSugerido().intValueExact());
        assertEquals(25,c.alocacao().get(2).aporteSugerido().intValueExact());
        assertEquals(new BigDecimal("5.80"),c.mesesCobertos());
        assertEquals(new BigDecimal("20.00"),c.retornoPercentual());
    }

    @Test void preservaCentavosENaoSugereVendas() {
        for(int centavos=0;centavos<=1000;centavos++){
            var verba=valueOf(centavos,2);
            var soma=carteira(verba).alocacao().stream().map(Alocacao::aporteSugerido).reduce(ZERO,BigDecimal::add);
            assertEquals(0,soma.compareTo(verba));
        }
        var alvo=Map.of(RENDA_FIXA,ZERO,RENDA_VARIÁVEL,valueOf(100),CRIPTO,ZERO,OUTROS,ZERO);
        assertNull(calcular(List.of(),TEN,TEN,TEN,false,alvo,ZERO,TEN).aporteIdeal());
        assertThrows(IllegalArgumentException.class,()->validarMetas(Map.of(OUTROS,TEN)));
    }

    private Ledger.Entry gasto(String nome,long valor) {
        return new Ledger.Entry(UUID.randomUUID(),LocalDate.of(2026,12,1),"Farmácia",nome,valor,0);
    }

    private Metricas exemplo(){
        var conta=new Ledger.Savings(BigInteger.ZERO,BigInteger.ZERO,BigInteger.valueOf(10000),LocalDate.now(),null,List.of());
        var mes=Ledger.summarize(YearMonth.of(2026,12),List.of(gasto("Dado privado",20000),
            new Ledger.Entry(UUID.randomUUID(),LocalDate.now(),"Salário","Empresa privada",40000,0)),"",BigInteger.ZERO,conta);
        var antigo=List.of(gasto("Dado privado",10000));
        return new Metricas(agregar(mes,List.of(antigo,antigo,antigo)),carteira(valueOf(100)));
    }

    @Test void agregaRecorrenciasEProtegeDescricao() throws Exception {
        var m=exemplo();
        assertEquals(100,m.fluxo().top5().getFirst().variacaoPercentual().intValueExact());
        assertEquals(1,m.fluxo().recorrentes().size());
        assertEquals(0,new BigDecimal("0.5").compareTo(m.fluxo().taxaPoupanca()));
        var json=new ObjectMapper();
        var cliente=new ConsultorIA(json,"teste");
        var body=cliente.corpo(m);
        for(String texto:List.of("segredo","Dado privado","Empresa privada","userId","instituicao","ticker"))
            assertFalse(body.contains(texto));
        assertTrue(json.readTree(body).path("generationConfig").has("responseJsonSchema"));
        for(String campo:List.of("valorAtual","receitaTotal","Farmácia","patrimonioTotal","valorSugerido","200.00"))
            assertFalse(body.contains(campo));
    }

    @Test void rejeitaPontuacaoInventadaERecusas() throws Exception {
        var json=new ObjectMapper();
        var cliente=new ConsultorIA(json,"teste");
        var base=local(exemplo());
        var texto=new ConsultorIA.Texto("Exemplo",List.of("Um","Dois","Três"),
            List.of(new Ideia("ETF","Diversificação","Oscilação","Comparar custos")));
        var resposta=json.writeValueAsString(Map.of("candidates",List.of(Map.of("finishReason","STOP","content",
            Map.of("parts",List.of(Map.of("text",json.writeValueAsString(texto))))))));
        var r=cliente.interpretar(resposta,base);
        assertEquals(base.scoreSaudeFinanceira(),r.scoreSaudeFinanceira());
        assertEquals(base.planoAcaoInvestimentos(),r.planoAcaoInvestimentos());
        assertEquals("ETF",r.ideiasInvestimento().getFirst().alternativa());
        assertThrows(IllegalArgumentException.class,()->cliente.interpretar(resposta.replace("STOP","SAFETY"),base));
        assertThrows(IllegalArgumentException.class,()->cliente.interpretar(resposta.replace("Oscilação",""),base));
        assertThrows(IllegalArgumentException.class,()->cliente.interpretar("{}",base));
        assertThrows(IllegalStateException.class,()->cliente.gerar(exemplo(),false,""));
    }

    @Test void evitaDivisaoPorZero() {
        var conta=new Ledger.Savings(BigInteger.ZERO,BigInteger.ZERO,BigInteger.ZERO,LocalDate.now(),null,List.of());
        var mes=Ledger.summarize(YearMonth.of(2026,12),List.of(gasto("Teste",100)),"",BigInteger.ZERO,conta);
        var f=agregar(mes,List.of(List.of(),List.of(),List.of()));
        assertNull(f.taxaPoupanca());
        assertNull(f.top5().getFirst().variacaoPercentual());
        assertEquals(0,f.disponivel().signum());
        assertNull(calcular(List.of(),ZERO,ZERO,ZERO,false,Map.of(),ZERO,ZERO).mesesCobertos());
    }
}

