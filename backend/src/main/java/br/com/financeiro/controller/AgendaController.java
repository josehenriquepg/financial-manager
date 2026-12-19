package br.com.financeiro.controller;

import br.com.financeiro.service.Agenda;
import br.com.financeiro.service.Agenda.Pedido;
import br.com.financeiro.service.Agenda.Regra;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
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
