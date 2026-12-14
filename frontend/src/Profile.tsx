import { FormEvent, useEffect, useState } from 'react';
import { FiKey, FiTrash2 } from 'react-icons/fi';
import { api } from './ledger';
import { jsonRequest } from './finance';
import type { User } from './Login';

type Props={user:User;onUser?:(user:User)=>void;busy:boolean;setBusy:(value:boolean)=>void};
type State={configurada:boolean};

export default function Profile({user,onUser,busy,setBusy}:Props){
  const [status,update]=useState<State>();
  const [notice,say]=useState('');
  const [nameNotice,report]=useState('');
  const [attempt,retry]=useState(0);
  useEffect(()=>{
    const controller=new AbortController();
    api<State>('/me/gemini',{signal:controller.signal}).then(update).catch(()=>{
      if(!controller.signal.aborted)say('Não foi possível consultar a configuração.');
    });
    return ()=>controller.abort();
  },[attempt]);

  async function rename(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const nome=new FormData(e.currentTarget).get('nome');
    setBusy(true);report('');
    try{
      const saved=await api<User>('/me',jsonRequest('PUT',{nome}));
      onUser?.(saved);report('Nome atualizado.');
    }catch(e){report(e instanceof Error?e.message:'Não foi possível atualizar o nome.');}
    finally{setBusy(false);}
  }

  async function change(form?:HTMLFormElement){
    if(!form&&!window.confirm('Remover a chave do Gemini desta conta? Os relatórios salvos serão mantidos.'))return;
    setBusy(true);say('');
    try{
      const request=form?jsonRequest('PUT',{chave:new FormData(form).get('chave')}):{method:'DELETE'};
      update(await api<State>('/me/gemini',request));
      say(form?'Chave salva. Ela será verificada pelo Gemini na próxima consulta externa.':'Chave removida desta conta.');
    }catch{say('Não foi possível concluir. Confira a chave e a conexão com o servidor.');}
    finally{form?.reset();setBusy(false);}
  }

  return <div className="overview myAccount">
    <section className="panel">
      <h2>Perfil</h2>
      <form className="authForm" onSubmit={rename}>
        <label>Nome de exibição<input name="nome" required maxLength={80} defaultValue={user.nome}/></label>
        <label>E-mail de acesso<input type="email" readOnly value={user.email}/></label>
        <small>Este e-mail também identifica seus backups.</small>
        <button className="primary" disabled={busy}>Salvar nome</button>
      </form>
      {nameNotice&&<p role="status">{nameNotice}</p>}
    </section>
    <section className="panel">
      <h2>Gemini</h2>
      <strong className="keyState"><FiKey/>{status?(status.configurada?'Chave configurada':'Sem chave configurada'):'Consultando configuração'}</strong>
      <p>Opcional para a análise financeira. O diagnóstico local funciona sem chave.</p>
      <form className="authForm" onSubmit={e=>{e.preventDefault();void change(e.currentTarget);}}>
        <label>{status?.configurada?'Nova chave do Gemini':'Chave do Gemini'}
          <input type="password" autoComplete="off" spellCheck={false} name="chave" required minLength={20}
            maxLength={256} placeholder="Cole a chave do Google AI Studio" disabled={busy||!status}/>
        </label>
        <small>A chave fica criptografada e não aparece novamente. O uso da API pode gerar cobrança.</small>
        <a href="https://aistudio.google.com/apikey" target="_blank" rel="noreferrer">Obter chave no Google AI Studio</a>
        <button className="primary" disabled={busy||!status}>{status?.configurada?'Substituir chave':'Salvar chave'}</button>
        {status?.configurada&&<button className="removeKey" type="button" disabled={busy} onClick={()=>change()}><FiTrash2/> Remover chave</button>}
      </form>
      {notice&&<p role="status">{notice}</p>}
      {!status&&notice&&<button onClick={()=>{say('');retry(n=>n+1);}}>Tentar novamente</button>}
    </section>
  </div>;
}
