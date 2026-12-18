package br.com.financeiro.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.ObjectMapper;

interface RepositorioJdbc {
    AcessoJdbc acesso();
}

record AcessoJdbc(JdbcClient db, JdbcTemplate jdbc, ObjectMapper json) {}
