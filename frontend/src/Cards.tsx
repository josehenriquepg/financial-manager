import { FormEvent,useEffect,useState } from 'react';
import { FiCreditCard, FiPlus } from 'react-icons/fi';
import { api,money } from './ledger';
import { jsonRequest } from './finance';
import { BankProps,AccountSelect } from './Accounts';

type Card={id:number;name:string;color:string;limit:number;closing:number;due:number};
type Item={id:number;chargeId:number;description:string;category:string;date:string;due:string;number:number;
  parts:number;cents:number;paid:number;refunded:boolean;recurring:boolean;active:boolean};
type Bill={due:string;closing:string;total:number;paid:number;open:number;status:string;items:Item[]};
type Panel={card:Card;used:number;available:number;invoices:Bill[];overdue:Bill[]};
type Mode='card'|'purchase'|'pay'|'refund';
const br=(date:string)=>date.split('-').reverse().join('/');

export default function Cards({banks,today,busy,setBusy,refresh,month,categories}:BankProps&{
  month:string;categories:Record<string,string>
}){
  const [cards,setCards]=useState<Panel[]>([]);
  const [index,choose]=useState(0);
  const [due,selectDue]=useState('');
  const [mode,show]=useState<Mode>();
  const [item,setItem]=useState<Item>();
  const [message,notify]=useState('');
  const [recurring,repeat]=useState(false);
  const [version,update]=useState(0);
  const [loaded,ready]=useState(false);
  const panel=cards[index];
  const card=panel?.card;
  const bills=panel?[...panel.overdue,...panel.invoices]:[];
  const bill=bills.find(b=>b.due===due)||panel?.invoices[0];
  const firstOpen=panel?.invoices.find(b=>b.closing>today);

  useEffect(()=>{
    const ctrl=new AbortController();
    api<Panel[]>('/cards?month='+month,{signal:ctrl.signal}).then(list=>{
      if(!ctrl.signal.aborted){setCards(list);ready(true);}
    }).catch(()=>{if(!ctrl.signal.aborted)notify('Falha ao consultar cartões.');});
    return ()=>ctrl.abort();
  },[month,version]);

  function open(next?:Mode,target?:Item){
    show(next);setItem(target);notify('');repeat(false);
  }

  async function send(path:string,data:unknown){
    if(busy)return;
    setBusy(true);
    try{
      await api('/cards'+path,jsonRequest('POST',data));
      if(!path){choose(cards.length);selectDue('');}
      open();notify('Alteração registrada.');update(n=>n+1);refresh();
    }catch(e){notify(e instanceof Error?e.message:'Falha ao salvar.');}
    finally{setBusy(false);}
  }

  function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const data=Object.fromEntries(new FormData(e.currentTarget));
    if(mode==='card') send('',data);
    if(mode==='purchase') send('/'+card.id+'/charges',{...data,recurring});
    if(mode==='refund') send('/'+card.id+'/items/'+item?.id+'/refund',data);
    if(mode==='pay') send('/'+card.id+'/payments',{...data,month:bill.due.slice(0,7)});
  }

  return <div className="bankArea">
    <div className="bankLine">
      <small>Compras comprometem o limite. Pagamentos entram nas despesas da conta.</small>
      <button disabled={busy||!loaded} className="primary" onClick={()=>open('card')}><FiPlus/>Novo cartão</button>
    </div>
    {cards.length>0&&<div className="cardPicker">{cards.map((p,n)=><button key={p.card.id} disabled={busy}
      aria-pressed={n===index} onClick={()=>{choose(n);selectDue('');open();}}>
      <FiCreditCard color={p.card.color}/>{p.card.name}</button>)}</div>}
    {!cards.length&&loaded&&!mode&&<div className="panel empty"><i><FiCreditCard/></i><strong>Nenhum cartão cadastrado</strong>
      Informe apenas um apelido, o limite e os dias da fatura. Não use número do cartão ou código de segurança.</div>}
    {card&&<div className="cards">
      <article className="balance"><span><FiCreditCard/>{card.name}</span><b>{money(panel.available)}</b>
        <small>Disponível de {money(card.limit)}</small></article>
      <article><span>Limite utilizado</span><b>{money(panel.used)}</b><progress max={card.limit} value={panel.used}/></article>
      <article><span>Fecha dia {card.closing} · Vence dia {card.due}</span>
        <button disabled={busy} className="primary" onClick={()=>open('purchase')}><FiPlus/>Nova compra</button></article>
    </div>}
    {mode&&<section className="panel">
      <h2>{mode==='card'?'Cadastrar cartão':mode==='purchase'?'Nova compra':mode==='pay'?'Pagar fatura de '+br(bill.due):'Estornar '+item?.description}</h2>
      <form className="bankForm" onSubmit={submit} key={mode+':'+bill?.due}>
        {mode==='card'?<>
          <label>Apelido do cartão<input name="name" required maxLength={70} placeholder="Ex. Cartão pessoal"/></label>
          <label>Limite (R$)<input name="limit" inputMode="decimal" required/></label>
          <label>Dia de fechamento<input name="closing" type="number" min={1} max={31} required/></label>
          <label>Dia de vencimento<input name="due" type="number" min={1} max={31} required/></label>
          <label>Cor<input name="color" type="color" defaultValue="#146954"/></label>
        </>:mode==='purchase'?<>
          <label>Descrição da compra<input name="description" required maxLength={100}/></label>
          <label>Categoria da compra<select name="category" required defaultValue=""><option value="" disabled>Selecione</option>
            {Object.keys(categories).filter(k=>categories[k]==='Despesa').sort((a,b)=>a.localeCompare(b,'pt-BR')).map(k=><option key={k}>{k}</option>)}
          </select></label>
          <label>Data da compra<input type="date" name="date" required defaultValue={today} max={today}/></label>
          <label>Modalidade<select value={recurring?'monthly':'once'} onChange={e=>repeat(e.target.value==='monthly')}>
            <option value="once">À vista ou parcelada</option><option value="monthly">Recorrente mensal</option></select></label>
          <label>{recurring?'Valor mensal (R$)':'Total da compra (R$)'}<input name="value" inputMode="decimal" required/></label>
          <label>{recurring?'Quantidade de meses':'Parcelas'}<input key={String(recurring)} name="parts" type="number" min={1} max={120} defaultValue={recurring?12:1} required/></label>
        </>:<>
          <AccountSelect accounts={banks.accounts} balances label={mode==='pay'?'Debitar de':'Devolver pagamento para'}/>
          {mode==='pay'?<label>Pagamento hoje (R$)<input name="value" inputMode="decimal" required defaultValue={(bill.open/100).toFixed(2).replace('.',',')}/></label>
          :<small>Apenas esta parcela será cancelada. Reembolso de {money(item?.paid||0)}.</small>}
        </>}
        <button disabled={busy} className="primary">{mode==='pay'?'Confirmar pagamento':mode==='refund'?'Confirmar estorno':'Salvar'}</button>
        <button type="button" onClick={()=>open()}>Cancelar</button>
      </form>
      {mode==='purchase'&&<small>Compras no dia do fechamento passam à próxima fatura. Em recorrências, o limite é utilizado conforme cada mês chega.</small>}
    </section>}
    {message&&<p role="status">{message}</p>}
    {bill&&<>
      <section className="panel">
        <h2>Próximas 12 faturas</h2>
        <div className="invoices">{bills.map(b=><button key={b.due} disabled={busy} aria-pressed={bill.due===b.due}
          onClick={()=>{selectDue(b.due);open();}}>
          <small>{br(b.due)}</small><strong>{money(b.open)}</strong><small className={b.status==='Vencida'?'out':''}>{b.status}</small>
        </button>)}</div>
        <div className="bankLine"><div><h2>Fatura de {br(bill.due)}</h2><small>Fechamento em {br(bill.closing)}</small></div>
          <button disabled={busy||!bill.open} className="primary" onClick={()=>open('pay')}>Pagar fatura</button></div>
        <p>Total {money(bill.total)} · Pago {money(bill.paid)} · Em aberto {money(bill.open)}</p>
        {!bill.items.length&&<small>Sem compras nesta fatura.</small>}
        {bill.items.map(i=><div key={i.id} className="billRow">
          <div><strong>{i.description} · {i.number}/{i.parts}</strong>
            <small>{br(i.date)} · {i.category} {i.recurring?'· Mensal':''}</small>
            <small>{i.refunded?'Estornada':i.date>today?'Prevista':'Pago '+money(i.paid)}</small>
          </div>
          <strong>{money(i.cents)}</strong>
          {!i.refunded&&<div className="bankLine">
            {!i.recurring&&!i.paid&&firstOpen&&i.due>firstOpen.due&&<button disabled={busy} onClick={()=>{
              if(window.confirm('Antecipar para a próxima fatura aberta?'))send('/'+card.id+'/items/'+i.id+'/advance',{});
            }}>Antecipar</button>}
            {i.recurring&&i.active&&<button disabled={busy} onClick={()=>{
              if(window.confirm('Cancelar as cobranças futuras desta recorrência?'))send('/'+card.id+'/charges/'+i.chargeId+'/stop',{});
            }}>Parar recorrência</button>}
            <button disabled={busy} onClick={()=>open('refund',i)}>Estornar</button>
          </div>}
        </div>)}
      </section>
    </>}
  </div>;
}
