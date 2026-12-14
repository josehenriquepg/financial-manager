export type StatementRow={date:string;description:string;value:string;category:string;fitid?:string;internal?:boolean};

// Mantém o valor textual até a validação em centavos pelo Java.
function row(date:string,description:string,raw:string,fitid?:string):StatementRow {
  const value=raw.replace(/−/g,'-').replace(/R\$|\s/g,'').replace(/^\+/,'').replace(/^\((.*)\)$/,'-$1');
  const iso=date.trim().replace(/^(\d\d)\/(\d\d)\/(\d{4})$/,'$3-$2-$1');
  if(!/^\d{4}-\d\d-\d\d$/.test(iso)||!description.trim()||!value)
    throw new Error('Confira a data, a descrição e o valor de cada linha.');
  return {date:iso,description:description.trim(),value,fitid,
    category:value.startsWith('-')?'Outras despesas':'Outras receitas'};
}

function fields(line:string,separator:string){
  const parts=[''];
  let quoted=false;
  for(let i=0;i<line.length;i++){
    if(line[i]==='"'){
      if(quoted&&line[i+1]==='"'){parts[parts.length-1]+='"';i++;}
      else quoted=!quoted;
    } else if(line[i]===separator&&!quoted) parts.push('');
    else parts[parts.length-1]+=line[i];
  }
  if(quoted)throw new Error('Aspas não fechadas no CSV.');
  return parts.map(s=>s.trim());
}

function csv(text:string){
  const lines=text.split(/\r\n?|\n/).filter(s=>s.trim()&&!/^sep=.$/i.test(s));
  if(lines.length<2)throw new Error('O CSV precisa de cabeçalho e lançamentos.');
  const separator=lines[0].includes(';')?';':lines[0].includes('\t')?'\t':',';
  const header=fields(lines[0],separator).map(s=>s.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase());
  const date=header.findIndex(h=>['data','date','data lancamento','data do lancamento'].includes(h));
  const memo=header.findIndex(h=>['descricao','historico','description','lancamento','memo','titulo','title'].includes(h));
  const value=header.findIndex(h=>['valor','valor (r$)','amount','value'].includes(h));
  const time=header.indexOf('hora'),type=header.indexOf('tipo');
  const origin=header.findIndex(h=>h.replace(/\s/g,'')==='origem/destino');
  const picpay=Math.min(time,type,origin,date,value)>=0;
  if(!picpay&&Math.min(date,memo,value)<0)throw new Error('Inclua as colunas Data, Descrição e Valor no CSV.');
  return lines.slice(1).map((line,i)=>{
    const values=fields(line,separator);
    if(values.length!==header.length)throw new Error('Confira os separadores na linha '+(i+2)+'.');
    if(picpay)return picPayRow({date:values[date],time:values[time],type:values[type],origin:values[origin],amount:values[value]});
    return row(values[date],values[memo],values[value]);
  });
}

// Lê apenas transações bancárias OFX, sem executar XML nem carregar recursos externos.
function ofx(text:string){
  return text.split(/<STMTTRN\s*>/i).slice(1).map(section=>{
    const block=section.split(/<\/(?:STMTTRN|BANKTRANLIST)>/i)[0];
    const field=(tag:string)=>(new RegExp('<'+tag+'>\\s*([^<\\r\\n]*)','i').exec(block)?.[1]??'')
      .trim().replace(/&amp;/gi,'&').replace(/&quot;/gi,'"');
    const day=field('DTPOSTED').slice(0,8).replace(/^(\d{4})(\d\d)(\d\d)$/,'$1-$2-$3');
    return row(day,field('MEMO')||field('NAME'),field('TRNAMT'),field('FITID')||undefined);
  });
}

export function parseStatement(text:string){
  const rows=/<OFX\s*>/i.test(text)?ofx(text):csv(text.replace(/^\uFEFF/,''));
  if(!rows.length||rows.length>1000)throw new Error('Escolha um extrato com 1 a 1.000 lançamentos.');
  return rows;
}

export type PicPayMovement={date:string;time:string;type:string;origin:string;amount:string};

// O PDF limita a contraparte a 50 caracteres. A chave comum preserva o horário
// para distinguir pagamentos de mesmo valor feitos em minutos diferentes.
export function picPayRow({date,time,type,origin,amount}:PicPayMovement):StatementRow {
  const clean=(s:string)=>s.trim().replace(/\s+/g,' ');
  const kind=clean(type),name=clean(origin);
  if(!/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(time)||!kind)throw new Error('Confira a hora e o tipo no extrato do PicPay.');
  const description=[time,kind,name].filter(Boolean).join(' · ');
  const item=row(date,description,amount);
  item.fitid=['picpay',item.date,time,item.value,kind,name.slice(0,50).trim()].join('|');
  if(kind==='Rendimento recebido'&&!item.value.startsWith('-'))item.category='Rendimentos';
  if(kind==='Pix devolvido'&&!item.value.startsWith('-'))item.category='Reembolsos';
  item.internal=kind==='Dinheiro guardado'||kind==='Dinheiro resgatado';
  return item;
}


// A prévia e a confirmação compartilham o contrato estrito do backend.
// A seleção, o indicador de cofrinho e o resultado da revisão ficam na tela.
export function statementPayload(accountId:number, items:StatementRow[]){
  const rows=items.map(({date,description,value,category,fitid})=>({date,description,value,category,fitid}));
  return {accountId,rows};
}
