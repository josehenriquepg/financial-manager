package br.com.financeiro.controller;

import br.com.financeiro.service.Backup;
import br.com.financeiro.service.Backup.Arquivo;
import br.com.financeiro.service.Backup.Pedido;
import br.com.financeiro.service.Backup.Resumo;
import java.io.IOException;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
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
