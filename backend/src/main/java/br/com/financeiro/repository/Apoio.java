package br.com.financeiro.repository;

import java.sql.Date;
import java.time.LocalDate;
import tools.jackson.databind.ObjectMapper;

/**
 *
 * @author josé henrique
 */
interface Apoio {
    Cifra cifra();
    ObjectMapper json();

    default LocalDate data(Object valor) {
        return valor instanceof Date dia ? dia.toLocalDate() : (LocalDate) valor;
    }
}
