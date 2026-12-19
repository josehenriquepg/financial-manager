import { demoMode, resetDemo } from './demoMode';
import { useRef, FormEvent, useState, useEffect } from 'react';
import { FiArrowDownLeft, FiArrowUpRight, FiCalendar, FiCheck, FiChevronLeft, FiChevronRight, FiMenu, FiRepeat, FiUpload, FiX, FiLogOut, FiSettings, FiUsers, FiCreditCard, FiGrid, FiTrendingUp, FiBarChart2, FiList, FiEdit2, FiInbox, FiPlus, FiSearch, FiTrash2 } from 'react-icons/fi';
import { BsWallet2 } from 'react-icons/bs';
import { api, Entry, Summary, money } from './ledger';

import SavingsPanel from './SavingsPanel';

import InstallApp from './InstallApp';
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
  { id:0, name:'Visão geral', icon:FiGrid },
  { id:1, name:'Lançamentos', icon:FiList },
  { id:3, name:'Investimentos', icon:FiTrendingUp, pages:[
    {id:3,name:'Carteira'}, {id:2,name:'Cofrinho'}, {id:7,name:'Orçamentos e metas'}
  ] },
  { id:4, name:'Análise financeira', icon:FiBarChart2 },
  { id:5, name:'Contas e Cartões', icon:FiCreditCard },
  { id:11, name:'Usuários', icon:FiUsers }
];

function nextTab(key:string,index:number,count:number){
  return {ArrowDown:(index+1)%count,ArrowUp:(index+count-1)%count,
    ArrowLeft:(index+count-1)%count,ArrowRight:(index+1)%count,Home:0,End:count-1}[key];
}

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

function MovementSummary({data}:{data:Summary}) {
  const {income,expense,balance,opening}=data;
  return <section className="cards">
        <article className="balance"><span><i><BsWallet2 /></i>Saldo final em conta</span><b>{money(balance)}</b>
          <small>Saldo inicial {money(opening ?? 0)}</small></article>
        <article><span><i className="in"><FiArrowDownLeft /></i>Receitas</span><b>{money(income)}</b></article>
        <article><span><i className="out"><FiArrowUpRight /></i>Despesas</span><b>{money(expense)}</b></article>
      </section>;
}

export default function App({user,logout,onUser}:{user?:User;onUser?:(u:User)=>void;logout?:()=>void}) {
  const tabs = user?.id===1 ? sections : sections.slice(0,-1);
  const [compact,collapse]=useState(false);
  const [mobile,drawer]=useState(false);
  const [banks,setBanks]=useState<Banks>({accounts:[],total:0,changes:[]});
  const [tab, setTab] = useState(0);

  const active=tabs.find(t=>t.id===tab||t.pages?.some(p=>p.id===tab));
  const scheduleDialog=useRef<HTMLDialogElement>(null);
  const [scheduling,setScheduling]=useState(false);

  function switchTab(id:number){
    setTab(id);
    drawer(false);
    if(id===10||tabs.some(t=>t.pages?.some(p=>p.id===id))){
      requestAnimationFrame(()=>document.getElementById(id===10?'profileTitle':'page-'+id)?.focus());
    }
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
  const dialog=useRef<HTMLDialogElement>(null);
  const [importing,setImporting]=useState(false);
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
        {tabs.map(({id,name,icon:Icon,pages},index)=><button key={id} id={'tab-'+id} title={name}
          role="tab" aria-label={name} aria-selected={active?.id===id}
          aria-controls={(pages?'group-':'panel-')+id} disabled={busy}
          onClick={()=>switchTab(id)} tabIndex={(active?.id??0)===id?0:-1}
          onKeyDown={event=>{
            const next=nextTab(event.key,index,tabs.length);
            if(next!==undefined){
              event.preventDefault();
              setTab(tabs[next].id);
              document.getElementById('tab-'+tabs[next].id)?.focus();
            }
          }}><Icon aria-hidden="true"/><span>{name}</span></button>)}
      </div>
      <div className="profile"><span>{user?.nome}<small>{user?.id===1?'Titular':'Usuário '+user?.id}</small></span>
        {!demoMode && <><button title="Minha conta" aria-label="Minha conta" aria-pressed={tab===10}
          disabled={busy} onClick={()=>switchTab(10)}><FiSettings/></button>
        <button title="Sair" aria-label="Sair" onClick={logout}><FiLogOut/></button></>}
      </div>
    </aside>
    <main>
    <div className="mobileBrand"><button aria-label="Abrir menu" onClick={()=>drawer(true)}><FiMenu/></button>Meu Financeiro</div>
    {demoMode && <div className="demoNotice">
      <span>Modo Demonstração (dados fictícios salvos no navegador)</span>
      <button type="button" disabled={busy} onClick={resetDemo}>Restaurar dados originais</button>
    </div>}
    <section className="heading">
      <h1 id="profileTitle" tabIndex={-1}>{active?.name??'Minha conta'}</h1>
      {!demoMode&&tab===1&&<button type="button" className="importButton" disabled={busy}
        onClick={()=>{setImporting(true);dialog.current?.showModal();}}>
        <FiUpload/> Importar extrato
      </button>}
      {(tab===0||tab===4)&&<div className="periodModes" role="group" aria-label="Duração do período">
        {[false,true].map(mode=><button key={String(mode)} disabled={busy} aria-pressed={annual===mode}
          onClick={()=>{if(annual!==mode){setYearData(undefined);setAnnual(mode);}}}>{mode?'Anual · 12 meses':'Mensal'}</button>)}
      </div>}
      <InstallApp/>
      {tab<8 && <nav aria-label="Período">
        <button aria-label="Mês anterior" disabled={busy || !summary || month === '1000-01'} onClick={() => changeMonth(summary!.previousMonth)}><FiChevronLeft /></button>
        <span><FiCalendar /> {annual&&(tab===0||tab===4)?periodLabel(month,true):title}</span>
        <button aria-label="Próximo mês" disabled={busy || !summary || month === '9999-12'} onClick={() => changeMonth(summary!.nextMonth)}><FiChevronRight /></button>
      </nav>}
    </section>
    {summary ? <>
      {tabs.map(group=>group.pages&&<div key={group.id} role="tabpanel" id={'group-'+group.id}
        aria-labelledby={'tab-'+group.id} hidden={active?.id!==group.id}>
        <div className="pageTools">
          <div className="pageTabs" role="tablist" aria-label={group.name}>
            {group.pages.map(({id,name},index)=><button key={id} role="tab" id={'page-'+id}
              aria-controls={'panel-'+id} disabled={busy} aria-selected={tab===id}
              tabIndex={tab===id?0:-1} onClick={()=>setTab(id)}
              onKeyDown={event=>{
                const next=nextTab(event.key,index,group.pages!.length);
                if(next!==undefined){event.preventDefault();switchTab(group.pages![next].id);}
              }}>{name}</button>)}
          </div>

        </div>
        {group.pages.map(({id})=><div key={id} role="tabpanel" id={'panel-'+id}
          aria-labelledby={'page-'+id} hidden={tab!==id}>
            {id===2&&tab===id && (summary.savings ? <SavingsPanel key={month} savings={summary.savings} month={month} accounts={banks.accounts}
        busy={busy} setBusy={setBusy} onSaved={() => reloadSavings(n => n + 1)} />
        : <p role="alert">Reinicie o sistema para ativar o cofrinho e o saldo acumulado.</p>)}
            {id===3&&tab===id && <Investments key={month} month={month} busy={busy} setBusy={setBusy} openSavings={()=>switchTab(2)}/>}
            {id===7&&tab===id&&<Planning key={month} month={month} categories={categories} busy={busy} setBusy={setBusy}/>}
        </div>)}
      </div>)}
      <div role="tabpanel" id="panel-5" aria-labelledby="tab-5" hidden={tab!==5}>
        {tab===5&&<>
          <section aria-labelledby="accountsTitle">
            <h2 id="accountsTitle">Contas bancárias</h2>
            <Accounts key={month} {...banking}/>
          </section>
          <section className="creditSection" aria-labelledby="cardsTitle">
            <div className="creditHeading">
              <h2 id="cardsTitle">Cartões de crédito</h2>
              <button className="importButton" disabled={busy}
            onClick={()=>{setScheduling(true);scheduleDialog.current?.showModal();}}>
            <FiRepeat/> Agendamentos
          </button>
            </div>
            <Cards key={month} {...banking} month={month} categories={categories}/>
          </section>
        </>}
      </div>
      <dialog ref={scheduleDialog} className="statementDialog scheduleDialog" aria-labelledby="scheduleTitle"
        onCancel={e=>{if(busy)e.preventDefault();}} onClose={()=>setScheduling(false)}>
        <div className="dialogHeading">
          <h2 id="scheduleTitle">Agendamentos</h2>
          <button type="button" aria-label="Fechar" disabled={busy} onClick={()=>scheduleDialog.current?.close()}><FiX/></button>
        </div>
        {scheduling&&<Schedules {...banking} categories={categories}/>}
      </dialog>
      {tab===10&&user&&<section aria-labelledby="profileTitle">
        <Profile user={user} onUser={onUser} busy={busy} setBusy={setBusy}/>
        <h2 className="securityTitle">Backup e segurança</h2>
        <Security {...banking}/>
      </section>}
      {user?.id===1&&<div role="tabpanel" id="panel-11" aria-labelledby="tab-11" hidden={tab!==11}>
        {tab===11&&<Users openProfile={()=>switchTab(10)}/>}
      </div>}
      <div role="tabpanel" id="panel-0" aria-labelledby="tab-0" hidden={tab !== 0}>
      {overview?<>{tab===0&&<MovementSummary data={overview}/>}
      {!!overview.adjustments && <p className="adjustment">Aberturas e ajustes no período · {money(overview.adjustments)}</p>}
      {tab===0&&<Planning annual={annual} key={month+String(annual)+':'+revision+':'+savingsRevision} month={month} categories={categories}
        busy={busy} setBusy={setBusy} open={()=>switchTab(7)}/>}
      <Dashboard annual={annualView} summary={overview} categories={categories} openEntries={() => switchTab(1)} openSavings={() => switchTab(2)} /></>:<p role="status">Carregando os 12 meses…</p>}
      </div>
      <div role="tabpanel" id="panel-4" aria-labelledby="tab-4" hidden={tab !== 4}>
        {tab === 4 && <Reports openProfile={()=>switchTab(10)} annual={annual} key={month+String(annual)} month={month} busy={busy} setBusy={setBusy}/>}
      </div>
      <div role="tabpanel" id="panel-1" aria-labelledby="tab-1" hidden={tab !== 1}>
      {tab===1&&<MovementSummary data={summary}/>}
      <dialog ref={dialog} className="statementDialog" aria-labelledby="importTitle"
        onCancel={e=>{if(busy)e.preventDefault();}} onClose={()=>setImporting(false)}>
        <div className="dialogHeading">
          <h2 id="importTitle">Importar extrato</h2>
          <button type="button" aria-label="Fechar" disabled={busy} onClick={()=>dialog.current?.close()}><FiX/></button>
        </div>
        {importing&&<Statements {...banking} categories={categories}/>}
      </dialog>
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
