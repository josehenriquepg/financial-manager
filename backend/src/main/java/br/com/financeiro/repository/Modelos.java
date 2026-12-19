package br.com.financeiro.repository;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 *
 * @author josé henrique
 */
public final class Modelos {
    private Modelos() {}

    @Embeddable
    public record Chave(String usuario, LocalDate periodo, String origem, String assinatura) implements Serializable {}

    @Entity
    @Immutable
    @Table(name = "schedule")
    public static class RegistroAgenda {
        @Id
        private UUID id;
    }

    @Entity
    @Immutable
    @Table(name = "finance_user", schema = "public")
    public static class UsuarioPersistido {
        @Id
        private Long id;
    }

    @Entity
    @Immutable
    @Table(name = "credit_card")
    public static class RegistroCartoes {
        @Id
        private Long id;
    }

    @Entity
    @Immutable
    @Table(name = "cdi_daily")
    public static class RegistroCdiHistorico {
        @Id
        private LocalDate rate_date;
    }

    @Entity
    @Immutable
    @Table(name = "bank_account")
    public static class RegistroContas {
        @Id
        private Long id;
    }

    @Entity
    @Immutable
    @Table(name = "statement_link")
    public static class RegistroExtrato {
        @Id
        private UUID entry_id;
    }

    @Entity
    @Immutable
    @Table(name = "investment_asset")
    public static class RegistroInvestimentos {
        @Id
        private UUID id;
    }

    @Entity
    @Immutable
    @Table(name = "ledger_entry")
    public static class RegistroLedger {
        @Id
        private UUID id;
    }

    @Entity
    @Immutable
    @Table(name = "financial_plan")
    public static class RegistroPlanejamento {
        @Id
        private UUID id;
    }

    @Entity
    @Immutable
    @Table(name = "financial_report")
    public static class RegistroRelatorios {
        @EmbeddedId
        private Chave id;
    }

    @Entity
    @Immutable
    @Table(name = "savings_movement")
    public static class RegistroSavings {
        @Id
        private Long id;
    }

    @Entity
    @Immutable
    @Table(name = "crypto_state")
    public static class EstadoCifra {
        @Id
        private Integer version;
    }
}
