package br.com.financeiro.controller;

import br.com.financeiro.service.LedgerService;
import br.com.financeiro.service.RendimentoCdi;
import br.com.financeiro.service.SavingsService;

import org.springframework.web.bind.annotation.*;
import br.com.financeiro.service.LedgerService.*;
import org.springframework.http.HttpStatus;
import java.util.*;
import br.com.financeiro.service.Ledger.*;
import org.springframework.http.ProblemDetail;

@RestController
@RequestMapping("/api")
public class LedgerController {
    private final LedgerService service;

    LedgerController(LedgerService service) {
        this.service = service;
    }

    @GetMapping("/savings/history")
    public SavingsService.PosicaoReal history(@RequestParam String month) {
        return service.history(month);
    }

    @GetMapping("/savings/yield")
    public RendimentoCdi.Fechamento projection(@RequestParam String month, @RequestParam java.math.BigDecimal cdiAnual) {
        return service.projection(month, cdiAnual);
    }

    @PostMapping("/savings")
    @ResponseStatus(HttpStatus.CREATED)
    public Movement transfer(@RequestBody Transfer input) {
        return service.transfer(input);
    }

    @PutMapping("/savings/goal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void goal(@RequestBody Goal input) {
        service.goal(input);
    }

    @GetMapping("/categories")
    public Map<String,String> categories() {
        return service.categories();
    }

    @GetMapping("/entries")
    public Summary list(@RequestParam String month, @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue="false") boolean annual) {
        return service.list(month, q, annual);
    }

    @GetMapping("/entries/{id}")
    public Entry get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public Entry create(@RequestBody Input input) {
        return service.create(input);
    }

    @PutMapping("/entries/{id}")
    public Entry update(@PathVariable UUID id, @RequestParam long version, @RequestBody Input input) {
        return service.update(id, version, input);
    }

    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam long version) {
        service.delete(id, version);
    }

    /** Traduz erros de validação para HTTP 400 com mensagem em português. */
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage());
    }
}
