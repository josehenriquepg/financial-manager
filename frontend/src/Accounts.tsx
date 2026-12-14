import { FormEvent,useState } from 'react';
import { FiPlus, FiRepeat } from 'react-icons/fi';
import { api,money } from './ledger';
import { jsonRequest } from './finance';

export type Account={id:number;name:string;bank:string;kind:string;color:string;balance:number;available:number};
export type Banks={accounts:Account[];total:number;changes:{accountId:number;date:string;description:string;cents:number}[]};
export type BankProps={banks:Banks;today:string;busy:boolean;setBusy:(value:boolean)=>void;refresh:()=>void};

export function AccountSelect({accounts,name='accountId',label='Conta',initial,balances=false}:{
  accounts:Account[];name?:string;label?:string;initial?:number;balances?:boolean
}){
  return <label>{label}<select name={name} defaultValue={initial??0} required>
    {accounts.map(a=><option key={a.id} value={a.id}>{a.name} · {a.bank}{balances?' · '+money(a.available):''}</option>)}
  </select></label>;
}

export function Accounts({banks,today,busy,setBusy,refresh}:BankProps){
  const [mode,show]=useState<'new'|'edit'|'transfer'|'reconcile'>();
  const [selected,select]=useState<Account>();
  const [message,notify]=useState('');
  const {accounts,changes,total}=banks;
  function open(m:typeof mode,a?:Account){show(m);select(a);notify('');}
  async function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const values=Object.fromEntries(new FormData(e.currentTarget));
    const url=mode==='new'?'':mode==='transfer'?'/transfer':'/'+selected?.id+(mode==='reconcile'?'/reconcile':'');
    setBusy(true);
    try{
      await api('/accounts'+url,jsonRequest(mode==='edit'?'PUT':'POST',values));
      open(undefined);notify('Alteração salva.');refresh();
    }catch(e){notify(e instanceof Error?e.message:'Falha ao salvar.');}
    finally{setBusy(false);}
  }
  return <div className="bankArea">
    <div className="bankLine">
      <div><small>Saldo consolidado no fim do mês</small><strong className="bigMoney">{money(total)}</strong></div>
      <button disabled={busy||accounts.length<2} onClick={()=>open('transfer')}><FiRepeat/>Transferir</button>
      <button className="primary" disabled={busy} onClick={()=>open('new')}><FiPlus/>Nova conta</button>
    </div>
    {mode && <section className="panel">
      <h2>{mode==='transfer'?'Transferir entre contas':mode==='reconcile'?'Conciliar · '+selected?.name:mode==='edit'?'Editar conta':'Nova conta'}</h2>
      <form className="bankForm" key={mode+selected?.id} onSubmit={submit}>
        {mode==='transfer'?<>
          <AccountSelect accounts={accounts} name="from" label="Origem" balances/>
          <AccountSelect accounts={accounts} name="to" initial={accounts[1]?.id} label="Destino"/>
          <label>Valor (R$)<input name="value" inputMode="decimal" required/></label>
        </>:mode==='reconcile'?<>
          <small>O ajuste será registrado hoje, sem alterar receitas ou despesas. Saldo atual {money(selected!.available)}.</small>
          <label>Saldo do extrato hoje (R$)<input name="value" inputMode="decimal" required/></label>
        </>:<>
          <label>Nome da conta<input name="name" required maxLength={70} defaultValue={selected?.name}/></label>
          <label>Banco ou instituição<input name="bank" required maxLength={70} defaultValue={selected?.bank}/></label>
          <label>Tipo<select name="kind" defaultValue={selected?.kind}>
            {['Corrente','Poupança','Digital','Carteira'].map(t=><option key={t}>{t}</option>)}
          </select></label>
          <label>Cor<input type="color" name="color" defaultValue={selected?.color||'#146954'}/></label>
          {mode==='new'&&<>
            <label>Saldo inicial (R$)<input name="initial" inputMode="decimal" required defaultValue="0,00"/></label>
            <label>Data do saldo<input type="date" name="date" defaultValue={today} max={today} required/></label>
          </>}
        </>}
        <button className="primary" disabled={busy}>{mode==='transfer'?'Transferir hoje':'Salvar'}</button>
        <button type="button" onClick={()=>open(undefined)}>Cancelar</button>
      </form>
    </section>}
    {message&&<p role="status">{message}</p>}
    <div className="accountGrid">{accounts.map(a=><article key={a.id} style={{borderTop:'4px solid '+a.color}}>
      <small>{a.bank} · {a.kind}</small><h2>{a.name}</h2><b>{money(a.balance)}</b>
      <small>Hoje {money(a.available)}</small>
      <div className="bankLine">
        <button disabled={busy} onClick={()=>open('edit',a)}>Editar</button>
        <button disabled={busy} onClick={()=>open('reconcile',a)}>Conciliar</button>
      </div>
    </article>)}</div>
    <section className="panel"><h2>Transferências e ajustes</h2>
      {!changes.length&&<p>Sem movimentações internas neste mês.</p>}
      {changes.map((m,n)=><div key={n} className="row">
        <div><strong>{m.description}</strong><small>{m.date.split('-').reverse().join('/')} · {accounts.find(a=>a.id===m.accountId)?.name}</small></div>
        <strong className={m.cents<0?'out':'in'}>{money(m.cents)}</strong>
      </div>)}
    </section>
  </div>;
}
