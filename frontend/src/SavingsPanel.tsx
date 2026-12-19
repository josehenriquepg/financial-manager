import { demoMode } from './demoMode';
import { FormEvent, useState, useEffect } from 'react';
import YieldPanel from './YieldPanel';
import { BsPiggyBank } from 'react-icons/bs';
import { api, money, Savings, Movement, ActualYield } from './ledger';

import { Account, AccountSelect } from './Accounts';

type Props = {
  accounts?: Account[];
  savings: Savings;
  month: string;
  busy: boolean;
  setBusy: (value: boolean) => void;
  onSaved: () => void;
};

const labels = { DEPOSIT: 'Guardar', WITHDRAW: 'Resgatar', GOAL: 'Salvar meta' };

export default function SavingsPanel({ accounts=[], savings, month, busy, setBusy, onSaved }: Props) {
  const [action, setAction] = useState<keyof typeof labels>();
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const { saved, net, availableToday, today, goal, movements } = savings;
  const current = today.startsWith(month);

  const [actual, setActual] = useState<ActualYield>();
  const [failed, setFailed] = useState(false);
  const [attempt, retry] = useState(0);
  const latest = movements[0]?.id;
  const future = month > today.slice(0,7);
  const eligible = !future && (saved > 0 || movements.length > 0);

  useEffect(() => {
    const controller = new AbortController();
    setActual(undefined);
    setFailed(false);
    if (!eligible) return;
    api<ActualYield>('/savings/history?month=' + month, { signal: controller.signal })
      .then(data => { if (!controller.signal.aborted) setActual(data); })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    const timer = window.setInterval(() => retry(n => n+1), 30 * 60 * 1000);
    return () => { controller.abort(); window.clearInterval(timer); };
  }, [month, latest, saved, attempt, eligible]);

  const calculated = actual && actual.liquido != null;
  const ready = calculated && !actual.pendente;
  const brl = (n: number) => n.toLocaleString('pt-BR', {style:'currency', currency:'BRL'});
  const netGain = (m: Movement) => (m.grossCents || 0) - (m.iofCents || 0) - (m.irCents || 0);
  const goalBalance = calculated ? Math.round(actual.liquido * 100) : saved;

  function choose(next?: keyof typeof labels) {
    setAction(next);
    setError('');
    setNotice('');
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!action || busy) return;
    const form = new FormData(event.currentTarget);
    const value = form.get('amount');
    const percentualCdi = action === 'DEPOSIT' ? String(form.get('percent')).replace(',', '.') : undefined;
    const settingGoal = action === 'GOAL';
    setBusy(true);
    setError('');
    try {
      const receipt = await api<Movement>(settingGoal ? '/savings/goal' : '/savings', {
        method: settingGoal ? 'PUT' : 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(settingGoal ? { value } : { type: action, value, percentualCdi, accountId: form.get('accountId') ?? undefined })
      });
      setNotice(settingGoal ? 'Meta atualizada.' : action === 'DEPOSIT' ? 'Dinheiro guardado.' : 'Crédito na conta de ' + money(-receipt.cents + netGain(receipt)) + ', incluindo ' + money(netGain(receipt)) + ' de juros líquidos.');
      setAction(undefined);
      onSaved();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível concluir a operação.');
    } finally {
      setBusy(false);
    }
  }

  return <section className="panel savings" aria-labelledby="cofrinho">
    <div className="savings-head">
      <i><BsPiggyBank /></i>
      <div><h2 id="cofrinho">Cofrinho</h2><small>{calculated ? ready ? 'Saldo líquido' : 'Saldo líquido estimado' : 'Principal guardado'}</small></div>
      <b>{calculated ? brl(actual.liquido) : money(saved)}</b>
    </div>
    {eligible && <div className="projection">
      {failed || actual?.pendente ? <div className="savings-controls">
        <small>{actual?.pendente ? 'Falta a taxa CDI de ' + actual.pendente.split('-').reverse().join('/') + '.' : 'CDI indisponível.'} Resgate pausado até a atualização.</small>
        <button type="button" onClick={() => retry(n => n+1)}>Atualizar CDI</button>
      </div> : !ready ? <small>Consultando o CDI diário…</small> : null}
      {calculated && <>
        <dl>
          <div><dt>Principal guardado</dt><dd>{money(saved)}</dd></div>
          <div><dt>Saldo bruto</dt><dd>{brl(actual.bruto)}</dd></div>
          <div><dt>Juros líquidos em aberto</dt><dd>{brl(actual.liquido - actual.principal)}</dd></div>
          <div><dt>Ganho bruto no mês</dt><dd>{brl(actual.ganhoBrutoMes)}</dd></div>
          <div><dt>Ganho líquido no mês</dt><dd>{brl(actual.ganhoLiquidoMes)}</dd></div>
          <div><dt>IOF e IR provisionados</dt><dd>{brl(actual.iof)} · {brl(actual.ir)}</dd></div>
        </dl>
        <small>{demoMode?'CDI simulado · 11,15% a.a. · Valores aproximados':'CDI diário · Banco Central (SGS 12)'} · {actual.pendente ? 'Estimativa até' : 'Juros apurados até'} {actual.referencia.split('-').reverse().join('/')}</small>
      </>}
    </div>}
    {goal && <>
      <progress aria-label="Progresso da meta" max={goal} value={Math.min(goalBalance, goal)} />
      <small>Meta de {money(goal)} · {goalBalance >= goal ? 'Meta atingida!' : 'Faltam ' + money(goal - goalBalance)}</small>
    </>}
    <div className="savings-controls">
      {current ? <>
        <small>Disponível hoje nas contas <strong>{money(availableToday)}</strong></small>
        <button className="primary" disabled={busy || (accounts.length ? accounts.every(a=>a.available<=0) : availableToday <= 0)} onClick={() => choose('DEPOSIT')}>Guardar</button>
        <button disabled={busy || saved <= 0 || !ready} onClick={() => choose('WITHDRAW')}>Resgatar</button>
        <button disabled={busy} onClick={() => choose('GOAL')}>{goal ? 'Editar meta' : 'Definir meta'}</button>
      </> : <small>Para movimentar a reserva ou editar a meta, volte ao mês atual.</small>}
    </div>
    {action && <form key={action} onSubmit={submit}>
      <label>{action === 'GOAL' ? 'Meta (R$)' : action === 'DEPOSIT' ? 'Valor a guardar (R$)' : 'Principal a resgatar (R$)'}
        <input name="amount" inputMode="decimal" placeholder="0,00" required autoFocus
          defaultValue={action === 'GOAL' && goal ? (goal / 100).toFixed(2).replace('.', ',') : ''} />
      </label>
      {action!=='GOAL' && accounts.length>0 && <AccountSelect accounts={accounts} label={action==='DEPOSIT'?'Conta de origem':'Conta de destino'} balances/>}
      {action === 'DEPOSIT' && <label>Percentual do CDI (%)
        <input name="percent" inputMode="decimal" required defaultValue="100" pattern="[0-9]{1,6}([.,][0-9]{1,6})?" />
      </label>}
      {action === 'WITHDRAW' && <>
        <button type="button" onClick={e => {
          const input = e.currentTarget.form?.elements.namedItem('amount') as HTMLInputElement;
          input.value = (saved / 100).toFixed(2).replace('.', ',');
        }}>Resgatar tudo</button>
        <small>Os juros líquidos da parte resgatada serão somados automaticamente ao principal.</small>
      </>}
      <button disabled={busy || (action === 'WITHDRAW' && !ready)} className="primary">Confirmar · {labels[action]}</button>
      <button type="button" disabled={busy} onClick={() => choose()}>Cancelar</button>
    </form>}
    {error && <p role="alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    <YieldPanel key={month + ':' + movements[0]?.id} month={month} />
    <details open>
      <summary>Extrato do mês ({movements.length}) · {net > 0 ? '+' : ''}{money(net)}</summary>
      {!movements.length && <small>Nenhuma movimentação neste mês.</small>}
      {movements.map(m => <div className="row" key={m.id}>
        <div>{m.cents > 0 ? 'Depósito' : 'Resgate'}<small>{m.date.split('-').reverse().join('/')}</small>
          {m.cents < 0 && <small>Juros líquidos {money(netGain(m))} · IOF {money(m.iofCents || 0)} · IR {money(m.irCents || 0)} · Crédito {money(-m.cents + netGain(m))}</small>}</div>
        <strong className={m.cents > 0 ? 'in' : 'out'}>{m.cents > 0 ? '+' : ''}{money(m.cents)}</strong>
      </div>)}
    </details>
  </section>;
}
