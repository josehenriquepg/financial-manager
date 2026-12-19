package br.com.financeiro.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 *
 * @author josé henrique
 */
public interface CotacaoService {
    record Preco(String ticker, BigDecimal valorBRL, Instant consultadoEm) {}
    record Atualizacao(int atualizados, List<String> falhas, Instant atualizadoEm) {}

    Preco consultar(String ticker, Carteira.Classe classe);
    Atualizacao atualizar();
}
