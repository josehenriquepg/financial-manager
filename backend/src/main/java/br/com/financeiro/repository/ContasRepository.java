package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroContas;
import br.com.financeiro.service.Contas.Mudanca;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface ContasRepository extends JpaRepository<RegistroContas, Long>, Apoio {

    public record CadastroConta(long id,String nome,String banco,String tipo,String cor) {}

    public record Total(String categoria,BigInteger valor) {}

    @Query(value = """
            SELECT name
            FROM bank_account
            WHERE id = :id FOR UPDATE
            """, nativeQuery = true)
    Optional<String> bloquearDados(@Param("id") long id);

    default Optional<String> bloquear(long id) {
        return bloquearDados(id).map(v -> cifra().ler("bank_account.name", v));
    }

    @Query(value = """
            SELECT category, sum(cents)
            FROM ledger_entry
            WHERE account_id = :id AND entry_date <= :ate
            GROUP BY category
            UNION ALL
            SELECT 'Rendimentos', coalesce(sum(gross_cents-iof_cents-ir_cents-cents), 0)
            FROM savings_movement
            WHERE account_id = :id AND movement_date <= :ate
            UNION ALL
            SELECT 'Rendimentos', coalesce(sum(cents), 0)
            FROM bank_change
            WHERE account_id = :id AND movement_date <= :ate
            """, nativeQuery = true)
    List<Object[]> totaisDados(
            @Param("id") long id,
            @Param("ate") LocalDate ate);

    default List<Total> totais(long id, LocalDate ate) {
        return totaisDados(id, ate).stream().map(r -> new Total(
                        (String) r[0],
                        ((BigDecimal) r[1]).toBigIntegerExact())).toList();
    }

    @Query(value = """
            SELECT id, name, bank, kind, color
            FROM bank_account
            ORDER BY id
            """, nativeQuery = true)
    List<Object[]> contasDados();

    default List<CadastroConta> contas() {
        return contasDados().stream().map(r -> new CadastroConta(
                        ((Number) r[0]).longValue(),
                        cifra().ler("bank_account.name", (String) r[1]),
                        cifra().ler("bank_account.bank", (String) r[2]),
                        (String) r[3],
                        (String) r[4])).toList();
    }

    @Query(value = """
            SELECT account_id, movement_date, description, cents
            FROM bank_change
            WHERE movement_date BETWEEN :inicio AND :fim
            ORDER BY movement_date DESC, id DESC
            """, nativeQuery = true)
    List<Object[]> extratoDados(
            @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim);

    default List<Mudanca> extrato(LocalDate inicio, LocalDate fim) {
        return extratoDados(inicio, fim).stream().map(r -> new Mudanca(
                        ((Number) r[0]).longValue(),
                        data(r[1]),
                        cifra().ler("bank_change.description", (String) r[2]),
                        ((Number) r[3]).longValue())).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO bank_account(name, bank, kind, color)
            VALUES (:nome, :banco, :tipo, :cor)
            """, nativeQuery = true)
    int criarDados(
            @Param("nome") String nome,
            @Param("banco") String banco,
            @Param("tipo") String tipo,
            @Param("cor") String cor);

    @Query(value = """
            SELECT currval(pg_get_serial_sequence('bank_account', 'id'))
            """, nativeQuery = true)
    long criarId();

    @Transactional
    default long criar(String nome, String banco, String tipo, String cor) {
        criarDados(cifra().gravar("bank_account.name", nome), cifra().gravar("bank_account.bank", banco), tipo, cor);
        return criarId();
    }

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE bank_account
            SET name = :nome, bank = :banco, kind = :tipo, color = :cor
            WHERE id = :id
            """, nativeQuery = true)
    int editarDados(
            @Param("nome") String nome,
            @Param("banco") String banco,
            @Param("tipo") String tipo,
            @Param("cor") String cor,
            @Param("id") long id);

    default int editar(String nome, String banco, String tipo, String cor, long id) {
        return editarDados(cifra().gravar("bank_account.name", nome), cifra().gravar("bank_account.bank", banco), tipo, cor, id);
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO bank_change(account_id, movement_date, description, cents, transfer_id)
            VALUES (:id, :data, :descricao, :valor, :ref)
            """, nativeQuery = true)
    int movimentarDados(
            @Param("id") long id,
            @Param("data") LocalDate data,
            @Param("descricao") String descricao,
            @Param("valor") long valor,
            @Param("ref") UUID ref);

    default int movimentar(long id, LocalDate data, String descricao, long valor, UUID ref) {
        return movimentarDados(id, data, cifra().gravar("bank_change.description", descricao), valor, ref);
    }
}
