package br.com.financeiro;

import br.com.financeiro.Ledger.*;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class LedgerController {
    private final LedgerRepository repository;

    private final SavingsService savings;

    /** Recebe o repositório de lançamentos e o serviço de saldo e reserva. */
    LedgerController(LedgerRepository repository, SavingsService savings) {
        this.savings = savings;
        this.repository = repository;
    }

    record Transfer(String type, String value, java.math.BigDecimal percentualCdi,Long accountId) {}

    /** Retorna o rendimento pelo CDI diário do BCB, com a primeira data faltante se houver. */
    @GetMapping("/savings/history")
    SavingsService.PosicaoReal history(@RequestParam String month) {
        return savings.historico(Ledger.month(month));
    }

    /** Simula o fechamento com uma taxa anual em fração, sem alterar o saldo registrado. */
    @GetMapping("/savings/yield")
    RendimentoCdi.Fechamento projection(@RequestParam String month, @RequestParam java.math.BigDecimal cdiAnual) {
        return savings.projection(Ledger.month(month), cdiAnual);
    }
    record Goal(String value) {}

    /** Registra um depósito ou resgate na data atual de São Paulo. */
    @PostMapping("/savings")
    @ResponseStatus(HttpStatus.CREATED)
    Movement transfer(@RequestBody Transfer input) {
        return savings.transfer(input.type(), input.value(), input.percentualCdi(),
            "WITHDRAW".equals(input.type()) ? savings.prepararResgate() : null,input.accountId()==null?0:input.accountId());
    }

    /** Define ou substitui a meta da reserva sem movimentar dinheiro. */
    @PutMapping("/savings/goal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void goal(@RequestBody Goal input) {
        savings.goal(input.value());
    }

    /** Entrega a classificação usada para preencher o formulário de lançamentos. */
    @GetMapping("/categories")
    Map<String,String> categories() {
        return Ledger.CATEGORIES;
    }

    /** Consulta o fechamento mensal e o extrato do cofrinho, com pesquisa opcional. */
    @GetMapping("/entries")
    Summary list(@RequestParam String month, @RequestParam(defaultValue = "") String q,
                 @RequestParam(defaultValue="false") boolean annual) {
        var period = Ledger.month(month);
        return savings.summary(period, q,annual);
    }

    /** Retorna o lançamento solicitado ou HTTP 404 se ele já não existir. */
    @GetMapping("/entries/{id}")
    Entry get(@PathVariable UUID id) {
        return repository.find(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Lançamento não encontrado."));
    }

    /** Valida a entrada e cria um lançamento com identificador gerado no servidor. */
    @PostMapping("/entries")
    @ResponseStatus(HttpStatus.CREATED)
    Entry create(@RequestBody Input input) {
        return repository.insert(input.validate(UUID.randomUUID(), 0));
    }

    /** Substitui um lançamento após conferir os campos e a versão enviada. */
    @PutMapping("/entries/{id}")
    Entry update(@PathVariable UUID id, @RequestParam long version, @RequestBody Input input) {
        return repository.update(input.validate(id, version)).orElseThrow(() -> conflict(id));
    }

    /** Remove a versão indicada e informa conflitos ao cliente. */
    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @RequestParam long version) {
        if (!repository.delete(id, version)) throw conflict(id);
    }

    /** Distingue lançamento removido (404) de uma versão que ficou desatualizada (409). */
    private ResponseStatusException conflict(UUID id) {
        get(id);
        return new ResponseStatusException(HttpStatus.CONFLICT, "Lançamento alterado. Recarregue os dados.");
    }

    /** Traduz erros de validação para HTTP 400 com mensagem em português. */
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage());
    }
}
