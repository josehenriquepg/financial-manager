package br.com.financeiro.controller;

import br.com.financeiro.service.Agenda;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Agenda.*;
import org.springframework.http.HttpStatus;
import java.util.*;

@RestController
@RequestMapping("/api/schedules")
public class AgendaController {
    private final Agenda service;

    AgendaController(Agenda service) {
        this.service = service;
    }

    @GetMapping
    public List<Regra> listar() {
        return service.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void criar(@RequestBody Pedido p) {
        service.criar(p);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id) {
        service.excluir(id);
    }

    @PostMapping("/sync")
    public int processar() {
        return service.processar();
    }
}
