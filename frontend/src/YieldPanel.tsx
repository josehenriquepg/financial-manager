import { FormEvent, useState } from 'react';
import { api } from './ledger';

type Position = {
  aporte: { id: number; valorAplicado: number; dataAplicacao: string; percentualCdi: number };
  diasUteis: number;
  diasCorridos: number;
  saldoLiquido: number;
  iof: number;
  ir: number;
};

type Projection = {
  saldoBruto: number;
  saldoLiquido: number;
  rendimentoBrutoMes: number;
  rendimentoLiquidoMes: number;
  iof: number;
  ir: number;
  lotes: Position[];
};

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export default function YieldPanel({ month }: { month: string }) {
  const [result, setResult] = useState<Projection>();
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function calculate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const rate = String(new FormData(event.currentTarget).get('rate')).replace(',', '.');
    const params = new URLSearchParams({ month, cdiAnual: rate + 'e-2' });
    setBusy(true);
    setError('');
    try {
      setResult(await api<Projection>('/savings/yield?' + params, {}));
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível simular o rendimento.');
    } finally {
      setBusy(false);
    }
  }

  return <details open className="projection">
    <summary>Simular rendimento pelo CDI</summary>
    <small>Estimativa até o último dia do mês com CDI constante. Não altera o dinheiro disponível.</small>
    <form onSubmit={calculate}>
      <label>CDI anual (%)<input name="rate" required inputMode="decimal" placeholder="Ex. 11,15"
        disabled={busy} pattern="[0-9]{1,4}([.,][0-9]{1,6})?" onChange={() => setResult(undefined)} /></label>
      <button disabled={busy} className="primary">{busy ? 'Calculando…' : 'Calcular'}</button>
    </form>
    {error && <p role="alert">{error}</p>}
    {result && <>
      <dl>
        <div><dt>Saldo bruto</dt><dd>{reais.format(result.saldoBruto)}</dd></div>
        <div><dt>Saldo líquido</dt><dd>{reais.format(result.saldoLiquido)}</dd></div>
        <div><dt>Rendimento bruto no mês</dt><dd>{reais.format(result.rendimentoBrutoMes)}</dd></div>
        <div><dt>Rendimento líquido no mês</dt><dd>{reais.format(result.rendimentoLiquidoMes)}</dd></div>
        <div><dt>IOF provisionado</dt><dd>{reais.format(result.iof)}</dd></div>
        <div><dt>IR provisionado</dt><dd>{reais.format(result.ir)}</dd></div>
      </dl>
      <h3>Aportes em aberto ({result.lotes.length})</h3>
      {result.lotes.map(p => <div className="row" key={p.aporte.id}>
        <div><strong>{reais.format(p.aporte.valorAplicado)} · {p.aporte.percentualCdi.toLocaleString('pt-BR')}% do CDI</strong>
          <small>{p.aporte.dataAplicacao.split('-').reverse().join('/')} · {p.diasCorridos} dias corridos · {p.diasUteis} dias úteis</small>
          <small>IOF {reais.format(p.iof)} · IR {reais.format(p.ir)}</small>
        </div>
        <strong>{reais.format(p.saldoLiquido)} líquidos</strong>
      </div>)}
    </>}
  </details>;
}
