package br.com.financeiro.repository;

import br.com.financeiro.repository.Modelos.RegistroCartoes;
import br.com.financeiro.service.Cartoes.Cartao;
import br.com.financeiro.service.Cartoes.Item;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author josé henrique
 */
public interface CartoesRepository extends JpaRepository<RegistroCartoes, Long>, Apoio {

    @Query(value = """
            SELECT id, name, color, limit_cents, closing_day, due_day
            FROM credit_card
            ORDER BY id
            """, nativeQuery = true)
    List<Object[]> cartoesDados();

    default List<Cartao> cartoes() {
        return cartoesDados().stream().map(r -> new Cartao(
                        ((Number) r[0]).longValue(),
                        cifra().ler("credit_card.name", (String) r[1]),
                        (String) r[2],
                        ((Number) r[3]).longValue(),
                        ((Number) r[4]).intValue(),
                        ((Number) r[5]).intValue())).toList();
    }

    @Query(value = """
            SELECT id
            FROM credit_card
            WHERE id = :id FOR UPDATE
            """, nativeQuery = true)
    List<Long> bloquear(@Param("id") long id);

    @Query(value = """
            SELECT i.id, i.charge_id, c.description, c.category, i.purchase_date, i.due_date, i.seq, i.parts,
                i.cents, i.paid, i.refunded, c.recurring, c.active
            FROM card_item i
            JOIN card_charge c ON c.id = i.charge_id
            WHERE c.card_id = :id
            ORDER BY i.due_date, i.purchase_date, i.id
            """, nativeQuery = true)
    List<Object[]> itensDados(@Param("id") long id);

    default List<Item> itens(long id) {
        return itensDados(id).stream().map(r -> new Item(
                        ((Number) r[0]).longValue(),
                        ((Number) r[1]).longValue(),
                        cifra().ler("card_charge.description", (String) r[2]),
                        (String) r[3],
                        data(r[4]),
                        data(r[5]),
                        ((Number) r[6]).intValue(),
                        ((Number) r[7]).intValue(),
                        ((Number) r[8]).longValue(),
                        ((Number) r[9]).longValue(),
                        (Boolean) r[10],
                        (Boolean) r[11],
                        (Boolean) r[12])).toList();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO credit_card(name, color, limit_cents, closing_day, due_day)
            VALUES (:nome, :cor, :limite, :fechamento, :vencimento)
            """, nativeQuery = true)
    int criarDados(
            @Param("nome") String nome,
            @Param("cor") String cor,
            @Param("limite") long limite,
            @Param("fechamento") int fechamento,
            @Param("vencimento") int vencimento);

    @Query(value = """
            SELECT currval(pg_get_serial_sequence('credit_card', 'id'))
            """, nativeQuery = true)
    long criarId();

    @Transactional
    default long criar(String nome, String cor, long limite, int fechamento, int vencimento) {
        criarDados(cifra().gravar("credit_card.name", nome), cor, limite, fechamento, vencimento);
        return criarId();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO card_charge(card_id, description, category, purchased, recurring)
            VALUES (:id, :descricao, :categoria, :data, :recorrente)
            """, nativeQuery = true)
    int compraDados(
            @Param("id") long id,
            @Param("descricao") String descricao,
            @Param("categoria") String categoria,
            @Param("data") LocalDate data,
            @Param("recorrente") boolean recorrente);

    @Query(value = """
            SELECT currval(pg_get_serial_sequence('card_charge', 'id'))
            """, nativeQuery = true)
    long compraId();

    @Transactional
    default long compra(long id, String descricao, String categoria, LocalDate data, boolean recorrente) {
        compraDados(id, cifra().gravar("card_charge.description", descricao), categoria, data, recorrente);
        return compraId();
    }

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO card_item(charge_id, seq, parts, purchase_date, due_date, cents)
            VALUES (:compra, :numero, :parcelas, :data, :vencimento, :valor)
            """, nativeQuery = true)
    int parcela(
            @Param("compra") long compra,
            @Param("numero") int numero,
            @Param("parcelas") int parcelas,
            @Param("data") LocalDate data,
            @Param("vencimento") LocalDate vencimento,
            @Param("valor") long valor);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE card_item
            SET paid = paid + :valor
            WHERE id = :item
            """, nativeQuery = true)
    int pagar(
            @Param("valor") long valor,
            @Param("item") long item);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE card_item
            SET refunded = true
            WHERE id = :item
            """, nativeQuery = true)
    int estornar(@Param("item") long item);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE card_item
            SET due_date = :vencimento
            WHERE id = :item
            """, nativeQuery = true)
    int antecipar(
            @Param("vencimento") LocalDate vencimento,
            @Param("item") long item);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE card_charge
            SET active = false
            WHERE card_id = :id AND id = :compra AND recurring AND active
            """, nativeQuery = true)
    int cancelar(
            @Param("id") long id,
            @Param("compra") long compra);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE card_item
            SET refunded = true
            WHERE charge_id = :compra AND purchase_date > :data
            """, nativeQuery = true)
    int cancelarFuturas(
            @Param("compra") long compra,
            @Param("data") LocalDate data);
}
