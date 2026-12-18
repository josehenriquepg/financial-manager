package br.com.financeiro.controller;

import br.com.financeiro.service.Planejamento;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Planejamento.*;
import org.springframework.http.HttpStatus;
import java.util.*;

@RestController
@RequestMapping("/api/planning")
public class PlanejamentoController {
    private final Planejamento service;

    PlanejamentoController(Planejamento service) {
        this.service = service;
    }

    @GetMapping
    public Painel painel(@RequestParam String month,@RequestParam(defaultValue="false") boolean annual) {
        return service.painel(month, annual);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void criar(@RequestBody Pedido p) {
        service.criar(p);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable UUID id,@RequestBody Pedido p) {
        service.editar(id, p);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id,@RequestParam long version) {
        service.excluir(id, version);
    }
}
