import { FormEvent, useEffect, useState } from 'react';
import { FiArrowRight, FiEdit2, FiTrash2 } from 'react-icons/fi';
import { api, money } from './ledger';
import { jsonRequest, pct } from './finance';
import './planning.css';

type Kind='goal'|'budget';
type Plan={id:string;version:number;kind:Kind;label:string;period:string;target:number;saved:number;
  remaining:number;percent:number;monthly:number|null};
type Flow={month:string;income:number;expense:number;result:number;rate:number|null};
type Data={rate:number|null;history:Flow[];plans:Plan[];incomeChange:number;expenseChange:number};
type Props={annual?:boolean;month:string;categories:Record<string,string>;busy:boolean;setBusy:(v:boolean)=>void;open?:()=>void};
const period=(s:string)=>s.slice(5)+'/'+s.slice(0,4);
const value=(v:number)=>(v/100).toFixed(2).replace('.',',');
const delta=(v:number)=>(v>0?'+':'')+money(v);

function Progress({item:p}:{item:Plan}){
  const goal=p.kind==='goal';
  const status=goal ? p.remaining<=0?'Meta atingida':p.monthly===null?'Prazo encerrado':money(p.monthly)+' por mês'
    :p.remaining<0?'Excedido em '+money(-p.remaining):p.remaining===0?'Limite atingido':money(p.remaining)+' disponíveis';
  return <div className={'planProgress '+(!goal&&p.remaining<0?'over':!goal&&p.percent>=80?'near':'')}>
    <div><strong>{p.label}</strong><b>{pct(p.percent)}</b></div>
    <progress aria-label={p.label} max={p.target} value={Math.min(p.saved,p.target)}/>
    <div><span>{money(p.saved)} de {money(p.target)}</span><b>{status}</b></div>
    {goal&&<small>Prazo {period(p.period)}{p.remaining>0?' · Faltam '+money(p.remaining):''}</small>}
  </div>;
}

export function Trends({data,open}:{data:Data;open:()=>void}){
  const annual=data.history.length===12;
  const max=Math.max(1,...data.history.flatMap(f=>[f.income,f.expense]));
  const [selected,select]=useState(data.history.length-1);
  const point=data.history[selected];
  const budgets=data.plans.filter(p=>p.kind==='budget').sort((a,b)=>b.percent-a.percent);
  const goals=data.plans.filter(p=>p.kind==='goal');
  return <div className="planning overview">
    <section className="panel">
      <h2>Fluxo dos últimos {data.history.length} meses</h2>
      <div className="planLegend"><span>Receitas</span><span>Despesas</span></div>
      <div className={annual?"planBars yearBars":"planBars"}>{data.history.map((f,i)=>
        <button key={f.month} aria-pressed={selected===i} onClick={()=>select(i)}
          aria-label={period(f.month)+' · receitas '+money(f.income)+' · despesas '+money(f.expense)}>
          <span><i style={{height:100*f.income/max+'%'}}/><i style={{height:100*f.expense/max+'%'}}/></span>
          {annual?f.month.slice(5)+'/'+f.month.slice(2,4):period(f.month)}
        </button>)}</div>
      <div className="planStats" aria-live="polite">
        <span>Receitas<b>{money(point.income)}</b></span>
        <span>Despesas<b>{money(point.expense)}</b></span>
        <span>Resultado<b>{money(point.result)}</b></span>
      </div>
    </section>
    <section className="panel planFocus">
      <h2>Termômetro {annual?'dos 12 meses':'do mês'}</h2>
      <small>Taxa de poupança</small><strong>{pct(data.rate)}</strong>
      <p>{data.rate===null?'Sem receita para calcular a taxa.':'Receitas menos despesas, em relação à receita.'}</p>
      <small>{annual?'Variação frente aos 12 meses anteriores':'Variação frente ao mês anterior'}</small>
      <div>Receitas <b>{delta(data.incomeChange)}</b></div>
      <div>Despesas <b>{delta(data.expenseChange)}</b></div>
      <button onClick={open}>Orçamentos e metas <FiArrowRight/></button>
    </section>
    {!!data.plans.length&&<section className="panel planPreview">
      <h2>Planejamento em destaque{annual?' · mês final e metas atuais':''}</h2>
      {budgets.slice(0,2).concat(goals.slice(0,1)).map(p=><Progress key={p.id} item={p}/>)}
      <button onClick={open}>Ver planejamento completo <FiArrowRight/></button>
    </section>}
  </div>;
}

export default function Planning({annual=false,month,categories,busy,setBusy,open}:Props){
  const [data,setData]=useState<Data>();
  const [revision,reload]=useState(0);
  const [error,fail]=useState('');
  useEffect(()=>{
    const controller=new AbortController();
    api<Data>('/planning?month='+month+(annual?'&annual=true':''),{signal:controller.signal}).then(d=>{
      if(!controller.signal.aborted&&d.history?.length===(annual?12:6))setData(d);
    }).catch(e=>{if(!controller.signal.aborted)fail(e.message);});
    return ()=>controller.abort();
  },[month,revision,annual]);

  if(!data||error)return <p role="status">{error||'Carregando planejamento…'} {error&&<button onClick={()=>{fail('');reload(n=>n+1);}}>Tentar novamente</button>}</p>;
  if(open)return <Trends data={data} open={open}/>;
  return <div className="planning planningSections">
    {(['budget','goal'] as const).map(kind=><PlanSection key={kind} kind={kind} data={data}
      month={month} categories={categories} busy={busy} setBusy={setBusy} refresh={()=>reload(n=>n+1)}/>)}
  </div>;
}

function PlanSection({kind,data,month,categories,busy,setBusy,refresh}:Props & {
  kind:Kind;data:Data;refresh:()=>void;
}){
  const goal=kind==='goal';
  const [editing,edit]=useState<Plan>();
  const [error,fail]=useState('');
  const [formVersion,reset]=useState(0);
  function start(p?:Plan){
    edit(p);fail('');
    document.getElementById('planningForm-'+kind)?.scrollIntoView?.({block:'nearest'});
  }
  async function save(request:RequestInit,id=''){
    setBusy(true);fail('');
    try{
      await api('/planning'+id,request);
      edit(undefined);reset(n=>n+1);refresh();
    }catch(e){fail((e as Error).message);}
    finally{setBusy(false);}
  }
  function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const fields=Object.fromEntries(new FormData(e.currentTarget));
    void save(jsonRequest(editing?'PUT':'POST',{period:month,...fields,kind,version:editing?.version}),
      editing?'/'+editing.id:'');
  }
  const items=data.plans.filter(p=>p.kind===kind).sort((a,b)=>goal?0:b.percent-a.percent);
  return <section aria-labelledby={'section-'+kind}>
    <h2 id={'section-'+kind}>{goal?'Metas financeiras' :'Orçamentos'}</h2>
    <div className="planGrid">
      <section className="panel" id={'planningForm-'+kind}>
        <h3>{editing?'Editar':goal?'Nova':'Novo'} {goal?'meta':'orçamento'}</h3>
        <p>{goal?'Atualize o valor guardado manualmente. As metas são atuais e não alteram o saldo das contas.':'Defina um limite por categoria para '+period(month)+'. Os gastos vêm dos lançamentos do mês.'}</p>
        <form className="authForm" key={editing?.id||formVersion} onSubmit={submit}>
          {goal?<label>Nome da meta<input name="label" required maxLength={80} defaultValue={editing?.label} placeholder="Ex. Viagem"/></label>:
          <label>Categoria de despesa<select name="label" required defaultValue={editing?.label||''}>
            <option value="">Selecione</option>
            {Object.keys(categories).filter(c=>categories[c]==='Despesa').sort((a,b)=>a.localeCompare(b,'pt-BR')).map(c=><option key={c}>{c}</option>)}
          </select></label>}
          <label>{goal?'Valor da meta':'Limite mensal'} (R$)<input required name="target" inputMode="decimal" placeholder="1.000,00" defaultValue={editing?value(editing.target):''}/></label>
          {goal&&<>
            <label>Já guardado (R$)<input required name="saved" inputMode="decimal" defaultValue={value(editing?.saved??0)}/></label>
            <label>Prazo<input required type="month" name="period" defaultValue={editing?.period||month}/></label>
          </>}
          {error&&<p role="alert">{error}</p>}
          <button className="primary" disabled={busy}>{editing?'Salvar alterações':goal?'Criar meta':'Salvar orçamento'}</button>
          {editing&&<button type="button" disabled={busy} onClick={()=>start()}>Cancelar</button>}
        </form>
      </section>
      <section className="panel"><h3>{goal?'Minhas metas':'Limites de '+period(month)}</h3>
        <p>{goal?'A parcela sugerida inclui o mês atual e o mês do prazo.':'O indicador muda de cor a partir de 80% do limite.'}</p>
        {!items.length&&<p>{goal?'Nenhuma meta cadastrada.':'Nenhum limite definido neste mês.'}</p>}
        {items.map(p=><article key={p.id}>
          <Progress item={p}/>
          <div className="planActions">
            <button disabled={busy} onClick={()=>start(p)}><FiEdit2/> {goal?'Atualizar meta':'Editar'}</button>
            <button disabled={busy} onClick={()=>{if(window.confirm('Excluir '+p.label+' do planejamento?'))void save({method:'DELETE'},'/'+p.id+'?version='+p.version);}}><FiTrash2/> Excluir</button>
          </div>
        </article>)}
      </section>
    </div>
  </section>;
}
