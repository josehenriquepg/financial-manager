package br.com.financeiro.controller;

import br.com.financeiro.service.PicPayPdf;
import br.com.financeiro.service.PicPayPdf.Movimento;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
@RestController
@RequestMapping("/api/statements")
public class PicPayPdfController {
    private final PicPayPdf service;

    PicPayPdfController(PicPayPdf service) {
        this.service = service;
    }

    @PostMapping(value="/picpay",consumes="application/pdf")
    public List<Movimento> ler(HttpServletRequest request) throws IOException {
        return service.ler(request.getInputStream());
    }
}
