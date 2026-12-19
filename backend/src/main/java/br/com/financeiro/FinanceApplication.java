package br.com.financeiro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 *
 * @author josé henrique
 */
@SpringBootApplication
public class FinanceApplication {
    /** Inicia a API, configura a conexão e aplica o esquema SQL antes de receber requisições. */
    public static void main(String[] args) {
        SpringApplication.run(FinanceApplication.class, args);
    }
}
