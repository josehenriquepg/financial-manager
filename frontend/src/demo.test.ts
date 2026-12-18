import { demoRequest } from './demo';
import { demoKey } from './demoMode';
import { Entry, Summary } from './ledger';
import { Historico, Painel } from './finance';

const request = <T>(path: string, method = 'GET', data?: object) =>
  demoRequest<T>(path, { method, body: JSON.stringify(data) });
const today = new Date().toLocaleDateString('sv-SE');
const entry = { description: 'Teste', value: '125,55', category: 'Lazer', date: today, accountId: 0 };
const summary = () => request<Summary>('/entries');

beforeEach(() => localStorage.removeItem(demoKey));

test('persiste criação, edição e exclusão sem tocar em outras chaves', () => {
  localStorage.setItem('outro', 'ok');
  const original = summary();
  const row = request<Entry>('/entries', 'POST', entry);
  expect(summary().balance).toBe(original.balance - 12555);
  request('/entries/' + row.id + '?version=0', 'PUT', { ...entry, value: '10', category: 'Salário' });
  expect(summary().balance).toBe(original.balance + 1000);
  request('/entries/' + row.id + '?version=1', 'DELETE');
  expect(summary().balance).toBe(original.balance);
  expect(localStorage.getItem('outro')).toBe('ok');
});

test('atualiza a carteira e o saldo quando há aporte', () => {
  const before = summary();
  const total = () => request<Painel>('/investments').indicadores.totalAportado;
  const original = total();
  request('/savings', 'POST', { type: 'DEPOSIT', value: '250', accountId: 0 });
  expect(total()).toBeCloseTo(original + 250);
  expect(summary().balance).toBe(before.balance - 25000);
  expect(() => request('/savings', 'POST', { type: 'WITHDRAW', value: '99999999' })).toThrow();
  expect(summary().savings.saved).toBe(before.savings.saved + 25000);
});

test('separa diagnósticos mensais e anuais e preserva o histórico', () => {
  const reports = (annual = false) => request<Historico>('/reports?annual=' + annual).registros;
  const current = reports()[0];
  expect(current.origem).toBe('IA');
  expect(reports(true)[0].metricas.fluxo.despesa).toBeGreaterThan(current.metricas.fluxo.despesa);
  request('/entries', 'POST', entry);
  request('/reports', 'POST', { periodo: today.slice(0, 7), origem: 'LOCAL' });
  expect(reports()[0].metricas.fluxo.despesa).toBeCloseTo(current.metricas.fluxo.despesa + 125.55);
  expect(reports()[1]).toEqual(current);
});

test('transferências mantêm o saldo consolidado e agendamentos não duplicam', () => {
  const original = summary();
  request('/accounts/transfer', 'POST', { from: 0, to: 1, value: '25,00' });
  expect(summary().balance).toBe(original.balance);
  request('/schedules', 'POST', { ...entry, frequency: 'ONCE', start: today });
  request('/schedules/sync', 'POST');
  expect(summary().balance).toBe(original.balance - 12555);
});
