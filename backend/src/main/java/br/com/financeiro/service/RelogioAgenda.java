package br.com.financeiro.service;

import br.com.financeiro.UsuarioBanco;

import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class RelogioAgenda {

    private final Agenda agenda;

    RelogioAgenda(Agenda agenda) {
        this.agenda = agenda;
    }

    // Retoma dias perdidos com o servidor desligado e limpa o contexto após  cada carteira.
    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    public void executar() {
        for (long id : agenda.usuariosAtivos()) {
            try {
                UsuarioBanco.selecionar(id);
                agenda.processar();
            } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(Agenda.class).error("Falha na agenda da carteira {}. Nova tentativa em um minuto.", id);
            } finally {
                UsuarioBanco.limpar();
            }
        }
    }
}
