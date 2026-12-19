import { demoMode } from './demoMode';

export type Entry = {
  accountId: number;
  managed: boolean;
  id: string;
  version: number;
  date: string;
  description: string;
  category: string;
  cents: number;
};

export type ActualYield = {
  referencia: string;
  pendente: string | null;
  principal: number;
  bruto: number;
  liquido: number;
  iof: number;
  ir: number;
  ganhoBrutoMes: number;
  ganhoLiquidoMes: number;
};

export type Movement = {
  id: number;
  date: string;
  cents: number;
  grossCents: number;
  iofCents: number;
  irCents: number;
};

export type Savings = {
  saved: number;
  net: number;
  availableToday: number;
  today: string;
  goal: number | null;
  movements: Movement[];
};

export type Summary = {
  opening: number;
  adjustments: number;
  savings: Savings;
  month: string;
  previousMonth: string;
  nextMonth: string;
  income: number;
  expense: number;
  balance: number;
  rows: Entry[];
};

export const money = (cents: number) =>
  (cents / 100).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });

let currentUser = '';
export function setCurrentUser(id?:number) { currentUser = id ? String(id) : ''; }

export async function api<T>(path: string, options: RequestInit): Promise<T> {
  if (demoMode) return (await import('./demo')).demoRequest<T>(path, options);
  const headers = new Headers(options.headers);
  headers.set('X-Finance-App','1');
  if(currentUser) headers.set('X-Finance-User',currentUser);
  const response = await fetch('/api' + path, {...options,headers,credentials:'same-origin',redirect:'error',cache:'no-store'});
  if(response.status===401 && path!=='/auth/login') window.dispatchEvent(new Event('finance:expired'));
  if (!response.ok) {
    const problem = await response.json().catch(() => ({}));
    throw new Error(problem.detail || 'Falha ao acessar o servidor.');
  }
  return response.status === 204 ? undefined as T : response.json();
}
