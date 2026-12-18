package br.com.financeiro.controller;

import br.com.financeiro.service.Contas;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Contas.*;
import org.springframework.http.HttpStatus;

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
