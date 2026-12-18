package br.com.financeiro.controller;

import br.com.financeiro.service.Extrato;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Extrato.*;

@RestController
@RequestMapping("/api/statements")
public class ExtratoController {
    private final Extrato service;

    ExtratoController(Extrato service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public Resultado revisar(@RequestBody Pedido p) {
        return service.revisar(p);
    }

    @PostMapping("/import")
    public Resultado importar(@RequestBody Pedido p) {
        return service.importar(p);
    }
}
