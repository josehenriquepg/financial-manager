package br.com.financeiro.controller;

import br.com.financeiro.service.Contas;
import br.com.financeiro.service.Contas.Ajuste;
import br.com.financeiro.service.Contas.Cadastro;
import br.com.financeiro.service.Contas.Painel;
import br.com.financeiro.service.Contas.Transferencia;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/accounts")
public class ContasController {
    private final Contas service;

    ContasController(Contas service) {
        this.service = service;
    }

    @GetMapping
    public Painel listar(@RequestParam String month) {
        return service.listar(month);
    }

    @PostMapping
    public long criar(@RequestBody Cadastro c) {
        return service.criar(c);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@PathVariable long id,@RequestBody Cadastro c) {
        service.editar(id, c);
    }

    @PostMapping("/transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transferir(@RequestBody Transferencia t) {
        service.transferir(t);
    }

    @PostMapping("/{id}/reconcile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void conciliar(@PathVariable long id,@RequestBody Ajuste ajuste) {
        service.conciliar(id, ajuste);
    }
}
