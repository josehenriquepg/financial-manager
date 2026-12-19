package br.com.financeiro.controller;

import br.com.financeiro.service.Ledger.Entry;
import br.com.financeiro.service.Ledger.Input;
import br.com.financeiro.service.Ledger.Movement;
import br.com.financeiro.service.Ledger.Summary;
import br.com.financeiro.service.LedgerService;
import br.com.financeiro.service.LedgerService.Goal;
import br.com.financeiro.service.LedgerService.Transfer;
import br.com.financeiro.service.RendimentoCdi;
import br.com.financeiro.service.SavingsService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 *
 * @author josé henrique
 */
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
    public RendimentoCdi.Fechamento projection(@RequestParam String month, @RequestParam BigDecimal cdiAnual) {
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
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Confira os dados da movimentação.");
    }
}
