package br.com.financeiro.repository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class ConfiguracaoJdbc {
    private final AcessoJdbc acesso;

    ConfiguracaoJdbc(JdbcClient db, JdbcTemplate jdbc, ObjectMapper json) {
        acesso = new AcessoJdbc(db, jdbc, json);
    }

    @Bean
    AgendaRepository agendaRepository() {
        return () -> acesso;
    }

    @Bean
    BackupRepository backupRepository() {
        return () -> acesso;
    }

    @Bean
    CartoesRepository cartoesRepository() {
        return () -> acesso;
    }

    @Bean
    CdiHistoricoRepository cdiHistoricoRepository() {
        return () -> acesso;
    }

    @Bean
    ChavesGeminiRepository chavesGeminiRepository() {
        return () -> acesso;
    }

    @Bean
    ContasRepository contasRepository() {
        return () -> acesso;
    }

    @Bean
    ExtratoRepository extratoRepository() {
        return () -> acesso;
    }

    @Bean
    InvestimentosRepository investimentosRepository() {
        return () -> acesso;
    }

    @Bean
    LedgerRepository ledgerRepository() {
        return () -> acesso;
    }

    @Bean
    MinhaContaRepository minhaContaRepository() {
        return () -> acesso;
    }

    @Bean
    PlanejamentoRepository planejamentoRepository() {
        return () -> acesso;
    }

    @Bean
    RelatoriosRepository relatoriosRepository() {
        return () -> acesso;
    }

    @Bean
    SavingsRepository savingsRepository() {
        return () -> acesso;
    }

    @Bean
    SessaoRepository sessaoRepository() {
        return () -> acesso;
    }
}
