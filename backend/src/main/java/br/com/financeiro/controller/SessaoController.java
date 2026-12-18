package br.com.financeiro.controller;

import br.com.financeiro.service.Sessao;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Sessao.*;
import org.springframework.http.HttpStatus;
import java.util.*;

@RestController
@RequestMapping("/api/auth")
public class SessaoController {
    private final Sessao service;

    SessaoController(Sessao service) {
        this.service = service;
    }

    @GetMapping("/session")
    public Estado estado() {
        return service.estado();
    }

    @PostMapping("/users")
    public Usuario cadastrar(@RequestBody Pedido p) {
        return service.cadastrar(p);
    }

    @PostMapping("/login")
    public Usuario entrar(@RequestBody Pedido p) {
        return service.entrar(p);
    }

    @GetMapping("/users")
    public List<Usuario> usuarios() {
        return service.usuarios();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sair() {
        service.sair();
    }
}
