import { classes, Ativo, Classe, Metas, Registro, Painel } from './finance';
import type { Entry, Movement } from './ledger';
import { demoKey } from './demoMode';

const categories: Record<string, string> = {};
for (const name of ['Salário', '13º salário', 'Freelance', 'Rendimentos', 'Outras receitas'])
  categories[name] = 'Receita';
for (const name of [
  'Alimentação',
  'Supermercado',
  'Moradia',
  'Saúde',
  'Transporte',
  'Lazer',
  'Assinaturas',
  'Educação',
  'Delivery',
  'Tarifas bancárias',
  'Vestuário',
  'Outras despesas',
])
  categories[name] = 'Despesa';

const sum = <T>(list: T[], value: (row: T) => number) => list.reduce((s, row) => s + value(row), 0);
const monthOf = (date: string) => date.slice(0, 7);
const iso = (date: Date) => date.toISOString().slice(0, 10);
const shift = (m: string, n: number, day = 1) => {
  const d = new Date(m + '-01T00:00Z');
  d.setUTCMonth(d.getUTCMonth() + n + 1, 0);
  d.setUTCDate(Math.min(day, d.getUTCDate()));
  return iso(d);
};
const offset = (m: string, n: number) => monthOf(shift(m, n));
const fail = (message: string): never => {
  throw new Error(message);
};
function cents(raw: string, positive = true) {
  const value = String(raw)
    .trim()
    .replace(/\.(?=\d{3}(?:\.|,|$))/g, '')
    .replace(',', '.');
  const amount = Math.round(Number(value) * 100);
  if (!/^-?\d+(\.\d{1,2})?$/.test(value) || !Number.isSafeInteger(amount) || (positive && amount <= 0))
    fail('Confira o valor informado.');
  return amount;
}
type Change = { accountId: number; date: string; description: string; cents: number };
type Deposit = Movement & { percent: number };
type Plan = {
  id: string;
  kind: string;
  label: string;
  period: string;
  target: number;
  saved: number;
  version: number;
};
type Item = {
  id: number;
  chargeId: number;
  description: string;
  category: string;
  date: string;
  due: string;
  number: number;
  parts: number;
  cents: number;
  paid: number;
  refunded: boolean;
  recurring: boolean;
  active: boolean;
};
type Card = {
  id: number;
  name: string;
  limit: number;
  closing: number;
  due: number;
  color: string;
  items: Item[];
};
type Rule = {
  id: string;
  start: string;
  end: string;
  next: string | null;
  frequency: string;
  description: string;
  category: string;
  accountId: number;
  cents: number;
};
type State = {
  seq: number;
  rows: Entry[];
  changes: Change[];
  moves: Deposit[];
  goal: number;
  plans: Plan[];
  accounts: { id: number; name: string; bank: string; color: string; kind: string }[];
  assets: Ativo[];
  targets: Metas;
  cards: Card[];
  rules: Rule[];
  reports: (Registro & { annual: boolean })[];
};
function seed(today: string): State {
  const month = monthOf(today);
  const state: State = {
    seq: 100,
    rows: [],
    changes: [],
    moves: [],
    goal: 3000000,
    plans: [],
    reports: [],
    accounts: [
      { id: 0, name: 'Conta principal', bank: 'Banco Horizonte', color: '#146954', kind: 'Corrente' },
      { id: 1, name: 'Conta digital', bank: 'Banco Aurora', color: '#365da5', kind: 'Digital' },
    ],
    assets: [
      {
        id: '1',
        versao: 0,
        valorInvestido: 12000,
        dados: {
          nome: 'CDB pós-fixado',
          ticker: null,
          classe: 'RENDA_FIXA',
          instituicao: 'Banco Horizonte',
          quantidade: 12,
          precoMedio: 1000,
          valorAtual: 13000,
          liquidez: 'DIARIA',
          rentabilidadeEsperada: 11,
        },
      },
      {
        id: '2',
        versao: 0,
        valorInvestido: 10500,
        dados: {
          nome: 'ETF Brasil',
          ticker: 'BOVA11',
          classe: 'RENDA_VARIÁVEL',
          instituicao: 'Atlas',
          quantidade: 100,
          precoMedio: 105,
          valorAtual: 12000,
          liquidez: 'D+2',
          rentabilidadeEsperada: 12,
        },
      },
      {
        id: '3',
        versao: 0,
        valorInvestido: 3500,
        dados: {
          nome: 'Bitcoin',
          ticker: 'BTC',
          classe: 'CRIPTO',
          instituicao: 'Atlas',
          quantidade: 0.01,
          precoMedio: 350000,
          valorAtual: 4000,
          liquidez: 'D+1',
          rentabilidadeEsperada: null,
        },
      },
    ],
    targets: { RENDA_FIXA: 60, RENDA_VARIÁVEL: 25, CRIPTO: 10, OUTROS: 5 },
    cards: [
      { id: 1, name: 'Horizonte Platinum', color: '#146954', limit: 800000, closing: 22, due: 29, items: [] },
    ],
    rules: [
      {
        id: '1',
        start: shift(month, 1, 5),
        next: shift(month, 1, 5),
        end: '',
        description: 'Aluguel',
        category: 'Moradia',
        frequency: 'MONTHLY',
        accountId: 0,
        cents: 195000,
      },
    ],
  };
  const date = shift(month, -12);
  state.changes.push(
    { date, accountId: 0, description: 'Saldo inicial', cents: 320000 },
    { date, accountId: 1, description: 'Saldo inicial', cents: 125000 },
  );
  for (let i = 12; i >= 0; i--) {
    const day = (n: number) => shift(month, -i, i ? n : Math.min(n, +today.slice(-2)));
    const add = (category: string, description: string, cents: number, n: number) =>
      state.rows.push({
        category,
        description,
        cents,
        date: day(n),
        id: String(++state.seq),
        accountId: 0,
        managed: false,
        version: 0,
      });
    add('Salário', 'Salário mensal', i ? 620000 : 725000, 1);
    if (i % 3 === 0) add('Freelance', 'Projeto de design', 120000, 3);
    add('Moradia', 'Aluguel', 195000, 5);
    add('Alimentação', 'Mercado Central', i ? 81200 + (i % 4) * 4200 : 102750, 7);
    add('Transporte', 'Combustível', 50000 + (i % 3) * 7200, 9);
    add('Saúde', 'Plano de saúde', 46000, 11);
    add('Lazer', 'Passeio de fim de semana', 37000 + (i % 4) * 13200, 13);
    add('Assinaturas', 'Streaming', 3990, 15);
    const amount = i ? 140000 : 180000;
    state.moves.push({
      date: day(16),
      id: ++state.seq,
      cents: amount,
      percent: 100,
      grossCents: 0,
      iofCents: 0,
      irCents: 0,
    });
    state.changes.push({ date: day(16), accountId: 0, description: 'Cofrinho', cents: -amount });
  }
  state.plans.push(
    { id: '1', kind: 'budget', label: 'Alimentação', target: 120000, saved: 0, period: month, version: 0 },
    {
      id: '2',
      kind: 'goal',
      label: 'Viagem de férias',
      target: 800000,
      saved: 320000,
      period: offset(month, 8),
      version: 0,
    },
  );
  charge(state, state.cards[0], shift(month, -1, 10), 'Notebook', 'Educação', 360000, 10, false);
  state.cards[0].items[0].paid = 36000;
  state.rows.push({
    id: String(++state.seq),
    date: shift(month, -1, 28),
    description: 'Fatura Horizonte',
    category: 'Educação',
    cents: 36000,
    accountId: 0,
    version: 0,
    managed: true,
  });
  for (const annual of [false, true])
    for (const n of [0, -1, -2]) state.reports.push(report(state, offset(month, n), annual, 'IA', today));
  return state;
}
const signed = (r: Entry) => (categories[r.category] === 'Receita' ? r.cents : -r.cents);
function balance(s: State, date: string, id?: number) {
  const include = (r: Change) => r.date <= date && (id === undefined || r.accountId === id);
  return sum(s.rows.filter(include), signed) + sum(s.changes.filter(include), (r) => r.cents);
}
function flow(s: State, m: string, annual = false) {
  const start = offset(m, annual ? -11 : 0);
  const rows = s.rows
    .filter((r) => monthOf(r.date) >= start && monthOf(r.date) <= m)
    .sort((a, b) => b.date.localeCompare(a.date) || +b.id - +a.id);
  const income = sum(rows, (r) => Math.max(0, signed(r))),
    expense = sum(rows, (r) => Math.max(0, -signed(r)));
  const result = income - expense;
  return { month: m, rows, income, expense, result, rate: income ? (100 * result) / income : null, start };
}
function yields(s: State, end: string, rate = 0.1115) {
  const lots: { id: number; date: string; amount: number; percent: number }[] = [];
  for (const move of s.moves.filter((x) => x.date <= end)) {
    if (move.cents > 0) lots.push({ ...move, amount: move.cents });
    else {
      let left = -move.cents;
      for (const l of lots) {
        const used = Math.min(left, l.amount);
        left -= used;
        l.amount -= used;
      }
    }
  }
  const lotes = lots
    .filter((l) => l.amount)
    .map((l) => {
      const days = (Date.parse(end) - Date.parse(l.date)) / 86400000;
      const work =
        Math.floor(days / 7) * 5 +
        Array.from({ length: days % 7 }, (_, i) => (new Date(l.date).getUTCDay() + i + 1) % 7).filter(
          (n) => n > 0 && n < 6,
        ).length;
      const gain = Math.round(l.amount * ((1 + (((1 + rate) ** (1 / 252) - 1) * l.percent) / 100) ** work - 1));
      const iof = Math.round((gain * Math.max(0, 30 - days)) / 30) / 100;
      const ir =
        Math.round((gain - iof * 100) * (days <= 180 ? 0.225 : days <= 360 ? 0.2 : days <= 720 ? 0.175 : 0.15)) /
        100;
      return {
        aporte: { id: l.id, valorAplicado: l.amount / 100, dataAplicacao: l.date, percentualCdi: l.percent },
        diasUteis: work,
        diasCorridos: days,
        iof,
        ir,
        saldoLiquido: (l.amount + gain) / 100 - iof - ir,
        gain,
      };
    });
  const principal = sum(lotes, (l) => l.aporte.valorAplicado),
    iof = sum(lotes, (l) => l.iof),
    ir = sum(lotes, (l) => l.ir);
  const bruto = principal + sum(lotes, (l) => l.gain) / 100;
  return { principal, bruto, liquido: bruto - iof - ir, iof, ir, lotes, referencia: end, pendente: null };
}
function portfolio(s: State, m: string, today: string, annual = false): Painel {
  const savings = yields(s, today),
    cofrinho = savings.bruto;
  const patrimonioTotal = cofrinho + sum(s.assets, (a) => a.dados.valorAtual);
  const totalAportado = savings.principal + sum(s.assets, (a) => a.valorInvestido);
  const lucroBruto = patrimonioTotal - totalAportado;
  const reservaDiaria =
    savings.liquido + sum(s.assets, (a) => (a.dados.liquidez === 'DIARIA' ? a.dados.valorAtual : 0));
  const mediaGastos = sum([1, 2, 3], (i) => flow(s, offset(m, -i)).expense) / 300;
  const f = flow(s, m, annual);
  const orcamento =
    Math.max(
      0,
      Math.min(
        balance(s, today),
        f.result -
          sum(
            s.moves.filter((x) => monthOf(x.date) >= f.start && monthOf(x.date) <= m),
            (x) => x.cents,
          ),
      ),
    ) / 100;
  const values = (Object.keys(classes) as Classe[]).map((classe) => {
    const valor =
      (classe === 'RENDA_FIXA' ? cofrinho : 0) +
      sum(s.assets, (a) => (a.dados.classe === classe ? a.dados.valorAtual : 0));
    return {
      classe,
      valor,
      meta: s.targets[classe],
      atual: patrimonioTotal ? (100 * valor) / patrimonioTotal : 0,
    };
  });
  const total = Math.max(patrimonioTotal, ...values.map((v) => (v.meta ? (v.valor * 100) / v.meta : 0)));
  const aporteIdeal = values.some((v) => !v.meta && v.valor) ? null : total - patrimonioTotal;
  const alocacao = values.map((v) => {
    const gap = Math.max(0, (total * v.meta) / 100 - v.valor);
    return {
      ...v,
      desvio: v.atual - v.meta,
      paraEquilibrar: aporteIdeal === null ? null : gap,
      aporteSugerido: aporteIdeal ? gap * Math.min(1, orcamento / aporteIdeal) : 0,
    };
  });
  return {
    ativos: s.assets,
    cofrinho,
    indicadores: {
      patrimonioTotal,
      totalAportado,
      lucroBruto,
      retornoPercentual: totalAportado ? (100 * lucroBruto) / totalAportado : null,
      reservaDiaria,
      mediaGastos,
      mesesCobertos: mediaGastos ? reservaDiaria / mediaGastos : null,
      orcamento,
      cdiPendente: false,
      aporteIdeal,
      alocacao,
    },
  };
}
function report(
  s: State,
  periodo: string,
  annual: boolean,
  origem: Registro['origem'],
  today: string,
): Registro & { annual: boolean } {
  const f = flow(s, periodo, annual),
    carteira = portfolio(s, periodo, today, annual).indicadores;
  const previous = annual
    ? flow(s, offset(periodo, -12), true).rows
    : [1, 2, 3].flatMap((i) => flow(s, offset(periodo, -i)).rows);
  const top5 = Object.keys(categories)
    .filter((c) => categories[c] === 'Despesa')
    .map((categoria) => {
      const total = (rows: Entry[]) => sum(rows, (r) => (r.category === categoria ? r.cents : 0)) / 100;
      const valorAtual = total(f.rows),
        mediaAnterior = total(previous) / (annual ? 1 : 3);
      return {
        categoria,
        valorAtual,
        mediaAnterior,
        variacaoPercentual: mediaAnterior ? 100 * (valorAtual / mediaAnterior - 1) : null,
        excesso: mediaAnterior ? Math.max(0, valorAtual - mediaAnterior) : 0,
      };
    })
    .filter((x) => x.valorAtual)
    .sort((a, b) => b.valorAtual - a.valorAtual)
    .slice(0, 5);
  const recorrentes = top5
    .filter((x) =>
      previous.some(
        (r) =>
          r.category === x.categoria && f.rows.some((a) => a.description === r.description && a.cents === r.cents),
      ),
    )
    .map((x) => ({
      categoria: x.categoria,
      total: x.valorAtual,
      quantidade: f.rows.filter((r) => r.category === x.categoria).length,
    }));
  const pontos = f.result < 0 ? 25 : !f.income ? 0 : (f.rate || 0) > 30 ? 92 : (f.rate || 0) > 10 ? 75 : 48;
  return {
    annual,
    periodo,
    origem,
    criado: new Date().toISOString(),
    metricas: {
      carteira,
      fluxo: {
        receita: f.income / 100,
        despesa: f.expense / 100,
        saldoMes: f.result / 100,
        taxaPoupanca: f.rate === null ? null : f.rate / 100,
        mediaGastos: carteira.mediaGastos,
        disponivel: carteira.orcamento,
        top5,
        recorrentes,
      },
    },
    relatorio: {
      scoreSaudeFinanceira: {
        pontos,
        classificacao: pontos < 30 ? 'Crítico' : pontos < 60 ? 'Atenção' : pontos < 85 ? 'Saudável' : 'Excelente',
      },
      diagnosticoGeral:
        f.result > 0
          ? 'A receita cobriu as despesas. Compare os gastos recorrentes com o orçamento antes de decidir o próximo aporte.'
          : 'Revise os compromissos fixos e priorize o equilíbrio do orçamento.',
      alertasGastos: top5
        .filter((x) => x.excesso)
        .map((x) => ({
          categoria: x.categoria,
          motivo: 'Acima da referência anterior.',
          economiaPotencialMensal: x.excesso / (annual ? 12 : 1),
        })),
      planoAcaoInvestimentos: carteira.alocacao
        .filter((x) => x.aporteSugerido > 0)
        .map((x) => ({
          classeAtivo: x.classe,
          valorSugerido: x.aporteSugerido,
          justificativa: 'Aproximar a carteira da meta de alocação.',
        })),
      metasProximoMes: [
        'Conferir a fatura toda semana',
        'Revisar duas assinaturas',
        'Comparar três categorias com os limites definidos',
      ],
      ideiasInvestimento: [
        {
          alternativa: 'Reserva de emergência',
          justificativa: 'Simule o prazo de cobertura dos gastos essenciais.',
          risco: 'Restrições de resgate.',
          proximoPasso: 'Compare os prazos de liquidez.',
        },
      ],
      avisoLegal: 'Exemplo fictício para demonstração. Não constitui recomendação de investimento.',
    },
  };
}
const dueDate = (card: Card, m: string) => shift(m, 0, card.due);
const closing = (card: Card, m: string) => shift(m, card.closing >= card.due ? -1 : 0, card.closing);
function charge(
  s: State,
  card: Card,
  date: string,
  description: string,
  category: string,
  value: number,
  parts: number,
  recurring: boolean,
) {
  const chargeId = ++s.seq;
  let m = monthOf(date);
  while (closing(card, m) <= date) m = offset(m, 1);
  for (let i = 0; i < parts; i++)
    card.items.push({
      id: ++s.seq,
      chargeId,
      description,
      category,
      date: recurring ? shift(monthOf(date), i, +date.slice(-2)) : date,
      due: dueDate(card, offset(m, i)),
      number: i + 1,
      parts,
      cents: recurring ? value : Math.floor(value / parts) + (i < value % parts ? 1 : 0),
      paid: 0,
      refunded: false,
      recurring,
      active: recurring,
    });
}
function panel(card: Card, m: string, today: string) {
  function bill(due: string) {
    const items = card.items.filter((x) => x.due === due);
    const total = sum(items, (x) => (x.refunded ? 0 : x.cents)),
      paid = sum(items, (x) => (x.refunded ? 0 : x.paid)),
      open = total - paid;
    return {
      due,
      closing: closing(card, monthOf(due)),
      items,
      total,
      paid,
      open,
      status: open ? (due < today ? 'Vencida' : 'Em aberto') : total ? 'Paga' : 'Sem compras',
    };
  }
  const used = sum(card.items, (x) => (x.refunded || x.date > today ? 0 : x.cents - x.paid));
  const invoices = Array.from({ length: 12 }, (_, n) => bill(dueDate(card, offset(m, n))));
  const overdue = Array.from(new Set(card.items.map((x) => x.due)))
    .sort()
    .filter((d) => monthOf(d) < m)
    .map(bill)
    .filter((b) => b.open);
  return { card, used, available: card.limit - used, invoices, overdue };
}
function route(s: State, today: string, path: string, options: RequestInit) {
  const url = new URL(path, 'https://demo.invalid');
  const [, resource, id, action, itemId, operation] = url.pathname.split('/');
  const method = options.method || 'GET',
    read = method === 'GET';
  const b = typeof options.body === 'string' ? JSON.parse(options.body) : {};
  const m = url.searchParams.get('month') || monthOf(today),
    annual = url.searchParams.get('annual') === 'true';
  const end = shift(m, 0, 31),
    until = end < today ? end : today;
  const accountId = Number(b.accountId || 0);
  const change = (accountId: number, cents: number, description: string, date = today) =>
    s.changes.push({ accountId, cents, description, date });
  const available = (a: number) => balance(s, today, a);
  const requireFunds = (a: number, v: number) => {
    if (available(a) < v) fail('Saldo insuficiente.');
  };
  switch (resource) {
    case 'auth':
      return { usuario: { id: 2, nome: 'Marina Costa', email: 'demo@example.invalid' }, primeiro: false };
    case 'categories':
      return categories;
    case 'entries': {
      if (read) {
        const f = flow(s, m, annual),
          start = f.start;
        const movements = s.moves.filter((x) => monthOf(x.date) >= start && x.date <= end);
        const net = sum(movements, (x) => x.cents);
        const opening = balance(s, shift(start, -1, 31)),
          closingBalance = balance(s, end);
        return {
          ...f,
          opening,
          balance: closingBalance,
          adjustments: closingBalance - opening - f.result + net,
          previousMonth: offset(m, -1),
          nextMonth: offset(m, 1),
          savings: {
            saved: sum(
              s.moves.filter((x) => x.date <= end),
              (x) => x.cents,
            ),
            net,
            today,
            goal: s.goal,
            availableToday: balance(s, today),
            movements,
          },
        };
      }
      const old = s.rows.find((x) => x.id === id);
      if (id && (!old || old.managed || old.version !== Number(url.searchParams.get('version'))))
        fail('Atualize a lista antes de editar.');
      s.rows = s.rows.filter((x) => x.id !== id);
      if (method === 'DELETE') return;
      const row = {
        id: id || String(++s.seq),
        version: old ? old.version + 1 : 0,
        managed: false,
        date: b.date,
        category: b.category,
        description: b.description,
        accountId,
        cents: cents(b.value),
      };
      s.rows.push(row);
      return row;
    }
    case 'planning': {
      if (read) {
        const f = flow(s, m, annual),
          prev = flow(s, offset(m, annual ? -12 : -1), annual);
        const history = Array.from({ length: annual ? 12 : 6 }, (_, i) =>
          flow(s, offset(m, i - (annual ? 11 : 5))),
        );
        const plans = s.plans
          .filter((p) => p.kind === 'goal' || p.period === m)
          .map((p) => {
            const saved = p.kind === 'goal' ? p.saved : sum(f.rows, (r) => (r.category === p.label ? r.cents : 0));
            const remaining = p.target - saved;
            const months =
              (+p.period.slice(0, 4) - +today.slice(0, 4)) * 12 + +p.period.slice(-2) - +today.slice(5, 7) + 1;
            return {
              ...p,
              saved,
              remaining,
              percent: (100 * saved) / p.target,
              monthly: months > 0 ? Math.ceil(remaining / months) : null,
            };
          });
        return {
          plans,
          history,
          rate: f.rate,
          expenseChange: f.expense - prev.expense,
          incomeChange: f.income - prev.income,
        };
      }
      s.plans = s.plans.filter((p) => p.id !== id);
      if (method !== 'DELETE') {
        if (
          b.kind === 'budget' &&
          s.plans.some((p) => p.kind === b.kind && p.period === b.period && p.label === b.label)
        )
          fail('Já existe um limite para esta categoria.');
        s.plans.push({
          ...b,
          id: id || String(++s.seq),
          target: cents(b.target),
          saved: cents(b.saved || '0', false),
          version: (b.version ?? -1) + 1,
        });
      }
      return;
    }
    case 'accounts': {
      if (read)
        return {
          total: balance(s, end),
          accounts: s.accounts.map((a) => ({ ...a, balance: balance(s, end, a.id), available: available(a.id) })),
          changes: s.changes.filter((x) => monthOf(x.date) === m).reverse(),
        };
      if (id === 'transfer') {
        const v = cents(b.value);
        if (b.from === b.to) fail('Selecione contas diferentes.');
        requireFunds(+b.from, v);
        change(+b.from, -v, 'Transferência enviada');
        change(+b.to, v, 'Transferência recebida');
      } else if (action === 'reconcile') change(+id, cents(b.value, false) - available(+id), 'Conciliação');
      else if (id) Object.assign(s.accounts.find((a) => a.id === +id)!, b);
      else {
        const key = ++s.seq;
        s.accounts.push({ ...b, id: key });
        change(key, cents(b.initial, false), 'Saldo inicial', b.date);
      }
      return;
    }
    case 'investments': {
      if (id === 'quotes' && !read) {
        let atualizados = 0;
        for (const ativo of s.assets) {
          const a = ativo.dados;
          if (!a.ticker?.trim() || !['RENDA_VARIÁVEL','CRIPTO'].includes(a.classe) || !a.valorAtual) continue;
          const amplitude = a.classe === 'CRIPTO' ? 0.025 : 0.009;
          a.valorAtual = Math.max(0.01,Math.round(a.valorAtual * (1 + (Math.random()*2-1)*amplitude)*100)/100);
          ativo.versao++;
          atualizados++;
        }
        return {atualizados, falhas:[], atualizadoEm:atualizados?new Date().toISOString():null};
      }
      if (read) return portfolio(s, m, today);
      if (id === 'targets') {
        const targets = { ...s.targets };
        for (const k of Object.keys(classes) as Classe[]) targets[k] = Number(b[k]);
        if (Math.abs(sum(Object.values(targets), (n) => n) - 100) > 0.00001) fail('As metas devem somar 100%.');
        s.targets = targets;
        return;
      }
      s.assets = s.assets.filter((a) => a.id !== id);
      if (method !== 'DELETE')
        s.assets.push({
          id: id || String(++s.seq),
          versao: id ? Number(url.searchParams.get('version')) + 1 : 0,
          dados: {
            ...b,
            valorAtual: +b.valorAtual,
            quantidade: +b.quantidade,
            precoMedio: +b.precoMedio,
            rentabilidadeEsperada: b.rentabilidadeEsperada ? +b.rentabilidadeEsperada : null,
          },
          valorInvestido: Math.round(b.quantidade * b.precoMedio * 100) / 100,
        });
      return;
    }
    case 'reports': {
      if (read) return { iaDisponivel: true, registros: s.reports.filter((r) => r.annual === annual) };
      const r = report(s, b.periodo, annual, b.origem, today);
      s.reports = [
        r,
        ...s.reports.filter((x) => x.annual !== annual || x.periodo !== r.periodo || x.origem !== r.origem),
      ];
      return r;
    }
    case 'savings': {
      if (read) {
        const rate = Number(url.searchParams.get('cdiAnual') || 0.1115);
        const now = yields(s, id === 'yield' ? end : until, rate),
          prev = yields(s, shift(m, -1, 31), rate);
        const redeemed = s.moves.filter((x) => monthOf(x.date) === m && x.cents < 0);
        const gross =
          now.bruto - now.principal - prev.bruto + prev.principal + sum(redeemed, (x) => x.grossCents) / 100;
        const net =
          now.liquido -
          now.principal -
          prev.liquido +
          prev.principal +
          sum(redeemed, (x) => x.grossCents - x.iofCents - x.irCents) / 100;
        return {
          ...now,
          ganhoBrutoMes: gross,
          ganhoLiquidoMes: net,
          saldoBruto: now.bruto,
          saldoLiquido: now.liquido,
          rendimentoBrutoMes: gross,
          rendimentoLiquidoMes: net,
        };
      }
      if (id === 'goal') {
        s.goal = b.value ? cents(b.value) : 0;
        return;
      }
      const value = cents(b.value),
        deposit = b.type === 'DEPOSIT';
      const receipt = {
        id: ++s.seq,
        date: today,
        cents: deposit ? value : -value,
        percent: Number(b.percentualCdi || 100),
        grossCents: 0,
        iofCents: 0,
        irCents: 0,
      };
      if (deposit) requireFunds(accountId, value);
      else {
        let left = value;
        for (const lot of yields(s, today).lotes) {
          const amount = Math.round(lot.aporte.valorAplicado * 100),
            used = Math.min(amount, left);
          receipt.grossCents += Math.round((lot.gain * used) / amount);
          receipt.iofCents += Math.round((lot.iof * 100 * used) / amount);
          receipt.irCents += Math.round((lot.ir * 100 * used) / amount);
          left -= used;
        }
        if (left) fail('Valor superior ao principal guardado.');
      }
      s.moves.push(receipt);
      change(accountId, -receipt.cents + receipt.grossCents - receipt.iofCents - receipt.irCents, 'Cofrinho');
      return receipt;
    }
    case 'schedules': {
      if (read) return s.rules;
      if (method === 'DELETE') {
        s.rules = s.rules.filter((r) => r.id !== id);
        return;
      }
      if (!id) s.rules.push({ ...b, accountId, cents: cents(b.value), next: b.start, id: String(++s.seq) });
      for (const r of s.rules)
        while (r.next && r.next <= today) {
          const date: string = r.next;
          s.rows.push({
            id: String(++s.seq),
            version: 0,
            managed: false,
            date,
            accountId: r.accountId,
            category: r.category,
            description: r.description,
            cents: r.cents,
          });
          r.next =
            r.frequency === 'ONCE'
              ? null
              : r.frequency === 'WEEKLY'
                ? iso(new Date(Date.parse(date) + 604800000))
                : shift(monthOf(date), r.frequency === 'YEARLY' ? 12 : 1, +r.start.slice(-2));
          if (r.next && r.end && r.next > r.end) r.next = null;
        }
      return;
    }
    case 'cards': {
      if (read) return s.cards.map((c) => panel(c, m, today));
      if (!id) {
        s.cards.push({ ...b, id: ++s.seq, closing: +b.closing, due: +b.due, limit: cents(b.limit), items: [] });
        return;
      }
      const card = s.cards.find((c) => c.id === +id) || fail('Cartão inexistente.');
      if (operation === 'stop') {
        card.items = card.items.filter((i) => i.chargeId !== +itemId || i.date <= today || i.paid);
        card.items.forEach((i) => {
          if (i.chargeId === +itemId) i.active = false;
        });
        return;
      }
      if (action === 'charges') {
        const value = cents(b.value);
        if (value > panel(card, m, today).available) fail('Limite insuficiente.');
        charge(s, card, b.date, b.description, b.category, value, +b.parts, b.recurring);
      } else if (action === 'payments') {
        const items = card.items.filter((i) => !i.refunded && monthOf(i.due) === b.month);
        let left = cents(b.value);
        requireFunds(accountId, left);
        for (const i of items) {
          const amount = Math.min(i.cents - i.paid, left);
          if (amount)
            s.rows.push({
              id: String(++s.seq),
              date: today,
              category: i.category,
              accountId,
              cents: amount,
              description: card.name + ' · ' + i.description,
              version: 0,
              managed: true,
            });
          i.paid += amount;
          left -= amount;
        }
        if (left) fail('Pagamento maior que a fatura.');
      } else {
        const item = card.items.find((i) => i.id === +itemId) || fail('Parcela inexistente.');
        if (operation === 'refund') {
          item.refunded = true;
          if (item.paid) change(accountId, item.paid, 'Estorno · ' + item.description);
        } else if (operation === 'advance') {
          let next = monthOf(today);
          while (closing(card, next) <= today) next = offset(next, 1);
          item.due = dueDate(card, next);
        }
      }
      return;
    }
    default:
      return fail('Recurso disponível apenas na versão local.');
  }
}

export function demoRequest<T>(path: string, options: RequestInit): T {
  const today = new Date().toLocaleDateString('sv-SE');
  const raw = localStorage.getItem(demoKey);
  const state: State = raw ? JSON.parse(raw) : seed(today);
  const result = route(state, today, path, options);
  if (!raw || (options.method && options.method !== 'GET')) localStorage.setItem(demoKey, JSON.stringify(state));
  return result as T;
}
