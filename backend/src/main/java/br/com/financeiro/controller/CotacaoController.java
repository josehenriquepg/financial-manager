package br.com.financeiro.controller;

import br.com.financeiro.service.CotacaoService;
import br.com.financeiro.service.Carteira.Classe;
import org.springframework.web.bind.annotation.*;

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
