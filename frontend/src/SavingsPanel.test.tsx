import { fireEvent, render, screen } from '@testing-library/react';
import SavingsPanel from './SavingsPanel';

const savings = {saved: 200, net: 200, availableToday: 500, today:'2026-12-13', goal:1000,
  movements:[{id:1, date:'2026-12-13', cents:200,grossCents:0,iofCents:0,irCents:0}]};

test('guarda dinheiro, confirma e solicita atualização do extrato', async () => {
  const original = global.fetch;
  const mock = jest.fn().mockResolvedValue({ok:true,status:201,json:async()=>({})});
  global.fetch = mock;
  const onSaved = jest.fn();
  try {
    render(<SavingsPanel savings={savings} month="2026-12" busy={false} setBusy={jest.fn()} onSaved={onSaved}/>);
    fireEvent.click(screen.getByText('Guardar'));
    fireEvent.change(screen.getByLabelText('Valor a guardar (R$)'), {target:{value:'1,50'}});
    fireEvent.click(screen.getByText('Confirmar · Guardar'));
    expect(await screen.findByRole('status')).toHaveTextContent('Dinheiro guardado');
    expect(mock).toHaveBeenCalledWith('/api/savings', expect.objectContaining({
      method:'POST',body:JSON.stringify({type:'DEPOSIT',value:'1,50',percentualCdi:'100'})
    }));
    expect(onSaved).toHaveBeenCalledTimes(1);
  } finally { global.fetch = original; }
});

test('extrato histórico não oferece transferências retroativas', () => {
  render(<SavingsPanel savings={{...savings,saved:0,movements:[]}} month="2026-11" busy={false} setBusy={jest.fn()} onSaved={jest.fn()}/>);
  expect(screen.queryByText('Guardar')).not.toBeInTheDocument();
  expect(screen.getByText(/volte ao mês atual/)).toBeInTheDocument();
});

test('resgate integral informa principal e mostra crédito líquido', async () => {
  const original = global.fetch;
  const mock = jest.fn()
    .mockResolvedValueOnce({ok:true,json:async()=>({referencia:'2026-12-13',pendente:null,principal:2,bruto:2.3,
      liquido:2.2,iof:0.05,ir:0.05,ganhoBrutoMes:0.30,ganhoLiquidoMes:0.20})})
    .mockResolvedValueOnce({ok:true,json:async()=>({cents:-200,grossCents:30,iofCents:5,irCents:5})});
  global.fetch = mock;
  try {
    render(<SavingsPanel savings={savings} month="2026-12" busy={false} setBusy={jest.fn()} onSaved={jest.fn()}/>);
    await screen.findByText('Saldo líquido');
    fireEvent.click(screen.getByText('Resgatar'));
    fireEvent.click(screen.getByText('Resgatar tudo'));
    fireEvent.click(screen.getByText('Confirmar · Resgatar'));
    expect(await screen.findByRole('status')).toHaveTextContent(/2,20/);
    expect(mock.mock.calls[1][1].body).toContain('"value":"2,00"');
  } finally { global.fetch = original; }
});
