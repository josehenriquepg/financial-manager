package br.com.financeiro.service;

import br.com.financeiro.repository.LedgerRepository;
import br.com.financeiro.service.Ledger.Entry;
import br.com.financeiro.service.Ledger.Input;
import br.com.financeiro.service.Ledger.Movement;
import br.com.financeiro.service.Ledger.Summary;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 *
 * @author josé henrique
 */
@Service
public class LedgerService {
    private final LedgerRepository repository;

    private final SavingsService savings;

    /** Recebe o repositório de lançamentos e o serviço de saldo e reserva. */
    LedgerService(LedgerRepository repository, SavingsService savings) {
        this.savings = savings;
        this.repository = repository;
    }

    public record Transfer(String type, String value, BigDecimal percentualCdi,Long accountId) {}

    /** Retorna o rendimento pelo CDI diário do BCB, com a primeira data faltante se houver. */
    public SavingsService.PosicaoReal history(String month) {
        return savings.historico(Ledger.month(month));
    }

    /** Simula o fechamento com uma taxa anual em fração, sem alterar o saldo registrado. */
    public RendimentoCdi.Fechamento projection(String month, BigDecimal cdiAnual) {
        return savings.projection(Ledger.month(month), cdiAnual);
    }
    public record Goal(String value) {}

    /** Registra um depósito ou resgate na data atual de São Paulo. */
    public Movement transfer(Transfer input) {
        return savings.transfer(input.type(), input.value(), input.percentualCdi(),
            "WITHDRAW".equals(input.type()) ? savings.prepararResgate() : null,input.accountId()==null?0:input.accountId());
    }

    /** Define ou substitui a meta da reserva sem movimentar dinheiro. */
    public void goal(Goal input) {
        savings.goal(input.value());
    }

    /** Entrega a classificação usada para preencher o formulário de lançamentos. */
    public Map<String,String> categories() {
        return Ledger.CATEGORIES;
    }

    /** Consulta o fechamento mensal e o extrato do cofrinho, com pesquisa opcional. */
    public Summary list(String month, String q, boolean annual) {
        var period = Ledger.month(month);
        return savings.summary(period, q,annual);
    }

    /** Retorna o lançamento solicitado ou HTTP 404 se ele já não existir. */
    public Entry get(UUID id) {
        return repository.find(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Lançamento não encontrado."));
    }

    /** Valida a entrada e cria um lançamento com identificador gerado no servidor. */
    public Entry create(Input input) {
        return repository.insert(input.validate(UUID.randomUUID(), 0));
    }

    /** Substitui um lançamento após conferir os campos e a versão enviada. */
    public Entry update(UUID id, long version, Input input) {
        return repository.update(input.validate(id, version)).orElseThrow(() -> conflict(id));
    }

    /** Remove a versão indicada e informa conflitos ao cliente. */
    public void delete(UUID id, long version) {
        if (!repository.delete(id, version)) throw conflict(id);
    }

    /** Distingue lançamento removido (404) de uma versão que ficou desatualizada (409). */
    private ResponseStatusException conflict(UUID id) {
        get(id);
        return new ResponseStatusException(HttpStatus.CONFLICT, "Lançamento alterado. Recarregue os dados.");
    }

}
