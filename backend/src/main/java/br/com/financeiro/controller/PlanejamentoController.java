package br.com.financeiro.controller;

import br.com.financeiro.service.Planejamento;
import br.com.financeiro.service.Planejamento.Painel;
import br.com.financeiro.service.Planejamento.Pedido;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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
