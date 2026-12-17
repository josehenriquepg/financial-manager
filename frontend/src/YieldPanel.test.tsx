import { fireEvent, render, screen } from '@testing-library/react';
import YieldPanel from './YieldPanel';

test('converte o percentual anual em fração e exibe reais sem dividir novamente por cem', async () => {
  const original = global.fetch;
  const mock = jest.fn().mockResolvedValue({ok:true,status:200,json:async()=>({
    saldoBruto:80.41, saldoLiquido:80.19, rendimentoBrutoMes:0.41,
    rendimentoLiquidoMes:0.19, iof:0.16, ir:0.06, lotes:[]
  })});
  global.fetch = mock;
  try {
    render(<YieldPanel month="2026-12" />);
    expect(screen.getByText('Simular rendimento pelo CDI').closest('details')).toHaveAttribute('open');
    fireEvent.change(screen.getByLabelText('CDI anual (%)'),{target:{value:'11,15'}});
    fireEvent.click(screen.getByText('Calcular'));
    expect(await screen.findByText(/R\$\s*80,19/)).toBeInTheDocument();
    const params = new URL(mock.mock.calls[0][0], 'http://localhost').searchParams;
    expect(Number(params.get('cdiAnual'))).toBe(0.1115);
    expect(params.get('month')).toBe('2026-12');
  } finally { global.fetch = original; }
});
