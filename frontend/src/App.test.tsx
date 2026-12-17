import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';

test('envia o valor digitado para a API e apresenta os totais retornados', async () => {
  const original = global.fetch;
  const mock = jest.fn(async (url: string, options: RequestInit) => ({
    ok: true, status: 200, json: async () => url.endsWith('categories') ? {Moradia:'Despesa'} :
      options.method === 'POST' ? {date:'2025-05-12'} : {rows:[],income:0,expense:900,balance:-900}
  }));
  global.fetch = mock as unknown as typeof fetch;
  try {
    render(<App />);
    fireEvent.click(screen.getByRole('tab',{name:'Lançamentos'}));
    await screen.findByText('Moradia');
    for (const [name,value] of Object.entries({'Descrição':'Aluguel','Categoria':'Moradia','Data':'2025-05-12','Valor (R$)':'1.500,50'}))
      fireEvent.change(screen.getByLabelText(name), {target:{value}});
    fireEvent.click(screen.getByText('Adicionar'));
    await waitFor(() => expect(mock).toHaveBeenCalledWith('/api/entries',expect.objectContaining({
      method:'POST', body:expect.stringContaining('1.500,50')
    })));
    expect(await screen.findByText(/maio de 2025/i)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('tab',{name:'Visão geral'}));
    expect(await screen.findByText(/-R\$\s*9,00/)).toBeInTheDocument();
  } finally { global.fetch = original; }
});

test('mantém o mês e separa busca, dashboard e cofrinho', async () => {
  const original = global.fetch;
  const data = {income:0,expense:1200,balance:-1200,opening:0,
    savings:{saved:0,net:0,availableToday:0,today:'2026-12-13',goal:null,movements:[]},
    rows:[{id:'1',description:'Remédio',category:'Farmácia',date:'2026-12-12',cents:1200}]};
  global.fetch = jest.fn(async (url:string)=>({ok:true,json:async()=>
    url.endsWith('categories') ? {Farmácia:'Despesa'} : data})) as unknown as typeof fetch;
  try {
    render(<App />);
    await screen.findByText('Despesas por categoria');
    const period = screen.getByText(/ de \d{4}$/).textContent;
    fireEvent.click(screen.getByRole('tab',{name:'Lançamentos'}));
    fireEvent.change(screen.getByRole('searchbox'),{target:{value:'outro'}});
    expect(screen.getByText('Nenhum resultado')).toBeVisible();
    fireEvent.keyDown(screen.getByRole('tab',{name:'Lançamentos'}),{key:'ArrowRight'});
    expect(screen.getByRole('tab',{name:'Investimentos'})).toHaveAttribute('aria-selected','true');
    fireEvent.click(screen.getByRole('tab',{name:'Cofrinho'}));
    expect(screen.getByRole('tabpanel',{name:'Cofrinho'})).toBeVisible();
    fireEvent.click(screen.getByRole('tab',{name:'Visão geral'}));
    expect(screen.getByText('Remédio')).toBeVisible();
    expect(screen.getByText(/ de \d{4}$/).textContent).toBe(period);
    expect(screen.queryByRole('searchbox')).toBeNull();
  } finally { global.fetch = original; }
});

test('mostra 13º somente para dezembro e janeiro e mantém as categorias genéricas', async () => {
  const original = global.fetch;
  const types = {'Outras receitas':'Receita','Outras despesas':'Despesa','13º salário':'Receita',
    'Freelance':'Receita','Farmácia':'Despesa'};
  global.fetch = jest.fn(async (url:string)=>({ok:true,json:async()=>
    url.endsWith('categories') ? types : {rows:[], income:0, expense:0, balance:0}})) as unknown as typeof fetch;
  try {
    render(<App />);
    fireEvent.click(screen.getByRole('tab',{name:'Lançamentos'}));
    const field = await screen.findByLabelText('Categoria');
    const date = screen.getByLabelText('Data');
    for (const month of ['12','01']) {
      fireEvent.change(date,{target:{value:'2026-'+month+'-10'}});
      expect(screen.getByRole('option',{name:'13º salário'})).toBeInTheDocument();
    }
    fireEvent.change(field,{target:{value:'13º salário'}});
    fireEvent.change(date,{target:{value:'2026-02-01'}});
    expect(field).toHaveValue('');
    expect(screen.queryByRole('option',{name:'13º salário'})).toBeNull();
    expect(screen.getByText('Outras Receitas')).toHaveValue('Outras receitas');
    expect(screen.getByText('Outras Despesas')).toHaveValue('Outras despesas');
  } finally { global.fetch = original; }
});
