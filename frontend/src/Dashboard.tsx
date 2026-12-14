import { FiArrowRight, FiPieChart } from 'react-icons/fi';
import { BsPiggyBank } from 'react-icons/bs';
import { money, Summary } from './ledger';

type Props = {
  annual?:boolean;
  summary: Summary;
  categories: Record<string,string>;
  openEntries: () => void;
  openSavings: () => void;
};

const colors = ['#146954', '#409ab0', '#e8ac50', '#7566b0', '#d77864', '#98a9bb'];

export default function Dashboard({annual,summary, categories, openEntries, openSavings}: Props) {
  const { rows, expense, savings } = summary;
  const totals = new Map<string,number>();
  for (const row of rows) {
    if (categories[row.category] === 'Despesa')
      totals.set(row.category, (totals.get(row.category) ?? 0) + row.cents);
  }
  const groups = Array.from(totals).sort((a,b) => b[1] - a[1]);
  const slices = groups.slice(0,5);
  if (groups.length > 5)
    slices.push(['Demais categorias', groups.slice(5).reduce((sum, [,value]) => sum + value, 0)]);
  let offset = 0;
  const gradient = slices.map(([,amount],i) => {
    const start = offset;
    offset += 100 * amount / expense;
    return colors[i] + ' ' + start + '% ' + offset + '%';
  }).join(', ');

  return <div className="overview">
    <section className="panel breakdown">
      <h2>Despesas por categoria</h2>
      {expense > 0 ? <div className="distribution">
        <div className="ring" aria-hidden="true" style={{background:'conic-gradient(' + gradient + ')'}}>
          <div><strong>{groups.length}</strong>{groups.length === 1 ? 'categoria' : 'categorias'}</div>
        </div>
        <ul>{slices.map(([name, amount], i) => <li key={name}>
          <span><b style={{background:colors[i]}} />{name}</span>
          <strong>{money(amount)}</strong>
        </li>)}</ul>
      </div> : <div className="empty">
        <i><FiPieChart /></i><strong>Nenhuma despesa no {annual?'período':'mês'}</strong>
        Registre uma despesa para ver a distribuição por categoria.
        <button onClick={openEntries}>Ir para lançamentos <FiArrowRight /></button>
      </div>}
    </section>
    <section className="panel recent">
      <h2>Últimos lançamentos</h2>
      {rows.length === 0 && <p>Você ainda não registrou lançamentos neste {annual?'período':'mês'}.</p>}
      {rows.slice(0,4).map(row => {
        const income = categories[row.category] === 'Receita';
        return <div className="row" key={row.id}>
          <div><strong>{row.description}</strong>
            <small>{row.date.slice(annual?0:5).split('-').reverse().join('/')} · {row.category}</small></div>
          <strong className={income ? 'in' : 'out'}>{income ? '+' : '−'} {money(row.cents)}</strong>
        </div>;
      })}
      <button onClick={openEntries}>{rows.length ? 'Ver lançamentos' : 'Novo lançamento'} <FiArrowRight /></button>
    </section>
    {savings && <section className="panel reserve">
      <i><BsPiggyBank /></i>
      <div><small>Principal no cofrinho</small><strong>{money(savings.saved)}</strong></div>
      <div><small>Depósitos menos resgates no {annual?'período':'mês'}</small><strong>{money(savings.net)}</strong></div>
      {savings.goal && <div><small>Meta</small><strong>{money(savings.goal)}</strong></div>}
      <button onClick={openSavings}>Abrir cofrinho <FiArrowRight /></button>
    </section>}
  </div>;
}
