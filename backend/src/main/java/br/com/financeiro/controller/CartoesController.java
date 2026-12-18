package br.com.financeiro.controller;

import br.com.financeiro.service.Cartoes;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Cartoes.*;
import org.springframework.http.HttpStatus;
import java.util.*;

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
