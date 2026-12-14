import {parseStatement,picPayRow} from './statement';

test('CSV com separador em campo e valor brasileiro',()=>{
  const rows=parseStatement('Data;Descrição;Valor\n02/12/2026;"Loja; centro";-1.200,00\n2026-12-03;Pix;10');
  expect(rows[0]).toMatchObject({description:'Loja; centro',value:'-1.200,00',date:'2026-12-02',category:'Outras despesas'});
  expect(rows[1].category).toBe('Outras receitas');
  expect(()=>parseStatement('Data,Descrição,Valor\n02/12/2026,a,10,22')).toThrow();
});

test('OFX SGML e XML com identificadores',()=>{
  const rows=parseStatement('<OFX><STMTTRN><DTPOSTED>20261201000000<TRNAMT>-22.50<FITID>xy<NAME>Loja</STMTTRN><STMTTRN><DTPOSTED>20261204</DTPOSTED><TRNAMT>1.25</TRNAMT><MEMO>A &amp; B</MEMO></STMTTRN></OFX>');
  expect(rows[0]).toMatchObject({date:'2026-12-01',value:'-22.50',fitid:'xy'});
  expect(rows[1].description).toBe('A & B');
});

test('PicPay usa a mesma chave no CSV e no PDF abreviado',()=>{
  const origin='A'.repeat(55);
  const source='data,hora,tipo,"origem / destino",valor,"forma de pagamento"\n';
  const rows=parseStatement(source+'2026-12-01,12:34,Pix enviado,'+origin+',"−R$ 1.234,56",Com saldo\n'+
    '2026-12-02,07:25,Rendimento recebido,PicPay,"+R$ 0,15",\n'+
    '2026-12-03,12:00,Dinheiro guardado,Cofrinho,"−R$ 20,00",Com saldo');
  expect(rows[0]).toMatchObject({value:'-1.234,56',category:'Outras despesas'});
  expect(rows[0].fitid).toBe(picPayRow({date:'2026-12-01',time:'12:34',type:'Pix enviado',origin:origin.slice(0,50),amount:'−R$1.234,56'}).fitid);
  expect(rows[1]).toMatchObject({value:'0,15',category:'Rendimentos'});
  expect(rows[2].internal).toBe(true);
});

