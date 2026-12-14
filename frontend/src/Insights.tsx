import { Registro, classes, numero, pct, reais } from './finance';

function action(category:string,repeat:boolean){
  switch(category){
    case 'Outras despesas':return 'Reclassifique os maiores lançamentos e confira se há transferências entre contas próprias.';
    case 'Tarifas bancárias':return 'Separe tarifas avulsas de mensalidades. Confira quais serviços do pacote você usa e compare o custo de outras opções.';
    case 'Alimentação':case 'Supermercado':return 'Compare o preço e a quantidade dos itens mais comprados. Separe compras para estoque do consumo habitual.';
    case 'Delivery':case 'Restaurantes':return 'Confira quantos pedidos fez e quanto pagou em taxas. Compare uma semana típica com a de maior gasto.';
    case 'Assinaturas':case 'Academia':return 'Confira renovações automáticas, serviços duplicados e a última vez que usou cada plano.';
    case 'Internet':case 'Telefonia':return 'Compare as duas últimas faturas e confira serviços extras ou descontos que terminaram.';
    case 'Saúde':case 'Farmácia':case 'Plano de saúde':return 'Separe tratamentos pontuais de despesas contínuas e confira reembolsos pendentes.';
    case 'Transporte':case 'Transporte por aplicativo':case 'Combustível':return 'Separe trajetos habituais de viagens pontuais. Compare frequência e custo por trajeto.';
    case 'Energia elétrica':case 'Água':case 'Gás':return 'Compare o consumo e os dias de leitura nas contas antes de atribuir o aumento à tarifa.';
    default:return repeat?'Confira as cobranças repetidas e verifique se houve reajuste ou duplicidade.':
      'Confira os maiores lançamentos e separe gastos pontuais dos que devem se repetir no próximo mês.';
  }
}

export function SpendingReview({record,annual}:{record:Registro;annual:boolean}){
  const f=record.metricas.fluxo;
  const alerts=[...record.relatorio.alertasGastos].sort((a,b)=>b.economiaPotencialMensal-a.economiaPotencialMensal);
  const missing=f.top5.filter(g=>g.variacaoPercentual==null);
  return <section className="panel spendingReview">
    <h2>Gastos para revisar</h2>
    {alerts.length>0?<p>{annual?'Aumento médio por mês em relação aos 12 meses anteriores.':'Aumento em relação à média dos três meses anteriores.'} A diferença não representa economia garantida.</p>:
      <p>{!f.top5.length?'Sem despesas no período.':missing.length===f.top5.length?'Ainda não há histórico para comparar as maiores despesas.':'Entre as maiores despesas com histórico, nenhuma superou a referência.'}</p>}
    {alerts.map(a=>{
      const item=f.top5.find(g=>g.categoria===a.categoria);
      const repeat=f.recorrentes.find(g=>g.categoria===a.categoria);
      return <div className="reviewItem" key={a.categoria}>
        <div className="reviewTitle">
          <h3>{a.categoria}</h3>
          <strong>+{reais(a.economiaPotencialMensal)}{annual?' / mês':''}</strong>
        </div>
        {item&&<dl>
          <div><dt>{annual?'12 meses':'Neste mês'}</dt><dd>{reais(item.valorAtual)}</dd></div>
          <div><dt>{annual?'12 anteriores':'Média anterior'}</dt><dd>{reais(item.mediaAnterior)}</dd></div>
          {item.variacaoPercentual!=null&&<div><dt>Variação</dt><dd>+{pct(item.variacaoPercentual)}</dd></div>}
        </dl>}
        {repeat&&<small>Possíveis recorrências · {repeat.quantidade} lançamento(s) · {reais(repeat.total)}</small>}
        <p>{action(a.categoria,!!repeat)}</p>
      </div>;
    })}
    {!!missing.length&&<small>Sem base de comparação em {missing.map(g=>g.categoria).join(', ')}.</small>}
  </section>;
}

export function InvestmentGuide({record}:{record:Registro}){
  const {fluxo:f,carteira:c}=record.metricas;
  const r=record.relatorio;
  const ideas=r.ideiasInvestimento??[];
  const liquid=c.cdiPendente||c.mesesCobertos==null||c.mesesCobertos<3;
  const noFunds=!(f.disponivel>0);
  const plan=r.planoAcaoInvestimentos.map(a=>classes[a.classeAtivo]);
  const focus=noFunds?'Revise o orçamento antes de aportar':liquid?'Confira o acesso à reserva':
    plan.length?'Compare as classes do plano':'Defina o prazo do seu objetivo';
  const detail=noFunds?'O período não mostrou sobra disponível. Verifique as próximas contas e compromissos antes de separar dinheiro para investir.':
    liquid?'Confira quanto pode resgatar e quando o dinheiro chega à conta, inclusive fora do horário bancário.':
    plan.length?'Seu plano inclui '+plan.join(', ')+'. Compare alternativas para o mesmo prazo e confira como cada uma mudaria a concentração da carteira.':
    'Anote quando pretende usar o dinheiro e qual perda conseguiria suportar. Separe o que precisa ficar acessível do que pode permanecer aplicado.';
  return <section className="panel ideas guide">
    <h2>Onde investir e o que avaliar</h2>
    <section className="guideFocus">
      <h3>{focus}</h3><p>{detail}</p>
      <small>{c.cdiPendente?'CDI pendente. A cobertura pode estar incompleta.':c.mesesCobertos==null?
        'Sem histórico suficiente para estimar a cobertura.':'Reserva estimada em '+numero(c.mesesCobertos)+' meses de despesas.'}</small>
    </section>
    {ideas.length>0&&<div>{ideas.map((idea,i)=><article key={i}>
      <h3>{idea.alternativa}</h3>
      <p>{idea.justificativa}</p>
      <p className="ideaRisk"><strong>Risco a considerar</strong>{idea.risco}</p>
      <p className="ideaStep"><strong>Próximo passo</strong>{idea.proximoPasso}</p>
    </article>)}</div>}
    <details><summary>Como comparar duas alternativas?</summary>
      <ul>
        <li>Liquidez · Em que dia e horário o resgate fica disponível? Existe carência?</li>
        <li>Custo · Para o mesmo valor e prazo, quanto sobraria após taxas e impostos na simulação?</li>
        <li>Risco · O que acontece se precisar sair antes do prazo ou se o emissor não pagar?</li>
      </ul>
    </details>
    <small>{r.avisoLegal}</small>
  </section>;
}
