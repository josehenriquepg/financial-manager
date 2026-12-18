package br.com.financeiro.controller;

import br.com.financeiro.service.PicPayPdf;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.PicPayPdf.*;
import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api/statements")
public class PicPayPdfController {
    private final PicPayPdf service;

    PicPayPdfController(PicPayPdf service) {
        this.service = service;
    }

    @PostMapping(value="/picpay",consumes="application/pdf")
    public List<Movimento> ler(jakarta.servlet.http.HttpServletRequest request) throws IOException {
        return service.ler(request.getInputStream());
    }
}
