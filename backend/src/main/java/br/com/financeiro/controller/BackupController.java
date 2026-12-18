package br.com.financeiro.controller;

import br.com.financeiro.service.Backup;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.Backup.*;
import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api/backup")
public class BackupController {
    private final Backup service;

    BackupController(Backup service) {
        this.service = service;
    }

    @PostMapping("/export")
    public Arquivo exportar(@RequestBody Pedido p) throws IOException {
        return service.exportar(p);
    }

    @PostMapping("/preview")
    public Resumo conferir(@RequestBody Pedido p) {
        return service.conferir(p);
    }

    @PostMapping("/restore")
    public Map<String, Boolean> restaurar(@RequestBody Pedido p) {
        return service.restaurar(p);
    }
}
