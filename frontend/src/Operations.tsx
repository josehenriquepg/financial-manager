import { FormEvent, useEffect, useState } from 'react';
import { FiDownload, FiRepeat, FiUpload } from 'react-icons/fi';
import { AccountSelect, BankProps } from './Accounts';
import { api, money } from './ledger';
import { jsonRequest } from './finance';
import { statementPayload, parseStatement, picPayRow, PicPayMovement, StatementRow } from './statement';
import './operations.css';

type Props=BankProps & {categories:Record<string,string>};
type Rule={id:string;start:string;end:string|null;next:string|null;description:string;category:string;
  cents:number;accountId:number;frequency:keyof typeof frequencies};
const frequencies={ONCE:'Uma vez',WEEKLY:'Semanal',MONTHLY:'Mensal',YEARLY:'Anual'};
const dateLabel=(s:string)=>s.split('-').reverse().join('/');
const message=(e:unknown)=>e instanceof Error?e.message:'Não foi possível concluir.';
function options(categories:Props['categories'],type:string,day:string){
  return Object.keys(categories).filter(c=>categories[c]===type&&(c!=='13º salário'||['01','12'].includes(day.slice(5,7))))
    .sort((a,b)=>a.localeCompare(b,'pt-BR')).map(c=><option key={c}>{c}</option>);
}

export function Schedules({categories,banks,today,busy,setBusy,refresh}:Props){
  const [rules,setRules]=useState<Rule[]>([]);
  const [notice,say]=useState('');
  const [revision,reload]=useState(0);
  const [day,start]=useState(today);
  const [frequency,choose]=useState('MONTHLY');
  useEffect(()=>{
    const controller=new AbortController();
    api<Rule[]>('/schedules',{signal:controller.signal}).then(setRules)
      .catch(e=>{if(!controller.signal.aborted)say(message(e));});
    return ()=>controller.abort();
  },[revision]);
  async function change(form?:HTMLFormElement,id?:string){
    setBusy(true);say('');
    try{
      if(form){
        const data=new FormData(form);
        await api('/schedules',jsonRequest('POST',{...Object.fromEntries(data),accountId:Number(data.get('accountId'))}));
        start(today);choose('MONTHLY');form.reset();
      }else await api('/schedules/'+id,{method:'DELETE'});
      say(form?'Agendamento salvo.':'Regra removida. Lançamentos anteriores preservados.');
      reload(n=>n+1);refresh();
    }catch(e){say(message(e));}finally{setBusy(false);}
  }
  return <div className="ops planGrid">
    <section className="panel"><h2>Novo agendamento</h2>
      <p>O sistema registra a receita ou despesa na data escolhida. Nenhum pagamento é enviado ao banco.</p>
      <form className="authForm" onSubmit={e=>{e.preventDefault();void change(e.currentTarget);}}>
        <AccountSelect accounts={banks.accounts}/>
        <label>Descrição<input required name="description" maxLength={120} placeholder="Ex. Aluguel"/></label>
        <label>Valor (R$)<input name="value" inputMode="decimal" required placeholder="0,00"/></label>
        <label>Primeira data<input type="date" name="start" min={today} required value={day} onChange={e=>start(e.target.value)}/></label>
        <label>Categoria<select name="category" required defaultValue="">
          <option value="">Selecione</option>
          {['Receita','Despesa'].map(t=><optgroup key={t} label={t}>{options(categories,t,day)}</optgroup>)}
        </select></label>
        <label>Frequência<select name="frequency" value={frequency} onChange={e=>choose(e.target.value)}>
          {Object.entries(frequencies).map(([k,v])=><option key={k} value={k}>{v}</option>)}
        </select></label>
        {frequency!=='ONCE'&&<label>Até (opcional)<input type="date" name="end" min={day}/></label>}
        <button className="primary" disabled={busy}><FiRepeat/> Agendar</button>
      </form>
      <p role="status">{notice}</p>
    </section>
    <section className="panel"><h2>Agenda da carteira</h2>
      <p>Se o sistema estiver desligado, ele registra as datas pendentes ao voltar.</p>
      {!rules.length&&<p>Nenhum agendamento.</p>}
      {rules.map(r=><article key={r.id}>
        <div><strong>{r.description}</strong><strong className={categories[r.category]==='Receita'?'in':'out'}>{money(r.cents)}</strong></div>
        <p>{r.category} · {banks.accounts.find(a=>a.id===r.accountId)?.name} · {frequencies[r.frequency]}</p>
        <small>{r.next?'Próximo em '+dateLabel(r.next):'Concluído'}{r.end?' · Até '+dateLabel(r.end):''}</small>
        <button disabled={busy} onClick={()=>{if(window.confirm('Remover esta regra e manter os lançamentos já feitos?'))void change(undefined,r.id);}}>
          {r.next?'Cancelar agendamento':'Remover da lista'}
        </button>
      </article>)}
    </section>
  </div>;
}

type Review={rows:{index:number;cents:number;duplicate:boolean}[];imported:number};
type Line=StatementRow & {checked:boolean;duplicate:boolean;cents:number};
export function Statements({categories,banks,busy,setBusy,refresh}:Props){
  const [items,list]=useState<Line[]>([]);
  const [accountId,account]=useState(0);
  const [notice,say]=useState('');
  const selected=items.filter(i=>i.checked&&!i.duplicate);
  function update(index:number,change:Partial<Line>){
    list(rows=>rows.map((r,i)=>i===index?{...r,...change}:r));
  }
  async function preview(e:FormEvent<HTMLFormElement>){
    e.preventDefault();list([]);say('');setBusy(true);
    try{
      const fields=new FormData(e.currentTarget);
      const id=Number(fields.get('accountId'));
      const file=fields.get('file') as File;
      if(file.size>4*1024*1024)throw new Error('Arquivo maior que 4 MiB.');

      let rows:StatementRow[];
      if(/\.pdf$/i.test(file.name)||file.type==='application/pdf'){
        const movements=await api<PicPayMovement[]>('/statements/picpay',{
          method:'POST',headers:{'Content-Type':'application/pdf'},body:file
        });
        rows=movements.map(picPayRow);
      }else{
        const bytes=await file.arrayBuffer();
        let text:string;
        try{text=new TextDecoder('utf-8',{fatal:true}).decode(bytes);}
        catch{text=new TextDecoder('windows-1252').decode(bytes);}
        rows=parseStatement(text);
      }
      const result=await api<Review>('/statements/preview',jsonRequest('POST',statementPayload(id,rows)));
      account(id);
      list(result.rows.map(r=>({...rows[r.index],...r,checked:!r.duplicate&&!rows[r.index].internal})));
    }catch(e){say(message(e));}finally{setBusy(false);}
  }
  async function commit(){
    setBusy(true);say('');
    try{
      const payload=statementPayload(accountId,selected);
      const result=await api<Review>('/statements/import',jsonRequest('POST',payload));
      list([]);refresh();
      say('Importados: '+result.imported+'. Duplicados na confirmação: '+(payload.rows.length-result.imported)+'.');
    }catch(e){say(message(e));}finally{setBusy(false);}
  }
  return <div className="ops">
    <section className="panel"><h2>Extrato bancário</h2>
      <p>PicPay: envie o CSV original ou o PDF com texto. Também aceitamos OFX e CSV com Data, Descrição e Valor. Use valores negativos para despesas. Até 1.000 linhas e 4 MiB.</p>
      <form className="opsFields" onChange={()=>{list([]);say('');}} onSubmit={preview}>
        <AccountSelect accounts={banks.accounts}/>
        <label>Arquivo<input required type="file" name="file" accept=".csv,.ofx,.pdf"/></label>
        <button className="primary" disabled={busy}><FiUpload/> Revisar extrato</button>
      </form>
      <p role="status">{notice}</p>
    </section>
    {!!items.length&&<section className="panel">
      <h2>Revisão · {banks.accounts.find(a=>a.id===accountId)?.name}</h2>
      <p>{items.length} movimentos · {items.filter(r=>r.duplicate).length} duplicados · {items.filter(r=>r.internal).length} do cofrinho (desmarcados por padrão).</p>
      <p>Confira as categorias e desmarque transferências entre contas próprias. Duplicados são ignorados. Sem ID bancário, movimentos idênticos no mesmo dia contam uma vez.</p>
      <button disabled={busy} onClick={()=>list(items.map(r=>({...r,checked:!r.duplicate&&!r.internal&&!selected.length})))}>{selected.length?'Desmarcar todos':'Selecionar exceto cofrinho'}</button>
      <div className="opsRows">{items.map((r,i)=><div key={i}>
        <label><input type="checkbox" disabled={busy||r.duplicate} checked={r.checked} onChange={e=>update(i,{checked:e.target.checked})}/>
          <span>{r.description}<small>{dateLabel(r.date)}{r.internal?' · Cofrinho':''}</small></span></label>
        <strong className={r.value.startsWith('-')?'out':'in'}>{r.value.startsWith('-')?'−':'+'} {money(r.cents)}</strong>
        {r.duplicate?<small>Duplicado</small>:<select disabled={busy} aria-label={'Categoria da linha '+(i+1)} value={r.category} onChange={e=>update(i,{category:e.target.value})}>
          {options(categories,r.value.startsWith('-')?'Despesa':'Receita',r.date)}</select>}
      </div>)}</div>
      <button className="primary" disabled={busy||!selected.length} onClick={commit}>Importar selecionados ({selected.length})</button>
    </section>}
  </div>;
}

type Counts={entries:number;accounts:number;schedules:number};
export function Security({busy,setBusy,today}:BankProps){
  const [restore,mode]=useState(false);
  const [counts,show]=useState<Counts>();
  const [notice,say]=useState('');
  async function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const form=e.currentTarget;
    const fields=new FormData(form);
    const password=fields.get('password'),key=fields.get('key');
    setBusy(true);say('');
    try{
      if(!restore){
        if(key!==fields.get('repeat'))throw new Error('As frases não coincidem.');
        const result=await api<{file:string}>('/backup/export',jsonRequest('POST',{password,key}));
        const url=URL.createObjectURL(new Blob([result.file],{type:'application/octet-stream'}));
        const a=document.createElement('a');
        a.href=url;a.download='meu-financeiro-'+today+'.mfb';a.click();
        setTimeout(()=>URL.revokeObjectURL(url),30000);
        say('Backup gerado. Confira o arquivo nos downloads.');form.reset();
      }else{
        const backup=fields.get('file') as File;
        if(backup.size>34*1024*1024)throw new Error('Arquivo acima do tamanho aceito.');
        const file=await backup.text();
        if(!counts){
          show(await api<Counts>('/backup/preview',jsonRequest('POST',{password,key,file})));
        }else{
          await api('/backup/restore',jsonRequest('POST',{password,key,file,confirm:fields.get('confirm')}));
          window.location.reload();
        }
      }
    }catch(e){say(message(e));}finally{setBusy(false);}
  }
  return <div className="ops">
    <div className="planSwitch">{[false,true].map(v=><button key={String(v)} disabled={busy} aria-pressed={restore===v}
      onClick={()=>{mode(v);show(undefined);say('');}}>{v?'Restaurar':'Criar backup'}</button>)}</div>
    <div className="planGrid">
      <section className="panel">
        <h2>{restore?'Restaurar carteira':'Backup criptografado'}</h2>
        <p>Use a senha de acesso para confirmar sua identidade e uma frase separada para proteger o arquivo.</p>
        <form key={String(restore)} className="authForm" onSubmit={submit}
          onChange={e=>{if((e.target as HTMLInputElement).name!=='confirm')show(undefined);say('');}}>
          {restore&&<label>Arquivo .mfb<input required name="file" type="file" accept=".mfb"/></label>}
          <label>Senha de acesso<input name="password" type="password" required autoComplete="current-password"/></label>
          <label>Frase do backup<input name="key" type="password" minLength={12} maxLength={128} required placeholder="Mínimo de 12 caracteres" autoComplete="new-password"/></label>
          {!restore&&<label>Repita a frase<input name="repeat" type="password" required autoComplete="new-password"/></label>}
          {counts&&<div role="alert">
            <strong>{counts.accounts} conta(s) · {counts.entries} lançamento(s) · {counts.schedules} agendamento(s)</strong>
            <p>Isso substitui todos os dados financeiros desta carteira. Salve um backup atual antes de continuar.</p>
            <label>Digite RESTAURAR para confirmar<input name="confirm" required pattern="RESTAURAR" autoComplete="off"/></label>
          </div>}
          <button disabled={busy} className="primary">{restore?(counts?'Substituir minha carteira':'Conferir arquivo'):<><FiDownload/> Baixar backup</>}</button>
        </form>
        <p role="status">{notice}</p>
      </section>
      <section className="panel"><h2>O que fica protegido</h2>
        <p>O arquivo inclui lançamentos, contas, cartões, cofrinho, investimentos, análises, metas e agendamentos da sua carteira. Senhas e cadastros de usuários ficam de fora.</p>
        <p>A restauração exige o mesmo e-mail e a frase original. Guarde a frase em lugar seguro. Não é possível recuperá-la pelo sistema.</p>
        <p>As regras vencidas voltam a ser processadas após a restauração. Dados financeiros criados depois do backup serão perdidos.</p>
      </section>
    </div>
  </div>;
}


