export const classes = {
  RENDA_FIXA: 'Renda fixa', RENDA_VARIÁVEL: 'Renda variável', CRIPTO: 'Cripto', OUTROS: 'Outros'
};
export type Classe = keyof typeof classes;
export interface Cadastro {
  nome: string; ticker: string | null; classe: Classe; instituicao: string;
  quantidade: number; precoMedio: number; valorAtual: number;
  liquidez: 'DIARIA' | 'NO_VENCIMENTO' | 'OUTRA' | `D+${number}`;
  rentabilidadeEsperada: number | null;
}
export interface Ativo { id: string; versao: number; dados: Cadastro; valorInvestido: number }
export type Metas = Record<Classe,number>;
export interface Alocacao {
  classe: Classe; valor: number; atual: number; meta: number | null; desvio: number | null;
  paraEquilibrar: number | null; aporteSugerido: number;
}
export interface Indicadores {
  patrimonioTotal: number; totalAportado: number; lucroBruto: number; retornoPercentual: number | null;
  reservaDiaria: number; mediaGastos: number; mesesCobertos: number | null; aporteIdeal: number | null;
  orcamento: number; cdiPendente: boolean; alocacao: Alocacao[];
}
export interface Painel { ativos: Ativo[]; cofrinho: number; indicadores: Indicadores }
export interface Metricas {
  fluxo: {
    receita: number; despesa: number; taxaPoupanca: number | null; saldoMes: number;
    disponivel: number; mediaGastos: number;
    top5: {categoria:string; valorAtual:number; mediaAnterior:number; variacaoPercentual:number|null; excesso:number}[];
    recorrentes: {categoria:string; quantidade:number; total:number}[];
  };
  carteira: Indicadores;
}
export interface Relatorio {
  scoreSaudeFinanceira: { pontos:number; classificacao:'Crítico'|'Atenção'|'Saudável'|'Excelente' };
  diagnosticoGeral:string;
  alertasGastos:{ categoria:string; motivo:string; economiaPotencialMensal:number }[];
  planoAcaoInvestimentos:{ classeAtivo:Classe; valorSugerido:number; justificativa:string }[];
  metasProximoMes:[string,string,string];
  avisoLegal:string;
  ideiasInvestimento?: { alternativa:string; justificativa:string; risco:string; proximoPasso:string }[];
}
export type Origem = 'LOCAL'|'IA';
export interface Registro { periodo:string; origem:Origem; criado:string; metricas:Metricas; relatorio:Relatorio }
export interface Historico { iaDisponivel:boolean; registros:Registro[] }
export const reais = (n:number) => n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
export const numero = (n:number) => n.toLocaleString('pt-BR',{maximumFractionDigits:2});
export const pct = (n:number|null) => n == null ? '—' : numero(n)+'%';
export const jsonRequest = (method:string, data:unknown):RequestInit =>
  ({method,headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});

/** Janela móvel inclusiva, terminando na competência selecionada. */
export function periodLabel(month:string,annual:boolean){
  const end=month.split('-').reverse().join('/');
  if(!annual)return end;
  const [y,m]=month.split('-').map(Number);
  const start=String(m%12+1).padStart(2,'0')+'/'+(m===12?y:y-1);
  return start+' – '+end;
}
