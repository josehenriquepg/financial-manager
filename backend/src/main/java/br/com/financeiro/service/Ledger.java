package br.com.financeiro.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 *
 * @author josé henrique
 */
public final class Ledger {
    private Ledger() {}

    /** Mantém os nomes antigos para que os lançamentos existentes preservem sua classificação. */
    static final Map<String,String> CATEGORIES = Map.ofEntries(
        Map.entry("Salário", "Receita"),
        Map.entry("13º salário", "Receita"),
        Map.entry("Adiantamento salarial", "Receita"),
        Map.entry("Férias", "Receita"),
        Map.entry("Horas extras", "Receita"),
        Map.entry("Bônus e comissões", "Receita"),
        Map.entry("Participação nos lucros", "Receita"),
        Map.entry("Freelance", "Receita"),
        Map.entry("Pró-labore", "Receita"),
        Map.entry("Vendas", "Receita"),
        Map.entry("Aluguéis recebidos", "Receita"),
        Map.entry("Rendimentos", "Receita"),
        Map.entry("Dividendos", "Receita"),
        Map.entry("Aposentadoria e pensão", "Receita"),
        Map.entry("Benefícios", "Receita"),
        Map.entry("Bolsas de estudo", "Receita"),
        Map.entry("Reembolsos", "Receita"),
        Map.entry("Cashback", "Receita"),
        Map.entry("Presentes recebidos", "Receita"),
        Map.entry("Outras receitas", "Receita"),
        Map.entry("Alimentação", "Despesa"),
        Map.entry("Supermercado", "Despesa"),
        Map.entry("Restaurantes", "Despesa"),
        Map.entry("Delivery", "Despesa"),
        Map.entry("Moradia", "Despesa"),
        Map.entry("Aluguel", "Despesa"),
        Map.entry("Condomínio", "Despesa"),
        Map.entry("Água", "Despesa"),
        Map.entry("Energia elétrica", "Despesa"),
        Map.entry("Gás", "Despesa"),
        Map.entry("Internet", "Despesa"),
        Map.entry("Telefonia", "Despesa"),
        Map.entry("Manutenção da casa", "Despesa"),
        Map.entry("Transporte", "Despesa"),
        Map.entry("Combustível", "Despesa"),
        Map.entry("Estacionamento e pedágio", "Despesa"),
        Map.entry("Manutenção do veículo", "Despesa"),
        Map.entry("Transporte por aplicativo", "Despesa"),
        Map.entry("Saúde", "Despesa"),
        Map.entry("Plano de saúde", "Despesa"),
        Map.entry("Farmácia", "Despesa"),
        Map.entry("Educação", "Despesa"),
        Map.entry("Cursos e livros", "Despesa"),
        Map.entry("Lazer", "Despesa"),
        Map.entry("Viagens", "Despesa"),
        Map.entry("Assinaturas", "Despesa"),
        Map.entry("Academia", "Despesa"),
        Map.entry("Vestuário", "Despesa"),
        Map.entry("Cuidados pessoais", "Despesa"),
        Map.entry("Pets", "Despesa"),
        Map.entry("Filhos", "Despesa"),
        Map.entry("Seguros", "Despesa"),
        Map.entry("Impostos", "Despesa"),
        Map.entry("Tarifas bancárias", "Despesa"),
        Map.entry("Juros e multas", "Despesa"),
        Map.entry("Empréstimos e financiamentos", "Despesa"),
        Map.entry("Presentes e doações", "Despesa"),
        Map.entry("Outras despesas", "Despesa"));

    static final long MAX_CENTS = 9_007_199_254_740_991L;
    private static final Pattern AMOUNT = Pattern.compile(
        "(?:[0-9]+(?:[.,][0-9]{1,2})?|[0-9]{1,3}(?:[.][0-9]{3})+(?:,[0-9]{1,2})?)");

    public record Entry(UUID id, LocalDate date, String category, String description, long cents, long version, long accountId, boolean managed) {
        Entry(UUID id, LocalDate date, String category,String description,long cents,long version) {
            this(id,date,category,description,cents,version,0,false);
        }
    }
    public record Input(String date, String category, String description, Long cents, String value, Long accountId) {
        Input(String date,String category,String description,Long cents,String value) {
            this(date,category,description,cents,value,0L);
        }
        /** Valida os campos recebidos e monta o lançamento com a versão esperada pelo cliente. */
        Entry validate(UUID id, long version) {
            if (version < 0 || (accountId != null && accountId < 0))
                throw new IllegalArgumentException("Conta ou versão inválida.");
            String text = description == null ? "" : description.strip();
            if (text.isBlank() || text.length() > 120 || text.contains("\0"))
                throw new IllegalArgumentException("Informe uma descrição de 1 a 120 caracteres.");
            if (category == null || !CATEGORIES.containsKey(category))
                throw new IllegalArgumentException("Categoria inválida.");
            if ((cents == null) == (value == null))
                throw new IllegalArgumentException("Informe somente cents ou value.");
            long amount = cents == null ? parseAmount(value) : cents;
            if (amount < 1 || amount > MAX_CENTS)
                throw new IllegalArgumentException("Valor fora do intervalo permitido.");
            try {
                if (date != null && date.matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}"))
                    return new Entry(id, LocalDate.parse(date), category, text, amount, version,accountId==null?0:accountId,false);
            } catch (DateTimeParseException ignored) {
                // Mesmo erro para formato incorreto e data inexistente.
            }
            throw new IllegalArgumentException("Informe uma data válida no formato AAAA-MM-DD.");
        }
    }

    /** Converte reais para centavos exatos. Aceita 1.234,56 ou 1234.56, sem arredondamento. */
    static long parseAmount(String raw) {
        if (raw == null || raw.length() > 128) throw new IllegalArgumentException("Valor inválido.");
        String text = raw.strip();
        if (text.length() > 64 || !AMOUNT.matcher(text).matches())
            throw new IllegalArgumentException("Valor inválido. Exemplo válido em reais: 1.250,90.");
        if (text.contains(",") || text.matches(".*[.][0-9]{3}"))
            text = text.replace(".", "").replace(',', '.');
        try {
            return new BigDecimal(text).movePointRight(2).longValueExact();
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Valor muito alto.");
        }
    }

    /** Aceita apenas períodos de janeiro de 1000 a dezembro de 9999 em AAAA-MM. */
    public static YearMonth month(String input) {
        if (input == null || !input.matches("[1-9][0-9]{3}-(0[1-9]|1[0-2])"))
            throw new IllegalArgumentException("Informe um mês válido no formato AAAA-MM.");
        return YearMonth.parse(input);
    }

    public record Movement(long id, LocalDate date, long cents, long grossCents, long iofCents, long irCents) {}
    public record Savings(BigInteger saved, BigInteger net, BigInteger availableToday,
                   LocalDate today, Long goal, List<Movement> movements) {}

    public record Summary(String month, String previousMonth, String nextMonth, BigInteger income,
                   BigInteger expense, BigInteger opening, BigInteger balance, Savings savings, List<Entry> rows, BigInteger adjustments) {}

    /** Soma o saldo inicial ao resultado do mês e desconta apenas o fluxo líquido para o cofrinho.
     * A pesquisa restringe a lista exibida, preservando todos os totais financeiros. */
    static Summary summarize(YearMonth month, List<Entry> entries, String query,
                             BigInteger opening, Savings savings) {
        return summarize(month,entries,query,opening,savings,BigInteger.ZERO);
    }

    /** Aberturas e conciliações mudam o saldo sem inflar receitas ou despesas. */
    static Summary summarize(YearMonth month,List<Entry> entries,String query,BigInteger opening,
                             Savings savings,BigInteger adjustments) {
        var income = savings.movements().stream()
            .map(m -> BigInteger.valueOf(m.grossCents() - m.iofCents() - m.irCents()))
            .reduce(BigInteger.ZERO, BigInteger::add);
        var expense = BigInteger.ZERO;
        var visible = new ArrayList<Entry>();
        String term = query.strip().toLowerCase(Locale.ROOT);
        for (Entry entry : entries) {
            var amount = BigInteger.valueOf(entry.cents());
            switch (CATEGORIES.get(entry.category())) {
                case "Receita" -> income = income.add(amount);
                case "Despesa" -> expense = expense.add(amount);
                default -> throw new IllegalStateException("Categoria desconhecida.");
            }
            if ((entry.description() + " " + entry.category()).toLowerCase(Locale.ROOT).contains(term))
                visible.add(entry);
        }
        return new Summary(month.toString(),
            month.equals(YearMonth.of(1000, 1)) ? null : month.minusMonths(1).toString(),
            month.equals(YearMonth.of(9999, 12)) ? null : month.plusMonths(1).toString(),
            income, expense, opening, opening.add(income).subtract(expense).subtract(savings.net()).add(adjustments), savings, visible,adjustments);
    }
}
