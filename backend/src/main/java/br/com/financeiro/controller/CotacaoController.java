package br.com.financeiro.controller;

import br.com.financeiro.service.Carteira.Classe;
import br.com.financeiro.service.CotacaoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
@RestController
@RequestMapping("/api/investments/quotes")
public class CotacaoController {
    private final CotacaoService service;

    CotacaoController(CotacaoService service) {
        this.service = service;
    }

    @GetMapping("/{ticker}")
    public CotacaoService.Preco consultar(@PathVariable String ticker,
            @RequestParam(defaultValue="RENDA_VARIÁVEL") Classe classe) {
        return service.consultar(ticker, classe);
    }

    @PostMapping
    public CotacaoService.Atualizacao atualizar() {
        return service.atualizar();
    }
}
