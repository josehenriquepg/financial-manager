import { demoMode } from './demoMode';
import { SpendingReview, InvestmentGuide } from './Insights';
import { useEffect, useState } from 'react';
import { api } from './ledger';
import { periodLabel, classes, Historico, jsonRequest, numero, Origem, pct, reais, Registro } from './finance';

function Cards({record,annual}:{record:Registro;annual:boolean}) {
  const {fluxo:f,carteira:c}=record.metricas;
  const r=record.relatorio;
  const score=r.scoreSaudeFinanceira;
  return <>
    <section className="panel diagnosis" data-level={score.classificacao}>
      <div><strong>{score.pontos}<small>/100</small></strong><b>{score.classificacao}</b></div>
      <div><small>{record.origem==='IA'?demoMode?'IA simulada':(r.ideiasInvestimento?.length?'Gemini':'Análise com IA'):'Diagnóstico local'} · {periodLabel(record.periodo,annual)} · {new Date(record.criado).toLocaleString('pt-BR')}</small>
        <h2>Saúde financeira</h2><p>{r.diagnosticoGeral}</p></div>
    </section>
    <div className="cards">
      <article><span>Receitas</span><b>{reais(f.receita)}</b></article>
      <article><span>Despesas</span><b>{reais(f.despesa)}</b></article>
      <article><span>Taxa de poupança</span><b>{f.taxaPoupanca==null?'Sem receita':f.taxaPoupanca.toLocaleString('pt-BR',{style:'percent',maximumFractionDigits:2})}</b></article>
    </div>
    <section className="panel expenseDetail">
      <h2>Maiores despesas</h2>
      <small>{annual?'Comparação com o total dos 12 meses anteriores':'Comparação com a média dos três meses anteriores'}</small>
      {f.top5.length===0 && <p>Sem despesas registradas.</p>}
      {f.top5.map(g=><div className="row" key={g.categoria}><div><strong>{g.categoria}</strong>
        <small>{annual?'Período anterior':'Média'} {reais(g.mediaAnterior)}</small></div><strong>{reais(g.valorAtual)}</strong>
        <span>{g.variacaoPercentual==null?'Sem base':pct(g.variacaoPercentual)}</span></div>)}
      <h3>Possíveis recorrências</h3>
      {f.recorrentes.length===0 && <small>Nenhuma identificada no período.</small>}
      {f.recorrentes.map(v=><div className="row" key={v.categoria}><div>{v.categoria} ({v.quantidade})</div><strong>{reais(v.total)}</strong></div>)}
    </section>
    <div className="overview reviewGrid">
      <SpendingReview record={record} annual={annual}/>
      <div className="reportActions">
      <section className="panel"><h2>Plano de aportes</h2>
        <p>Patrimônio de {reais(c.patrimonioTotal)} · {c.mesesCobertos==null?'Sem média para a reserva':numero(c.mesesCobertos)+' meses cobertos'}</p>
        {!r.planoAcaoInvestimentos.length && <small>{c.alocacao[0].meta==null?'Defina as metas em Investimentos.':'Sem sobra disponível para aportes.'}</small>}
        {r.planoAcaoInvestimentos.map(a=><div className="row" key={a.classeAtivo}><div><strong>{classes[a.classeAtivo]} · {reais(a.valorSugerido)}</strong><small>{a.justificativa}</small></div></div>)}
      </section>
      <section className="panel"><h2>Metas do próximo mês</h2>
      <ol>{r.metasProximoMes.map((t,k)=><li key={k}>{t}</li>)}</ol>

      <details><summary>Como o índice é calculado?</summary>
        <p>São 30 pontos por ter receita e fechar sem déficit, até 40 pela taxa de poupança e até 30 pela cobertura da reserva. Com pouco histórico, interprete o resultado com cautela.</p>
        <p>{annual?'A reserva usa a média mensal de gastos dos 12 meses escolhidos. A economia mensal estimada divide por 12 o excesso frente aos 12 meses anteriores.':'A média inclui os três meses anteriores, mesmo os que não têm registros. A economia potencial é o excesso sobre a média e não uma garantia de redução.'}</p>
      </details>
    </section>
      </div>
    </div>
    <InvestmentGuide record={record}/>
  </>;
}

export default function Reports({annual=false,month,busy,setBusy,openProfile}:{openProfile?:()=>void;annual?:boolean;month:string;busy:boolean;setBusy:(v:boolean)=>void}) {
  const endpoint=annual?'/reports?annual=true':'/reports';
  const [history,setHistory]=useState<Historico>();
  const [error,setError]=useState('');
  const [record,select]=useState<Registro>();
  useEffect(()=>{
    const ctrl=new AbortController();
    api<Historico>(endpoint,{signal:ctrl.signal}).then(h=>{
      if(ctrl.signal.aborted) return;
      setHistory(h);
      select(h.registros.filter(r=>r.periodo===month).sort((a,b)=>b.criado.localeCompare(a.criado))[0]);
    }).catch(()=>{if(!ctrl.signal.aborted) setError('Histórico indisponível. Verifique o backend.');});
    return ()=>ctrl.abort();
  },[month,endpoint]);

  async function generate(origem:Origem) {
    if(!history || busy) return;
    if(!demoMode && origem==='IA' && !window.confirm('Enviar indicadores gerais ao Gemini? Sem valores nem descrições. Na cota gratuita, o Google pode usar o conteúdo para melhorar produtos. Pode haver cobrança se o faturamento estiver ativo.')) return;
    setBusy(true); setError('');
    try {
      const novo=await api<Registro>(endpoint,jsonRequest('POST',{periodo:month,origem}));
      select(novo);
      setHistory({...history,registros:[novo,...history.registros.filter(r=>r.periodo!==month||r.origem!==origem)]
        .sort((a,b)=>b.periodo.localeCompare(a.periodo))});
    } catch(e) {setError(e instanceof Error?e.message:'Erro ao gerar análise.');}
    finally {setBusy(false);}
  }

  return <div className="wealth">
    <section className="panel">
      <h2>Diagnóstico de {periodLabel(month,annual)}</h2>
      <p>{demoMode ? 'Análises simuladas no navegador. Nenhum dado é enviado ao Gemini.' : 'Use o diagnóstico local ou peça ao Gemini uma análise com alternativas de investimento. Dados iguais reutilizam o relatório salvo.'}</p>
      <div className="financeIntro">
        <button className="primary" disabled={busy||!history} onClick={()=>generate('LOCAL')}>Gerar diagnóstico local</button>
        <button disabled={busy||!history?.iaDisponivel} onClick={()=>generate('IA')}>{demoMode?'Simular análise com IA':'Analisar com Gemini'}</button>
        {busy && <small role="status">Preparando análise…</small>}
      </div>
      {history && !history.iaDisponivel && <div><small>Para usar o Gemini, salve sua chave em Minha conta. A API pode gerar cobrança.</small>
        {openProfile&&<button disabled={busy} onClick={openProfile}>Configurar minha chave</button>}</div>}
      {!demoMode && <details><summary>Quais dados o Gemini recebe?</summary>
        <p>Classificação financeira, resultado positivo ou negativo, faixa de cobertura da reserva, classes do plano e sinais de sobra, recorrência, metas e gastos acima da média. Os valores, nomes, descrições e categorias de gastos ficam no servidor local.</p>
      </details>}
      {error && <p role="alert">{error}</p>}
    </section>
    {record && <Cards record={record} annual={annual}/>}
    {history && history.registros.length>0 && <section className="panel"><h2>Histórico de diagnósticos</h2>
      <small>Selecione um relatório para consultar os dados salvos na geração.</small>
      {history.registros.map(r=><button key={r.periodo+r.origem} className="reportEntry" aria-pressed={r===record}
        onClick={()=>{select(r);window.scrollTo(0,0);}}>
        <strong>{periodLabel(r.periodo,annual)} · {r.origem==='IA'?'IA':'Local'}</strong>
        <span>{r.relatorio.scoreSaudeFinanceira.pontos}/100 · {r.relatorio.scoreSaudeFinanceira.classificacao}</span>
        <span>Sobra {reais(r.metricas.fluxo.saldoMes)}</span></button>)}
    </section>}
  </div>;
}
