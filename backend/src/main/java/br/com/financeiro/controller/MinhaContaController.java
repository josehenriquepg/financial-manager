package br.com.financeiro.controller;

import br.com.financeiro.service.MinhaConta;
import br.com.financeiro.service.MinhaConta.Credencial;
import br.com.financeiro.service.MinhaConta.Estado;
import br.com.financeiro.service.MinhaConta.Perfil;
import br.com.financeiro.service.Sessao;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
@RestController
@RequestMapping("/api/me")
public class MinhaContaController {
    private final MinhaConta service;

    MinhaContaController(MinhaConta service) {
        this.service = service;
    }

    @PutMapping
    public Sessao.Usuario atualizar(@RequestBody Perfil perfil) {
        return service.atualizar(perfil);
    }

    @GetMapping("/gemini")
    public Estado estado() {
        return service.estado();
    }

    @PutMapping("/gemini")
    public Estado salvar(@RequestBody Credencial dados) {
        return service.salvar(dados);
    }

    @DeleteMapping("/gemini")
    public Estado remover() {
        return service.remover();
    }
}
