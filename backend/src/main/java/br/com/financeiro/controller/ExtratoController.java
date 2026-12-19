package br.com.financeiro.controller;

import br.com.financeiro.service.Extrato;
import br.com.financeiro.service.Extrato.Pedido;
import br.com.financeiro.service.Extrato.Resultado;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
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
