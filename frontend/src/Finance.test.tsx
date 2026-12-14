import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import Reports from './Reports';
import Investments from './Investments';

const original = global.fetch;
afterEach(()=>{ global.fetch=original; jest.restoreAllMocks(); });

test('não envia pedido de IA ao abrir a aba ou cancelar a confirmação',async()=>{
  const mock=jest.fn().mockResolvedValue({ok:true,json:async()=>({iaDisponivel:true,registros:[]})});
  global.fetch=mock;
  const confirm=jest.spyOn(window,'confirm').mockReturnValue(false);
  render(<Reports month="2026-12" busy={false} setBusy={jest.fn()}/>);
  const button=screen.getByRole('button',{name:'Analisar com Gemini'});
  await waitFor(()=>expect(button).toBeEnabled());
  fireEvent.click(button);
  expect(confirm).toHaveBeenCalled();
  expect(mock).toHaveBeenCalledTimes(1);
  expect(mock.mock.calls[0][0]).toBe('/api/reports');
});

test('mostra posição consolidada e abre o cofrinho sem duplicar ativos', async()=>{
  const open=jest.fn();
  const indicadores={patrimonioTotal:100,totalAportado:80,lucroBruto:20,retornoPercentual:25,
    reservaDiaria:95,mediaGastos:10,mesesCobertos:9.5,orcamento:10,cdiPendente:false,
    alocacao:[{classe:'RENDA_FIXA',valor:100,atual:100,meta:null,desvio:null,paraEquilibrar:null}]};
  global.fetch=jest.fn().mockResolvedValue({ok:true,json:async()=>({ativos:[],cofrinho:100,indicadores})});
  render(<Investments month="2026-12" busy={false} setBusy={jest.fn()} openSavings={open}/>);
  expect(await screen.findByText('9,5 meses')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button',{name:'Abrir cofrinho'}));
  expect(open).toHaveBeenCalledTimes(1);
});

test('exibe sugestões do Gemini e permite consultar relatório antigo sem sugestões',async()=>{
  const fluxo={receita:0,despesa:0,taxaPoupanca:null,saldoMes:0,recorrentes:[],top5:[]};
  const carteira={patrimonioTotal:0,mesesCobertos:null,alocacao:[{meta:null}]};
  const relatorio={scoreSaudeFinanceira:{pontos:0,classificacao:'Crítico'},diagnosticoGeral:'Teste',
    alertasGastos:[],planoAcaoInvestimentos:[],metasProximoMes:['A','B','C'],avisoLegal:'Educativo'};
  const antigo={periodo:'2026-11',origem:'IA',criado:'2026-11-30T00:00:00Z',metricas:{fluxo,carteira},relatorio};
  const atual={...antigo,periodo:'2026-12',relatorio:{...relatorio,ideiasInvestimento:[
    {alternativa:'Estudar ETFs',justificativa:'Diversificação',risco:'Oscilação',proximoPasso:'Verificar custos'}]}};
  global.fetch=jest.fn().mockResolvedValue({ok:true,json:async()=>({iaDisponivel:true,registros:[atual,antigo]})});
  render(<Reports month="2026-12" busy={false} setBusy={jest.fn()}/>);
  expect(await screen.findByText('Estudar ETFs')).toBeVisible();
  expect(screen.getByText(/Verificar custos/)).toBeVisible();
  window.scrollTo=jest.fn();
  fireEvent.click(screen.getByRole('button',{name:/11\/2026/}));
  expect(screen.queryByText('Estudar ETFs')).toBeNull();
});

test('análise anual usa histórico separado e destaca atenção e crítico',async()=>{
  const fluxo={receita:100,despesa:120,taxaPoupanca:-0.2,saldoMes:-20,recorrentes:[],top5:[]};
  const carteira={patrimonioTotal:0,mesesCobertos:null,alocacao:[{meta:null}]};
  const registros=['Atenção','Crítico'].map((classificacao,i)=>({
    periodo:i?'2026-08':'2026-09',origem:'LOCAL',criado:'2026-10-01T00:00:00Z',metricas:{fluxo,carteira},
    relatorio:{scoreSaudeFinanceira:{pontos:i?16:40,classificacao},diagnosticoGeral:'Teste',
      alertasGastos:[],planoAcaoInvestimentos:[],metasProximoMes:[],avisoLegal:'Educativo'}
  }));
  const mock=jest.fn().mockResolvedValue({ok:true,json:async()=>({iaDisponivel:false,registros})});
  global.fetch=mock;
  render(<Reports annual month="2026-09" busy={false} setBusy={jest.fn()}/>);
  expect(await screen.findByText('Diagnóstico de 10/2025 – 09/2026')).toBeVisible();
  expect(mock.mock.calls[0][0]).toBe('/api/reports?annual=true');
  expect((await screen.findByText('Atenção')).closest('section')).toHaveAttribute('data-level','Atenção');
  window.scrollTo=jest.fn();
  fireEvent.click(screen.getByRole('button',{name:/08\/2026/}));
  expect(screen.getByText('Crítico').closest('section')).toHaveAttribute('data-level','Crítico');
});

test('ordena aumentos, mostra a base anual e orienta a revisão sem depender do Gemini',async()=>{
  const categorias=['Delivery','Tarifas bancárias'];
  const fluxo={receita:100,despesa:300,taxaPoupanca:-2,saldoMes:-200,disponivel:0,recorrentes:[],
    top5:categorias.map((categoria,i)=>({categoria,valorAtual:100*(i+1),mediaAnterior:40*(i+1),variacaoPercentual:150}))};
  const carteira={patrimonioTotal:0,mesesCobertos:null,alocacao:[{meta:null}]};
  const relatorio={scoreSaudeFinanceira:{pontos:0,classificacao:'Crítico'},diagnosticoGeral:'Teste',
    alertasGastos:categorias.map((categoria,i)=>({categoria,economiaPotencialMensal:5*(i+1)})),
    planoAcaoInvestimentos:[],metasProximoMes:[],avisoLegal:'Educativo'};
  const registro={periodo:'2026-12',origem:'LOCAL',criado:'2026-12-01T00:00:00Z',metricas:{fluxo,carteira},relatorio};
  global.fetch=jest.fn().mockResolvedValue({ok:true,json:async()=>({iaDisponivel:false,registros:[registro]})});
  render(<Reports annual month="2026-12" busy={false} setBusy={jest.fn()}/>);
  expect(await screen.findByText(/Separe tarifas avulsas/)).toBeVisible();
  expect(screen.getAllByRole('heading',{name:/Tarifas bancárias|Delivery/})[0]).toHaveTextContent('Tarifas bancárias');
  expect(screen.getByText(/Revise o orçamento antes de aportar/)).toBeVisible();
  expect(screen.getAllByText('12 anteriores')).toHaveLength(2);
});
