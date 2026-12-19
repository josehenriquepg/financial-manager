package br.com.financeiro.service;

import br.com.financeiro.UsuarioBanco;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 *
 * @author josé henrique
 */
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
                LoggerFactory.getLogger(Agenda.class).error("Falha na agenda. Nova tentativa em um minuto.");
            } finally {
                UsuarioBanco.limpar();
            }
        }
    }
}
