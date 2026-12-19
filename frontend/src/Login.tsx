import { FormEvent, useEffect, useState } from 'react';
import { BsWallet2 } from 'react-icons/bs';
import { FiLock, FiLogIn } from 'react-icons/fi';
import App from './App';
import { api,setCurrentUser } from './ledger';
import { jsonRequest } from './finance';

export type User = {id:number;nome:string;email:string};
type Session = {usuario:User|null;primeiro:boolean};

function Fields({create}:{create:boolean}){
  return <>
    {create && <label>Nome<input required name="nome" autoComplete="name" maxLength={80}/></label>}
    <label>E-mail<input type="email" required name="email" autoComplete="username" maxLength={180}/></label>
    <label>Senha<input type="password" required name="senha" autoComplete={create?'new-password':'current-password'}
      minLength={10} maxLength={128} placeholder={create?'Mínimo de 10 caracteres':''}/></label>
    {create && <label>Confirmar senha<input type="password" name="confirm" required autoComplete="new-password"/></label>}
  </>;
}

function credentials(form:HTMLFormElement){
  const {confirm,...data}=Object.fromEntries(new FormData(form));
  if(confirm!==undefined && data.senha!==confirm) throw new Error('As senhas precisam ser iguais.');
  return data;
}

export default function Login(){
  const [session,setSession]=useState<Session>();
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  function update(s:Session){
    setCurrentUser(s.usuario?.id);
    setSession(s);
  }
  useEffect(()=>{
    let active=true;
    api<Session>('/auth/session',{}).then(s=>{if(active) update(s);})
      .catch(()=>{if(active)setError('Servidor indisponível. Reinicie o sistema e recarregue a página.');});
    const expired=()=>{update({usuario:null,primeiro:false});setError('Sessão encerrada. Entre novamente.');};
    window.addEventListener('finance:expired',expired);
    return ()=>{ active=false;window.removeEventListener('finance:expired',expired); };
  },[]);
  async function submit(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    setBusy(true);setError('');
    try{
      const data=credentials(e.currentTarget);
      if(session?.primeiro){
        await api('/auth/users',jsonRequest('POST',data));
        update({usuario:null,primeiro:false});
      }
      const user=await api<User>('/auth/login',jsonRequest('POST',{email:data.email,senha:data.senha}));
      update({usuario:user,primeiro:false});
    }catch(e){setError(e instanceof Error?e.message:'Não foi possível entrar.');}
    finally{setBusy(false);}
  }
  async function logout(){
    try{
      await api('/auth/logout',{method:'POST'});
      update({usuario:null,primeiro:false});setError('');
    }catch{window.alert('Não foi possível sair. Confira a conexão.');}
  }
  if(session?.usuario) return <App user={session.usuario} logout={logout} onUser={usuario=>update({usuario,primeiro:false})}/>;
  return <div className="authPage">
    <section className="authBox">
      <strong className="logo"><i><BsWallet2/></i>Meu Financeiro</strong>
      <h1>{session?.primeiro?'Configure seu acesso':'Entrar'}</h1>
      {session?.primeiro && <p>O usuário 1 será o titular de todo o histórico existente.</p>}
      {session && <form className="authForm" onSubmit={submit}>
        <Fields create={session.primeiro}/>
        <button disabled={busy} className="primary"><FiLogIn/>{session.primeiro?'Criar usuário 1 e entrar':'Entrar'}</button>
      </form>}
      {error && <p role="alert">{error}</p>}
      {!session && !error && <p>Conectando…</p>}
      <small><FiLock/> Acesso local · Sessão de 15 minutos de inatividade</small>
    </section>
  </div>;
}

export function Users({openProfile}:{openProfile:()=>void}){
  const [list,setList]=useState<User[]>([]);
  const [notice,message]=useState('');
  const [busy,setBusy]=useState(false);
  useEffect(()=>{api<User[]>('/auth/users',{}).then(setList).catch(()=>message('Falha ao consultar usuários.'));},[]);
  async function add(e:FormEvent<HTMLFormElement>){
    e.preventDefault();
    const form=e.currentTarget;
    setBusy(true);
    try{
      const u=await api<User>('/auth/users',jsonRequest('POST',credentials(form)));
      setList(prev=>[...prev,u]);form.reset();message('Usuário criado com uma carteira vazia.');
    }catch(e){message(e instanceof Error?e.message:'Erro no cadastro.');}
    finally{setBusy(false);}
  }
  return <div className="overview">
    <section className="panel"><h2>Novo usuário</h2>
      <small>Cada pessoa tem seu próprio acesso e dados financeiros independentes.</small>
      <form className="authForm" onSubmit={add}><Fields create/><button disabled={busy} className="primary">Criar usuário</button></form>
      {notice && <p role="status">{notice}</p>}
    </section>
    <section className="panel"><h2>Acessos cadastrados</h2>
      <button onClick={openProfile}>Editar meu perfil e configurar o Gemini</button>{list.map(u=><div key={u.id} className="row">
      <div><strong>{u.nome}</strong><small>{u.email}</small></div><em>{u.id===1?'Titular':'Usuário '+u.id}</em>
    </div>)}</section>
  </div>;
}

