package br.com.financeiro.controller;

import br.com.financeiro.service.Cartoes;
import br.com.financeiro.service.Cartoes.Cadastro;
import br.com.financeiro.service.Cartoes.Compra;
import br.com.financeiro.service.Cartoes.Destino;
import br.com.financeiro.service.Cartoes.Pagamento;
import br.com.financeiro.service.Cartoes.Painel;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
@RestController
@RequestMapping("/api/cards")
public class CartoesController {
    private final Cartoes service;

    CartoesController(Cartoes service) {
        this.service = service;
    }

    @GetMapping
    public List<Painel> listar(@RequestParam String month) {
        return service.listar(month);
    }

    @PostMapping
    public long criar(@RequestBody Cadastro c) {
        return service.criar(c);
    }

    @PostMapping("/{id}/charges")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void comprar(@PathVariable long id,@RequestBody Compra p) {
        service.comprar(id, p);
    }

    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pagar(@PathVariable long id,@RequestBody Pagamento p) {
        service.pagar(id, p);
    }

    @PostMapping("/{id}/items/{item}/refund")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void estornar(@PathVariable long id,@PathVariable long item,@RequestBody Destino destino) {
        service.estornar(id, item, destino);
    }

    @PostMapping("/{id}/items/{item}/advance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void antecipar(@PathVariable long id,@PathVariable long item) {
        service.antecipar(id, item);
    }

    @PostMapping("/{id}/charges/{charge}/stop")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void parar(@PathVariable long id,@PathVariable long charge) {
        service.parar(id, charge);
    }
}
