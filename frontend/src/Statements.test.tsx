import {fireEvent,render,screen,waitFor} from '@testing-library/react';
import {Statements} from './Operations';

test('prévia de PDF mantém cofrinho na tela e envia somente os campos aceitos pela API',async()=>{
  const original=global.fetch;
  const movements=[
    {date:'2026-12-01',time:'09:10',type:'Dinheiro guardado',origin:'Reserva',amount:'−R$10,00'},
    {date:'2026-12-02',time:'09:20',type:'Pix enviado',origin:'Loja',amount:'−R$20,00'}
  ];
  const mock=jest.fn(async (url:string,options:RequestInit)=>({
    ok:true,status:200,json:async()=>url.endsWith('/picpay')?movements:
      url.endsWith('/preview')?{rows:[{index:0,cents:1000,duplicate:false},{index:1,cents:2000,duplicate:false}]}:{imported:1}
  }));
  global.fetch=mock as unknown as typeof fetch;
  try{
    render(<Statements categories={{'Outras despesas':'Despesa'}} today="2026-12-03" busy={false}
      banks={{accounts:[{id:0,name:'Conta',bank:'PicPay',kind:'Corrente',color:'#000',balance:0,available:0}],total:0,changes:[]}}
      setBusy={()=>{}} refresh={()=>{}}/>);
    const file=new File(['pdf'],'extrato.pdf',{type:'application/pdf'});
    fireEvent.change(screen.getByLabelText('Arquivo'),{target:{files:[file]}});
    const get=jest.spyOn(FormData.prototype,'get');
    get.mockImplementation(name=>name==='file'?file:'0');
    try{fireEvent.click(screen.getByText('Revisar extrato'));}finally{get.mockRestore();}
    await waitFor(()=>expect(mock).toHaveBeenCalledTimes(2));
    const preview=JSON.parse(String(mock.mock.calls[1][1].body));
    expect(preview.rows).toHaveLength(2);
    for(const row of preview.rows)expect(Object.keys(row).sort()).toEqual(['category','date','description','fitid','value']);
    expect(screen.getAllByRole('checkbox')[0]).not.toBeChecked();
    fireEvent.click(screen.getByText('Importar selecionados (1)'));
    await screen.findByText(/Importados: 1/);
    expect(JSON.parse(String(mock.mock.calls[2][1].body))).toEqual({accountId:0,rows:[preview.rows[1]]});
  }finally{global.fetch=original;}
});
