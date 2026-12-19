import { demoMode } from './demoMode';
import { FormEvent, useEffect, useState } from 'react';
import { FiEdit2, FiPlus, FiTrash2 } from 'react-icons/fi';
import { api } from './ledger';
import { Ativo, Painel, classes, reais, numero, pct, jsonRequest } from './finance';

type Props = { month:string; busy:boolean; setBusy:(b:boolean)=>void; openSavings:()=>void };
const path = (a:Ativo) => '/investments/'+a.id+'?version='+a.versao;
const liquidity: Record<string,string> = { DIARIA:'Diária', NO_VENCIMENTO:'No vencimento',
  'D+1':'D+1','D+2':'D+2','D+3':'D+3','D+15':'D+15','D+30':'D+30','D+60':'D+60','D+90':'D+90',OUTRA:'Outra' };

export default function Investments({month,busy,setBusy,openSavings}:Props) {
  const [data,setData] = useState<Painel>();
  const [error,setError] = useState('');
  const [mode,setMode] = useState<'asset'|'targets'>();
  const [edit,setEdit] = useState<Ativo>();
  const [version,reload] = useState(0);
  const [quoting,setQuoting] = useState(true);
  const [attempt,refresh] = useState(0);
  const [last,setLast] = useState('');
  const [notice,setNotice] = useState('');

  useEffect(()=>{
    const ctrl = new AbortController();
    setQuoting(true);
    const timer = window.setTimeout(async ()=>{
      try {
        const result = await api<{atualizados:number;falhas:string[];atualizadoEm:string|null}>(
          '/investments/quotes',{method:'POST',signal:ctrl.signal});
        if(ctrl.signal.aborted) return;
        if(result.atualizadoEm) setLast(new Date(result.atualizadoEm).toLocaleString('pt-BR'));
        setNotice(result.falhas.length ? 'Sem atualização: '+result.falhas.join(', ') :
          result.atualizados ? '' : 'Cadastre um ticker de renda variável ou cripto para atualizar.');
      } catch {
        if(!ctrl.signal.aborted) setNotice('Cotações indisponíveis. Confira os valores cadastrados.');
      } finally {
        if(!ctrl.signal.aborted) {
          reload(v=>v+1);
          setQuoting(false);
        }
      }
    }, 100);
    return ()=>{window.clearTimeout(timer);ctrl.abort();};
  },[attempt]);

  useEffect(()=>{
    const controller = new AbortController();
    api<Painel>('/investments?month='+month,{signal:controller.signal})
      .then(p=>{if(!controller.signal.aborted) setData(p);})
      .catch(()=>{if(!controller.signal.aborted) setError('Não foi possível carregar a carteira. Confira o backend.');});
    return ()=>controller.abort();
  },[month,version]);

  function show(next?:'asset'|'targets',asset?:Ativo) {
    setEdit(asset); setMode(next); setError('');
  }
  async function save(url:string,request:RequestInit) {
    if(busy) return;
    setBusy(true);
    try {
      await api(url,request);
      show(); setData(undefined); reload(v=>v+1);
    } catch(e) { setError(e instanceof Error ? e.message : 'Erro ao salvar.'); }
    finally {setBusy(false);}
  }
  function submit(event:FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values=Object.fromEntries(new FormData(event.currentTarget));
    if(mode==='targets') {
      save('/investments/targets',jsonRequest('PUT',values));
    } else {
      save(edit ? path(edit) : '/investments',jsonRequest(edit ? 'PUT':'POST',{
        ...values,ticker:values.ticker||null,rentabilidadeEsperada:values.rentabilidadeEsperada||null
      }));
    }
  }
  if(!data) return <p role="status">{error||'Carregando carteira…'}</p>;
  const i=data.indicadores;
  const a=edit?.dados;
  const defined=i.alocacao[0].meta!=null;
  return <div className="wealth">
    <div className="financeIntro"><small>Carteira atual · Orçamento do mês selecionado</small>
      <button disabled={busy||quoting||!!mode} onClick={()=>refresh(v=>v+1)}>
        {quoting?'Atualizando…':'Atualizar Cotações'}
      </button>
      <button className="primary" disabled={busy||quoting} onClick={()=>show('asset')}><FiPlus/>Novo ativo</button>
    </div>
    <small role="status">{demoMode?'Cotações simuladas':'Yahoo Finance · Binance · BRL'}
      {last && ' · Última atualização: '+last}{notice && ' · '+notice}</small>
    {mode && <section className="panel" key={edit?.id||mode}>
      <h2>{mode==='targets'?'Metas de alocação':edit?'Editar posição':'Nova posição'}</h2>
      <p>{mode==='targets'?'Distribua 100% entre as quatro classes.':'Informe uma posição existente. O cadastro não debita a conta e o cofrinho já está incluído.'}</p>
      <form className="assetForm" onSubmit={submit}>
        {mode==='targets'? i.alocacao.map(l=><label key={l.classe}>{classes[l.classe]} (%)
          <input name={l.classe} type="number" min="0" max="100" step="0.01" required defaultValue={l.meta??0}/>
        </label>) : <>
          <label>Nome<input name="nome" required maxLength={100} defaultValue={a?.nome}/></label>
          <label>Ticker (opcional)<input name="ticker" placeholder="PETR4, HGLG11, BOVA11 ou BTC" maxLength={25} defaultValue={a?.ticker||''}/></label>
          <label>Classe<select name="classe" defaultValue={a?.classe}>{Object.entries(classes).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label>
          <label>Instituição<input name="instituicao" required maxLength={100} defaultValue={a?.instituicao}/></label>
          <label>Quantidade<input type="number" name="quantidade" required step="any" min="0.000000000001" defaultValue={a?.quantidade??1}/></label>
          <label>Preço médio (R$)<input type="number" name="precoMedio" required step="any" min="0" defaultValue={a?.precoMedio}/></label>
          <label>Valor atual total (R$)<input type="number" name="valorAtual" required step="0.01" min="0" defaultValue={a?.valorAtual}/></label>
          <label>Liquidez<select name="liquidez" required defaultValue={a?.liquidez||''}><option value="" disabled>Selecione</option>{Object.entries(liquidity).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label>
          <label>Retorno esperado (% a.a.)<input type="number" step="0.0001" name="rentabilidadeEsperada" defaultValue={a?.rentabilidadeEsperada??''}/></label>
        </>}
        <button className="primary" disabled={busy||quoting}>Salvar</button><button type="button" disabled={busy||quoting} onClick={()=>show()}>Cancelar</button>
      </form>
    </section>}
    {error && <p role="alert">{error}</p>}
    <section className="cards">
      <article className="balance"><span>Patrimônio investido</span><b>{reais(i.patrimonioTotal)}</b><small>Aportado {reais(i.totalAportado)}</small></article>
      <article><span>Resultado bruto</span><b className={i.lucroBruto<0?'out':'in'}>{reais(i.lucroBruto)}</b><small>Retorno {pct(i.retornoPercentual)}</small></article>
      <article><span>Reserva de emergência</span><b>{i.mesesCobertos==null?'Sem média':numero(i.mesesCobertos)+' meses'}</b><small>{reais(i.reservaDiaria)} com liquidez diária</small></article>
    </section>
    {i.cdiPendente && <p role="status">CDI pendente. O cofrinho fica fora da cobertura até liberar o resgate.</p>}
    <section className="panel">
      <div className="financeIntro"><h2>Distribuição da carteira</h2>
        <button disabled={busy||quoting} onClick={()=>show('targets')}>{defined?'Editar metas':'Definir metas'}</button></div>
      <div className="allocation">{i.alocacao.map(l=><div key={l.classe} style={{width:l.atual+'%'}}/>)}</div>
      <div className="scrollTable"><table><thead><tr>{['Classe','Saldo','Atual','Meta','Desvio','Para equilibrar','Próximo aporte'].map(t=><th key={t}>{t}</th>)}</tr></thead>
        <tbody>{i.alocacao.map(l=><tr key={l.classe}><th><b/>{classes[l.classe]}</th><td>{reais(l.valor)}</td><td>{pct(l.atual)}</td>
          <td>{pct(l.meta)}</td><td>{l.desvio==null?'—':numero(l.desvio)+' p.p.'}</td><td>{l.paraEquilibrar==null?'—':reais(l.paraEquilibrar)}</td>
          <td>{defined?reais(l.aporteSugerido):'—'}</td></tr>)}</tbody></table></div>
      <p>{!defined?'Defina as metas para calcular os aportes por classe.':i.aporteIdeal==null?
        'Há saldo em uma classe com meta zero. Aportes sozinhos não atingem essa meta.':
        'Para atingir as metas sem vendas, faltam '+reais(i.aporteIdeal)+'.'} Sobra disponível para o plano de aporte: {reais(i.orcamento)}.</p>
      <small>Gasto médio dos três meses anteriores de {reais(i.mediaGastos)}. A cobertura inclui os ativos marcados com liquidez diária, inclusive os sujeitos a oscilação de preço.</small>
    </section>
    <section className="panel">
      <h2>Minhas posições</h2>
      <div className="row"><div><strong>Cofrinho</strong><small>Renda fixa · Valor bruto automático</small></div><strong>{reais(data.cofrinho)}</strong>
        <button disabled={busy||quoting} onClick={openSavings}>Abrir cofrinho</button></div>
      {data.ativos.map(item=><div className="row" key={item.id}>
        <div><strong>{item.dados.nome} {item.dados.ticker}</strong>
          <small>{classes[item.dados.classe]} · {item.dados.instituicao} · {liquidity[item.dados.liquidez]||item.dados.liquidez}</small>
          <small>Aportado {reais(item.valorInvestido)} · Retorno esperado {pct(item.dados.rentabilidadeEsperada)}</small></div>
        <strong>{reais(item.dados.valorAtual)}</strong>
        <div><button disabled={busy||quoting} aria-label={'Editar '+item.dados.nome} onClick={()=>{show('asset',item);window.scrollTo(0,0);}}><FiEdit2/></button>
          <button disabled={busy||quoting} aria-label={'Excluir '+item.dados.nome} onClick={()=>{if(window.confirm('Remover '+item.dados.nome+' da carteira?')) save(path(item),{method:'DELETE'});}}><FiTrash2/></button></div>
      </div>)}
    </section>
  </div>;
}
