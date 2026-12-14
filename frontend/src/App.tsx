import { FormEvent, useState, useEffect } from 'react';
import { FiArrowDownLeft, FiArrowUpRight, FiCalendar, FiCheck, FiChevronLeft, FiChevronRight, FiMenu, FiRepeat, FiUpload, FiShield, FiTarget, FiLogOut, FiSettings, FiUsers, FiCreditCard, FiBriefcase, FiGrid, FiTrendingUp, FiBarChart2, FiList, FiEdit2, FiInbox, FiPlus, FiSearch, FiTrash2 } from 'react-icons/fi';
import { BsWallet2, BsPiggyBank } from 'react-icons/bs';
import { api, Entry, Summary, money } from './ledger';

import SavingsPanel from './SavingsPanel';

import Investments from './Investments';
import { periodLabel } from './finance';
import Reports from './Reports';
import './wealth.css';
import { Accounts, AccountSelect, Banks } from './Accounts';
import Cards from './Cards';
import Profile from './Profile';
import { User, Users } from './Login';
import { Schedules, Statements, Security } from './Operations';
import Planning from './Planning';
import Dashboard from './Dashboard';

const sections = [
  { name: 'Visão geral', icon: FiGrid },
  { name: 'Lançamentos', icon: FiList },
  { name: 'Cofrinho', icon: BsPiggyBank },
  { name: 'Investimentos', icon: FiTrendingUp },
  { name: 'Análise financeira', icon: FiBarChart2 },
  { name: 'Contas bancárias', icon: FiBriefcase },
  { name: 'Cartões de crédito', icon: FiCreditCard },
  { name: 'Orçamentos e metas', icon: FiTarget },
  { name: 'Agendamentos', icon: FiRepeat },
  { name: 'Importar extrato', icon: FiUpload },
  { name: 'Backup e segurança', icon: FiShield },
  { name: 'Minha conta', icon: FiSettings },
  { name: 'Usuários', icon: FiUsers }
];

const otherLabels: Record<string,string> = {
  'Outras receitas': 'Outras Receitas',
  'Outras despesas': 'Outras Despesas'
};

function CategoryAndDate({ categories, initialDate, initialCategory }: {
  categories: Record<string,string>;
  initialDate: string;
  initialCategory?: string;
}) {
  const [date, setDate] = useState(initialDate);
  const [category, setCategory] = useState(initialCategory ?? '');
  const allowsBonus = (value: string) => ['12', '01'].includes(value.slice(5,7));
  const bonus = '13º salário';

  return <>
    <label>Categoria<select name="category" required value={category}
      onChange={event => setCategory(event.target.value)}>
      <option value="" disabled>Selecione</option>
      {['Receita','Despesa'].map(type => <optgroup label={type} key={type}>
        {Object.keys(categories)
          .filter(name => categories[name] === type && (name !== bonus || allowsBonus(date)))
          .sort((a,b) => Number(a in otherLabels) - Number(b in otherLabels) || a.localeCompare(b,'pt-BR'))
          .map(name => <option key={name} value={name}>{otherLabels[name] ?? name}</option>)}
      </optgroup>)}
    </select></label>
    <label>Data<input type="date" required name="date" min="1000-01-01" max="9999-12-31"
      value={date} onChange={event => {
        const next = event.target.value;
        setDate(next);
        if (!allowsBonus(next) && category === bonus) setCategory('');
      }} /></label>
  </>;
}

export default function App({user,logout,onUser}:{user?:User;onUser?:(u:User)=>void;logout?:()=>void}) {
  const tabs = user?.id===1 ? sections : sections.slice(0,-1);
  const [compact,collapse]=useState(false);
  const [mobile,drawer]=useState(false);
  const [banks,setBanks]=useState<Banks>({accounts:[],total:0,changes:[]});
  const [tab, setTab] = useState(0);

  function switchTab(index: number) {
    setTab(index);
    drawer(false);
    document.getElementById('tab-' + index)?.focus();
  }
  const today = new Date().toLocaleDateString('sv-SE');
  const [month, setMonth] = useState(today.slice(0, 7));
  const [annual,setAnnual]=useState(false);
  const [yearData,setYearData]=useState<Summary>();
  const annualView=annual&&tab===0;
  const [edit, setEdit] = useState<Entry>();
  const [query, setQuery] = useState('');
  const [error, setError] = useState('');
  const [revision, refresh] = useState(0);
  const [savingsRevision, reloadSavings] = useState(0);
  const [busy, setBusy] = useState(false);
  const [categories, setCategories] = useState<Record<string,string>>({});
  const [summary, setSummary] = useState<Summary>();
  const rows=summary?.rows??[];
  const overview=annualView?yearData:summary;
  const { income, expense, balance }=overview??{income:0,expense:0,balance:0};
  const term = query.trim().toLocaleLowerCase('pt-BR');
  const visible = rows.filter(row =>
    (row.description + ' ' + row.category).toLocaleLowerCase('pt-BR').includes(term));
  const title = new Date(month + '-01T12:00').toLocaleDateString('pt-BR', { month: 'long', year: 'numeric' });

  useEffect(() => {
    const controller = new AbortController();
    const options = { signal: controller.signal };
    const timer = setTimeout(async () => {
      try {
        if(user) await api('/schedules/sync',{...options,method:'POST'});
        const [types, data, bankData, year] = await Promise.all([
          api<Record<string,string>>('/categories', { ...options, cache: 'no-store' }),
          api<Summary>('/entries?' + new URLSearchParams({month}), options),
          api<Banks>('/accounts?month='+month, options),
          annualView?api<Summary>('/entries?month='+month+'&annual=true',options):undefined
        ]);
        if (!controller.signal.aborted) {
          if (bankData?.accounts) setBanks(bankData);
          setCategories(types);
          setYearData(year);
          setSummary(data);
        }
      } catch {
        if (!controller.signal.aborted) {
          setSummary(undefined);
          setError('Não foi possível consultar a API. Recarregue a página.');
        }
      }
    }, 150);
    return () => { clearTimeout(timer); controller.abort(); };
  }, [month, revision, savingsRevision, user, annualView]);

  function changeMonth(next: string) {
    if (next !== month) setSummary(undefined);
    setMonth(next);
    setEdit(undefined);
    setQuery('');
    setError('');
  }

  async function save(method: string, item?: Entry, body?: string) {
    if (busy) return;
    setBusy(true);
    try {
      const path = item ? '/entries/' + item.id + '?version=' + item.version : '/entries';
      const saved = await api<Entry | undefined>(path, { method, body, headers: {'Content-Type':'application/json'} });
      changeMonth(saved ? saved.date.slice(0,7) : month);
      refresh(n => n+1);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Falha ao salvar.');
    } finally {
      setBusy(false);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    save(edit ? 'PUT' : 'POST', edit, JSON.stringify(Object.fromEntries(form)));
  }

  const banking={banks,today,busy,setBusy,refresh:()=>reloadSavings(n=>n+1)};
  return <div className={'workspace'+(compact?' compact':'')+(mobile?' drawerOpen':'')}>
    {mobile && <button className="curtain" aria-label="Fechar menu" onClick={()=>drawer(false)}/>}
    <aside className="rail">
      <div className="logo"><i><BsWallet2/></i><strong>Meu Financeiro</strong>
        <button title="Recolher menu" onClick={()=>collapse(!compact)}><FiMenu/></button>
      </div>
      <div role="tablist" aria-orientation="vertical" aria-label="Áreas do financeiro">
        {tabs.map(({name,icon:Icon},index)=><button key={name} id={'tab-'+index} title={name}
          role="tab" aria-selected={tab===index} aria-controls={'panel-'+index} disabled={busy}
          onClick={()=>switchTab(index)} tabIndex={tab===index?0:-1}
          onKeyDown={event=>{
            const next={ArrowDown:(index+1)%tabs.length,ArrowUp:(index+tabs.length-1)%tabs.length,
              ArrowLeft:(index+tabs.length-1)%tabs.length,ArrowRight:(index+1)%tabs.length,Home:0,End:tabs.length-1}[event.key];
            if(next!==undefined){event.preventDefault();setTab(next);document.getElementById('tab-'+next)?.focus();}
          }}><Icon aria-hidden="true"/><span>{name}</span></button>)}
      </div>
      <div className="profile"><span>{user?.nome}<small>{user?.id===1?'Titular':'Usuário '+user?.id}</small></span>
        <button title="Sair" aria-label="Sair" onClick={logout}><FiLogOut/></button>
      </div>
    </aside>
    <main>
    <div className="mobileBrand"><button aria-label="Abrir menu" onClick={()=>drawer(true)}><FiMenu/></button>Meu Financeiro</div>
    <section className="heading">
      <h1>{tabs[tab].name}</h1>
      {(tab===0||tab===4)&&<div className="periodModes" role="group" aria-label="Duração do período">
        {[false,true].map(mode=><button key={String(mode)} disabled={busy} aria-pressed={annual===mode}
          onClick={()=>{if(annual!==mode){setYearData(undefined);setAnnual(mode);}}}>{mode?'Anual · 12 meses':'Mensal'}</button>)}
      </div>}
      {tab<8 && <nav aria-label="Período">
        <button aria-label="Mês anterior" disabled={busy || !summary || month === '1000-01'} onClick={() => changeMonth(summary!.previousMonth)}><FiChevronLeft /></button>
        <span><FiCalendar /> {annual&&(tab===0||tab===4)?periodLabel(month,true):title}</span>
        <button aria-label="Próximo mês" disabled={busy || !summary || month === '9999-12'} onClick={() => changeMonth(summary!.nextMonth)}><FiChevronRight /></button>
      </nav>}
    </section>
    {summary ? <>
      <div role="tabpanel" id="panel-5" aria-labelledby="tab-5" hidden={tab!==5}>
        {tab===5&&<Accounts key={month} {...banking}/>}
      </div>
      <div role="tabpanel" id="panel-6" aria-labelledby="tab-6" hidden={tab!==6}>
        {tab===6&&<Cards key={month} {...banking} month={month} categories={categories}/>}
      </div>
      <div role="tabpanel" id="panel-7" aria-labelledby="tab-7" hidden={tab!==7}>
        {tab===7&&<Planning key={month} month={month} categories={categories} busy={busy} setBusy={setBusy}/>}
      </div>
      <div role="tabpanel" id="panel-8" aria-labelledby="tab-8" hidden={tab!==8}>
        {tab===8&&<Schedules {...banking} categories={categories}/>}
      </div>
      <div role="tabpanel" id="panel-9" aria-labelledby="tab-9" hidden={tab!==9}>
        {tab===9&&<Statements {...banking} categories={categories}/>}
      </div>
      <div role="tabpanel" id="panel-10" aria-labelledby="tab-10" hidden={tab!==10}>
        {tab===10&&<Security {...banking}/>}
      </div>
      <div role="tabpanel" id="panel-11" aria-labelledby="tab-11" hidden={tab!==11}>
        {tab===11&&user&&<Profile user={user} onUser={onUser} busy={busy} setBusy={setBusy}/>}
      </div>
      {user?.id===1&&<div role="tabpanel" id="panel-12" aria-labelledby="tab-12" hidden={tab!==12}>
        {tab===12&&<Users openProfile={()=>switchTab(11)}/>} 
      </div>}
      <div role="tabpanel" id="panel-0" aria-labelledby="tab-0" hidden={tab !== 0}>
      {overview?<><section className="cards">
        <article className="balance"><span><i><BsWallet2 /></i>Saldo final em conta</span><b>{money(balance)}</b>
          <small>Saldo inicial {money(overview.opening ?? 0)}</small></article>
        <article><span><i className="in"><FiArrowDownLeft /></i>Receitas</span><b>{money(income)}</b></article>
        <article><span><i className="out"><FiArrowUpRight /></i>Despesas</span><b>{money(expense)}</b></article>
      </section>
      {!!overview.adjustments && <p className="adjustment">Aberturas e ajustes no período · {money(overview.adjustments)}</p>}
      {tab===0&&<Planning annual={annual} key={month+String(annual)+':'+revision+':'+savingsRevision} month={month} categories={categories}
        busy={busy} setBusy={setBusy} open={()=>switchTab(7)}/>}
      <Dashboard annual={annualView} summary={overview} categories={categories} openEntries={() => switchTab(1)} openSavings={() => switchTab(2)} /></>:<p role="status">Carregando os 12 meses…</p>}
      </div>
      <div role="tabpanel" id="panel-3" aria-labelledby="tab-3" hidden={tab !== 3}>
        {tab === 3 && <Investments key={month} month={month} busy={busy} setBusy={setBusy} openSavings={()=>switchTab(2)}/>}
      </div>
      <div role="tabpanel" id="panel-4" aria-labelledby="tab-4" hidden={tab !== 4}>
        {tab === 4 && <Reports openProfile={()=>switchTab(11)} annual={annual} key={month+String(annual)} month={month} busy={busy} setBusy={setBusy}/>}
      </div>
      <div role="tabpanel" id="panel-2" aria-labelledby="tab-2" hidden={tab !== 2}>
      {tab === 2 && (summary.savings ? <SavingsPanel key={month} savings={summary.savings} month={month} accounts={banks.accounts}
        busy={busy} setBusy={setBusy} onSaved={() => reloadSavings(n => n + 1)} />
        : <p role="alert">Reinicie o sistema para ativar o cofrinho e o saldo acumulado.</p>)}
      </div>
      <div role="tabpanel" id="panel-1" aria-labelledby="tab-1" hidden={tab !== 1}>
      <section className="panel">
        <fieldset disabled={busy} style={{border:0,padding:0,margin:0,minWidth:0}}>
        <h2>{edit ? 'Editar lançamento' : 'Novo lançamento'}</h2>
        <form className="entryForm" key={edit?.id ?? month + revision} onSubmit={submit}>
          <label>Descrição<input name="description" required maxLength={120} placeholder="Ex. Mercado" defaultValue={edit?.description} /></label>
          {banks.accounts.length>0&&<AccountSelect accounts={banks.accounts} initial={edit?.accountId}/>}
          <CategoryAndDate categories={categories} initialCategory={edit?.category}
            initialDate={edit?.date ?? (today.startsWith(month) ? today : month + '-01')} />
          <label>Valor (R$)<input name="value" required inputMode="decimal" placeholder="0,00" defaultValue={edit && (edit.cents / 100).toFixed(2).replace('.',',')} /></label>
          <button className="primary" disabled={busy}>{edit ? <><FiCheck />Salvar</> : <><FiPlus />Adicionar</>}</button>
          {edit && <button type="button" onClick={() => changeMonth(month)}>Cancelar</button>}
        </form>
        </fieldset>
        {error && <p role="alert">{error}</p>}
      </section>
      <section className="panel">
        <div className="toolbar"><h2>Histórico <em>{visible.length}</em></h2>
          <div className="search"><FiSearch /><input type="search" placeholder="Buscar lançamento" aria-label="Buscar lançamento" disabled={busy} value={query} onChange={e => setQuery(e.target.value)} /></div>
        </div>
        {!visible.length && <div className="empty"><i><FiInbox /></i>
          <strong>{query.trim() ? 'Nenhum resultado' : 'Nenhum lançamento neste mês'}</strong>
          {query.trim() ? 'Tente outra descrição ou categoria.' : 'Use o formulário acima para registrar uma receita ou despesa.'}
        </div>}
        {visible.map(e => {
          const incoming = categories[e.category] === 'Receita';
          return <div className="row" key={e.id}>
            <div><strong>{e.description}</strong><small>{e.date.split('-').reverse().join('/')} · {e.category} · {banks.accounts.find(a=>a.id===e.accountId)?.name}</small></div>
            <strong className={incoming ? 'in' : 'out'}>{incoming ? '+' : '−'} {money(e.cents)}</strong>
            {e.managed?<small>Cartão</small>:<div>
              <button disabled={busy} aria-label={'Editar ' + e.description} onClick={() => {
                setEdit(e);
                setError('');
                document.querySelector('fieldset form')?.scrollIntoView?.({block:'center'});
              }}><FiEdit2 /></button>
              <button disabled={busy} aria-label={'Excluir ' + e.description} onClick={() => {
                if (window.confirm('Excluir “' + e.description + '” de ' + money(e.cents) + '?')) save('DELETE', e);
              }}><FiTrash2 /></button>
            </div>}
          </div>;
        })}
      </section>
      </div>
    </> : <p role="alert">{error || 'Carregando lançamentos…'}</p>}
  </main></div>;
}


