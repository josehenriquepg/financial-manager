package br.com.financeiro;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static br.com.financeiro.Carteira.*;

@RestController
@RequestMapping("/api")
class PatrimonioController {
    private final Investimentos investimentos;
    private final Relatorios relatorios;

    PatrimonioController(Investimentos investimentos,Relatorios relatorios) {
        this.investimentos=investimentos;
        this.relatorios=relatorios;
    }

    /** Posições atuais e orçamento calculado para o período. */
    @GetMapping("/investments")
    Painel painel(@RequestParam String month) { return investimentos.painel(Ledger.month(month)); }

    /** Cadastra uma posição manual com identificador próprio. */
    @PostMapping("/investments")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,UUID> criar(@RequestBody Cadastro ativo) {
        var id=UUID.randomUUID();
        investimentos.salvar(id,null,ativo);
        return Map.of("id",id);
    }

    /** Atualiza os preços e os demais campos da posição. */
    @PutMapping("/investments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void atualizar(@PathVariable UUID id,@RequestParam long version,@RequestBody Cadastro ativo) {
        conferir(investimentos.salvar(id,version,ativo));
    }

    /** Remove uma posição manual sem tocar no extrato bancário. */
    @DeleteMapping("/investments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable UUID id,@RequestParam long version) {
        conferir(investimentos.excluir(id,version));
    }

    /** Evita sobrescrever edições de outra aba. */
    private void conferir(boolean alterado) {
        if (!alterado) throw new ResponseStatusException(HttpStatus.CONFLICT,"Posição alterada ou removida. Recarregue a carteira.");
    }

    /** Salva a distribuição alvo completa. */
    @PutMapping("/investments/targets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void metas(@RequestBody Map<Classe,BigDecimal> metas) { investimentos.definir(metas); }

    /** Consulta as análises já pagas ou geradas localmente. */
    @GetMapping("/reports")
    Relatorios.Historico historico(@RequestParam(defaultValue="false") boolean annual) { return relatorios.historico(annual); }

    record Pedido(String periodo,Relatorios.Origem origem) {}

    /** A geração externa exige um pedido explícito com origem IA. */
    @PostMapping(value="/reports",consumes="application/json")
    Relatorios.Registro gerar(@RequestBody Pedido pedido,@RequestParam(defaultValue="false") boolean annual) {
        if (pedido.origem()==null) throw new IllegalArgumentException("Escolha a origem do relatório.");
        return relatorios.gerar(Ledger.month(pedido.periodo()),pedido.origem(),annual);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail indisponivel(IllegalStateException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,ex.getMessage());
    }
}
