package br.com.financeiro.service;

import br.com.financeiro.repository.AgendaRepository;
import br.com.financeiro.repository.LedgerRepository;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
@Service
public class Agenda {

    private final AgendaRepository repository;
    private final LedgerRepository ledger;

    Agenda(AgendaRepository repository, LedgerRepository ledger) {
        this.repository = repository;
        this.ledger = ledger;
    }

    public record Regra(UUID id, LocalDate start, LocalDate end, LocalDate next, String frequency,
            String description, String category, long cents, long accountId) {

    }

    public record Pedido(String start, String end, String frequency, String description, String category, String value, long accountId) {

    }

    // Usa a data original como âncora para recuperar o dia 31 após meses curtos.
    static LocalDate proxima(LocalDate inicio, LocalDate atual, String frequencia) {
        return switch (frequencia) {
            case "ONCE" ->
                null;
            case "WEEKLY" ->
                atual.plusWeeks(1);
            case "MONTHLY" ->
                inicio.plusMonths(ChronoUnit.MONTHS.between(
                YearMonth.from(inicio), YearMonth.from(atual)) + 1);
            case "YEARLY" ->
                inicio.plusYears(atual.getYear() - inicio.getYear() + 1L);
            default ->
                throw new IllegalArgumentException("Frequência inválida.");
        };
    }

    // Lista regras da carteira atual, com as próximas ocorrências primeiro.
    public List<Regra> listar() {
        return repository.listar(false);
    }

    // Valida o lançamento e contabiliza a primeira parcela se já estiver vencida.
    @Transactional
    public void criar(Pedido p) {
        var item = new Ledger.Input(p.start(), p.category(), p.description(), null, p.value(), p.accountId())
                .validate(UUID.randomUUID(), 0);
        LocalDate fim = null;
        try {
            if (p.end() != null && !p.end().isBlank()) {
                fim = LocalDate.parse(p.end());
            }
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("Data final inválida.");
        }
        if (item.date().isBefore(hoje()) || (fim != null && (fim.isBefore(item.date()) || fim.getYear() > 9999))) {
            throw new IllegalArgumentException("Use início a partir de hoje e fim igual ou posterior.");
        }
        if (p.frequency() == null) {
            throw new IllegalArgumentException("Informe a frequência.");
        }
        proxima(item.date(), item.date(), p.frequency());
        if ("13º salário".equals(item.category()) && (!Set.of(1, 12).contains(item.date().getMonthValue())
                || !Set.of("ONCE", "YEARLY").contains(p.frequency()))) {
            throw new IllegalArgumentException("Agende o 13º em dezembro ou janeiro, uma vez ou anualmente.");
        }
        repository.inserir(item.id(), item.date(), fim, item.date(), p.frequency(), item.description(), item.category(), item.cents(), item.accountId());
        processar();
    }

    // Mantém os lançamentos já efetivados ao remover uma regra.
    public void excluir(UUID id) {
        repository.excluir(id);
    }

    private LocalDate hoje() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }

    // Bloqueia as regras até confirmar lançamentos e avanço da data na mesma transação.
    @Transactional
    public int processar() {
        int total = 0;
        var hoje = hoje();
        for (var r : repository.listar(true)) {
            LocalDate dia = r.next();
            while (dia != null && !dia.isAfter(hoje)) {
                ledger.insert(new Ledger.Input(dia.toString(), r.category(), r.description(), r.cents(), null, r.accountId())
                        .validate(UUID.randomUUID(), 0));
                total++;
                dia = proxima(r.start(), dia, r.frequency());
                if (dia != null && (dia.getYear() > 9999 || r.end() != null && dia.isAfter(r.end()))) {
                    dia = null;
                }
            }
            repository.avancar(dia,r.id());
        }
        return total;
    }

    List<Long> usuariosAtivos() {
        return repository.usuariosAtivos();
    }
}
