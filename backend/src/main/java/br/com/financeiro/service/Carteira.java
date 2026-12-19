package br.com.financeiro.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;
import static java.math.RoundingMode.CEILING;
import static java.math.RoundingMode.DOWN;
import static java.math.RoundingMode.HALF_UP;

/** Valores monetários em reais. Os percentuais usam a escala de 0 a 100.
 *
 * @author josé henrique
 */
public final class Carteira {
    private Carteira() {}

    public enum Classe { RENDA_FIXA, RENDA_VARIÁVEL, CRIPTO, OUTROS }
    public record Cadastro(String nome, String ticker, Classe classe, String instituicao,
        BigDecimal quantidade, BigDecimal precoMedio, BigDecimal valorAtual,
        String liquidez, BigDecimal rentabilidadeEsperada) {
        /** Valida limites antes da persistência para impedir arredondamentos silenciosos. */
        void validar() {
            if (nome == null || nome.isBlank() || nome.length()>100 || instituicao == null ||
                instituicao.isBlank() || instituicao.length()>100 || classe == null ||
                (ticker != null && ticker.length()>25) || liquidez == null ||
                !liquidez.matches("DIARIA|NO_VENCIMENTO|D[+][0-9]{1,4}|OUTRA"))
                throw new IllegalArgumentException("Confira nome, instituição, classe, ticker e liquidez.");
            if (!decimal(quantidade,16,12) || quantidade.signum()<=0 || !decimal(precoMedio,16,12)
                || precoMedio.signum()<0 || !decimal(valorAtual,16,2) || valorAtual.signum()<0
                || (rentabilidadeEsperada!=null && !decimal(rentabilidadeEsperada,6,4)))
                throw new IllegalArgumentException("Quantidade, preço, valor ou rentabilidade inválidos.");
        }
        /** Confere a precisão decimal suportada no PostgreSQL. */
        private boolean decimal(BigDecimal n,int inteiros,int casas) {
            return n!=null && n.scale()<=casas && n.scale()>=-inteiros && n.precision()-n.scale()<=inteiros;
        }
    }
    public record Ativo(UUID id, long versao, Cadastro dados, BigDecimal valorInvestido) {}
    public record Alocacao(Classe classe, BigDecimal valor, BigDecimal atual, BigDecimal meta,
        BigDecimal desvio, BigDecimal paraEquilibrar, BigDecimal aporteSugerido) {}
    public record Indicadores(BigDecimal patrimonioTotal, BigDecimal totalAportado, BigDecimal lucroBruto,
        BigDecimal retornoPercentual, BigDecimal reservaDiaria, BigDecimal mediaGastos,
        BigDecimal mesesCobertos, BigDecimal aporteIdeal, BigDecimal orcamento,
        boolean cdiPendente, List<Alocacao> alocacao) {}
    public record Painel(List<Ativo> ativos, BigDecimal cofrinho, Indicadores indicadores) {}

    /** Calcula uma razão percentual sem atribuir zero a uma base inexistente. */
    static BigDecimal percentual(BigDecimal parte, BigDecimal base) {
        return base.signum()==0 ? null : parte.movePointRight(2).divide(base,2,HALF_UP);
    }

    /** Exige uma meta explícita para cada classe e soma de 100% sem tolerância de arredondamento. */
    static void validarMetas(Map<Classe,BigDecimal> metas) {
        if (metas==null || metas.size()!=Classe.values().length ||
            metas.values().stream().anyMatch(p -> p==null || p.scale()>2 || p.scale() < -2 ||
                p.signum()<0 || p.compareTo(valueOf(100))>0) ||
            metas.values().stream().reduce(ZERO,BigDecimal::add).compareTo(valueOf(100))!=0)
            throw new IllegalArgumentException("Preencha as quatro metas com até duas casas, somando 100%.");
    }

    /** Inclui o cofrinho pelo bruto no patrimônio e pelo líquido na cobertura de emergência. */
    static Indicadores calcular(List<Ativo> ativos, BigDecimal principal, BigDecimal bruto, BigDecimal liquido,
            boolean pendente, Map<Classe,BigDecimal> metas, BigDecimal media, BigDecimal orcamento) {
        var saldos = new EnumMap<Classe,BigDecimal>(Classe.class);
        for (var c:Classe.values()) saldos.put(c,ZERO);
        saldos.put(Classe.RENDA_FIXA,bruto);
        var investido = principal;
        var reserva = liquido;
        for (var a:ativos) {
            investido = investido.add(a.valorInvestido());
            saldos.merge(a.dados().classe(),a.dados().valorAtual(),BigDecimal::add);
            if ("DIARIA".equals(a.dados().liquidez())) reserva = reserva.add(a.dados().valorAtual());
        }
        var total = saldos.values().stream().reduce(ZERO,BigDecimal::add);
        var lucro = total.subtract(investido);
        var teto = total;
        boolean possivel = !metas.isEmpty();
        if (possivel) {
            validarMetas(metas);
            // O menor patrimônio sem vendas precisa comportar cada posição na proporção alvo.
            for (var c:Classe.values()) {
                var meta = metas.get(c);
                if (meta.signum()>0) teto = teto.max(saldos.get(c).movePointRight(2).divide(meta,2,CEILING));
                else if (saldos.get(c).signum()>0) possivel = false;
            }
        }
        var ideal = possivel ? teto.subtract(total) : null;
        var completo = possivel ? distribuir(saldos,metas,total,ideal) : Map.<Classe,BigDecimal>of();
        var plano = distribuir(saldos,metas,total,orcamento);
        var linhas = new ArrayList<Alocacao>();
        for (var c:Classe.values()) {
            var atual = total.signum()==0 ? ZERO : percentual(saldos.get(c),total);
            var meta = metas.get(c);
            linhas.add(new Alocacao(c,saldos.get(c),atual,meta,meta==null ? null : atual.subtract(meta),
                completo.get(c),plano.getOrDefault(c,ZERO)));
        }
        return new Indicadores(total,investido,lucro,percentual(lucro,investido),reserva,media,
            media.signum()>0 ? reserva.divide(media,2,HALF_UP) : null,ideal,orcamento,pendente,List.copyOf(linhas));
    }

    /** Distribui pelos déficits após o aporte. Maiores restos recebem os centavos residuais. */
    private static Map<Classe,BigDecimal> distribuir(Map<Classe,BigDecimal> saldos,Map<Classe,BigDecimal> metas,
                                           BigDecimal total,BigDecimal verba) {
        var plano = new EnumMap<Classe,BigDecimal>(Classe.class);
        if (metas.isEmpty()) return plano;
        var deficit = new EnumMap<Classe,BigDecimal>(Classe.class);
        for (var c:Classe.values()) {
            var alvo = total.add(verba).multiply(metas.get(c)).movePointLeft(2);
            deficit.put(c,alvo.subtract(saldos.get(c)).max(ZERO));
            plano.put(c,ZERO);
        }
        var soma = deficit.values().stream().reduce(ZERO,BigDecimal::add);
        if (soma.signum()==0 || verba.signum()==0) return plano;
        var resto = new EnumMap<Classe,BigDecimal>(Classe.class);
        var falta = verba;
        for (var c:Classe.values()) {
            var peso = verba.multiply(deficit.get(c));
            var valor = peso.divide(soma,2,DOWN);
            plano.put(c,valor);
            resto.put(c,peso.subtract(valor.multiply(soma)));
            falta = falta.subtract(valor);
        }
        resto.entrySet().stream().sorted(Map.Entry.<Classe,BigDecimal>comparingByValue().reversed())
            .limit(falta.movePointRight(2).longValueExact())
            .forEach(e -> plano.merge(e.getKey(),valueOf(1,2),BigDecimal::add));
        return plano;
    }
}
