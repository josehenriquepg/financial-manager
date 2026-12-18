package br.com.financeiro.controller;

import br.com.financeiro.service.Investimentos;
import br.com.financeiro.service.Ledger;
import br.com.financeiro.service.Relatorios;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import static br.com.financeiro.service.Carteira.*;

@RestController
@RequestMapping("/api")
public class PatrimonioController {
    private final Investimentos investimentos;
    private final Relatorios relatorios;

    PatrimonioController(Investimentos investimentos,Relatorios relatorios) {
        this.investimentos=investimentos;
        this.relatorios=relatorios;
    }

    /** Posições atuais e orçamento calculado para o período. */
    @GetMapping("/investments")
    public Painel painel(@RequestParam String month) { return investimentos.painel(Ledger.month(month)); }

    /** Cadastra uma posição manual com identificador próprio. */
    @PostMapping("/investments")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,UUID> criar(@RequestBody Cadastro ativo) {
        return Map.of("id",investimentos.criar(ativo));
    }

    /** Atualiza os preços e os demais campos da posição. */
    @PutMapping("/investments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizar(@PathVariable UUID id,@RequestParam long version,@RequestBody Cadastro ativo) {
        investimentos.atualizar(id,version,ativo);
    }

    /** Remove uma posição manual sem tocar no extrato bancário. */
    @DeleteMapping("/investments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id,@RequestParam long version) {
        investimentos.remover(id,version);
    }

    /** Salva a distribuição alvo completa. */
    @PutMapping("/investments/targets")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void metas(@RequestBody Map<Classe,BigDecimal> metas) { investimentos.definir(metas); }

    /** Consulta as análises já pagas ou geradas localmente. */
    @GetMapping("/reports")
    public Relatorios.Historico historico(@RequestParam(defaultValue="false") boolean annual) { return relatorios.historico(annual); }

    record Pedido(String periodo,Relatorios.Origem origem) {}

    /** A geração externa exige um pedido explícito com origem IA. */
    @PostMapping(value="/reports",consumes="application/json")
    public Relatorios.Registro gerar(@RequestBody Pedido pedido,@RequestParam(defaultValue="false") boolean annual) {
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
