# Meu Financeiro

Gerenciador de finanças pessoais para uso local. Reúna contas, cartões e investimentos, importe extratos e acompanhe a evolução do seu orçamento por mês ou em períodos de 12 meses.

**React 18 · TypeScript · Java 21 · Spring Boot 4 · PostgreSQL**

[Início rápido](#início-rápido) · [Funcionalidades](#funcionalidades) · [Configuração](#configuração) · [Importação](#importação-de-extratos) · [Backup](#backup-e-restauração) · [Desenvolvimento](#desenvolvimento)

## 📸 Screenshots

### Visão geral

[![Visão geral com saldo, receitas, despesas e fluxo de caixa](docs/images/financial-manager.png)](docs/images/financial-manager.png)

<table>
  <tr>
    <th width="50%">Investimentos</th>
    <th width="50%">Análise financeira</th>
  </tr>
  <tr>
    <td><a href="docs/images/financial-manager-investimentos.png"><img src="docs/images/financial-manager-investimentos.png" alt="Patrimônio, reserva de emergência e distribuição da carteira" width="100%"></a></td>
    <td><a href="docs/images/financial-manager-analise.png"><img src="docs/images/financial-manager-analise.png" alt="Diagnóstico mensal de saúde financeira e taxa de poupança" width="100%"></a></td>
  </tr>
</table>

*Demonstração com dados fictícios.*

## Início rápido

O inicializador [dev.cjs](dev.cjs) foi preparado para **Windows e PowerShell**. Instale Node.js 20 ou superior com npm, JDK 21, Maven e os binários do PostgreSQL 16. A chave do Gemini é opcional.

Na raiz do repositório, execute

```powershell
npm.cmd run dev
```

Na primeira execução, o inicializador instala as dependências do frontend, compila o backend e prepara uma instância local do PostgreSQL. Quando a API estiver pronta, ele inicia o React. Essa etapa pode exigir acesso à internet para baixar dependências.

1. Abra [http://127.0.0.1:3000](http://127.0.0.1:3000) após a compilação.
2. Em uma instalação nova, cadastre o titular com nome, e-mail e senha de 10 a 128 caracteres. Se já existe um titular, entre com suas credenciais.
3. Em **Contas e Cartões → Contas bancárias**, edite a conta principal. Se for importar um extrato, informe o saldo anterior ao primeiro lançamento para evitar duplicidade.
4. Use **Ctrl + C** no terminal para encerrar os serviços iniciados pelo projeto.

> **Já usava o projeto?** O usuário 1 mantém o histórico existente no PostgreSQL. Se esse cadastro ainda estiver pendente, a primeira pessoa a concluí-lo terá acesso aos dados. Registros da versão antiga em `localStorage` não são migrados automaticamente.

## Funcionalidades

O menu lateral pode ser recolhido no computador. No celular, use o botão de menu no topo. A engrenagem ao lado do nome abre **Minha conta**.

| Onde acessar | O que você pode fazer |
| --- | --- |
| **Visão geral** | Alternar entre o mês e os últimos 12 meses, comparar receitas e despesas e acompanhar a taxa de poupança e os gastos por categoria. |
| **Lançamentos** | Consultar saldo final, receitas e despesas acima do formulário. Registrar, pesquisar e editar movimentações ou abrir **Importar extrato** sem sair da tela. |
| **Investimentos → Carteira** | Consolidar posições, definir metas de alocação e estimar a cobertura da reserva de emergência. |
| **Investimentos → Cofrinho** | Acompanhar aportes por lote e o CDI diário. O simulador e o extrato do mês aparecem expandidos e podem ser recolhidos. |
| **Investimentos → Orçamentos e metas** | Definir limites por categoria e acompanhar metas financeiras na mesma tela, com formulários independentes. |
| **Análise financeira** | Gerar diagnósticos mensais ou anuais, revisar aumentos de gastos e consultar o plano de aportes e as metas do próximo mês. O histórico alinha período, origem, pontuação e sobra. |
| **Contas e Cartões** | Cadastrar contas, transferir valores e conciliar saldos. A seção de cartões fica logo abaixo, com limites, parcelas, faturas e estornos. |
| **Contas e Cartões → Cartões de crédito → Agendamentos** | Abrir a agenda para programar receitas e despesas únicas, semanais, mensais ou anuais. |
| **Usuários** | Cadastrar e consultar acessos. Disponível apenas para o titular. |
| **Minha conta** | Editar o nome de exibição, configurar a chave individual do Gemini e acessar **Backup e segurança**. |

### Como interpretar os números

- **Período anual** inclui o mês selecionado e os 11 anteriores. Ao escolher setembro de 2026, por exemplo, a janela vai de outubro de 2025 a setembro de 2026. A comparação usa os 12 meses imediatamente anteriores.
- **Saldo em conta** começa no fechamento anterior. Soma receitas, ajustes e resgates e desconta despesas e depósitos no cofrinho. Transferências internas se anulam no consolidado. Correções retroativas afetam os saldos seguintes.
- **Cartões** seguem o regime de caixa. A compra compromete o limite e a despesa entra no fluxo quando a fatura é paga. Compras no dia do fechamento entram na próxima fatura. Juros do rotativo e multas não são estimados.
- **Agendamentos** usam o horário de São Paulo. O backend verifica pendências a cada minuto e ao carregar a carteira. Uma regra do dia 31 usa o último dia dos meses curtos e depois volta ao dia original. Cancelar a regra preserva o histórico.
- **Metas** usam o valor guardado informado manualmente. Atualizar uma meta não movimenta dinheiro. Os orçamentos sinalizam o consumo a partir de 80% do limite.

O aplicativo registra operações para controle pessoal. Não envia pagamentos, ordens de investimento ou instruções ao banco.

### Cofrinho e investimentos

Cada depósito tem data, principal e percentual do CDI próprios. O backend consulta a [série 12 do Banco Central](https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados?formato=json&dataInicial=02/01/2025&dataFinal=06/01/2025) por intervalo de datas e guarda as taxas no PostgreSQL. Se faltar uma taxa necessária, o painel indica a pendência e suspende o resgate até completar o histórico.

O cálculo capitaliza em dias úteis e usa dias corridos para IOF e IR. No resgate, os lotes mais antigos saem primeiro. O principal retorna à conta e somente os juros líquidos entram como receita. A simulação usa uma taxa anual constante e não altera o saldo.

Em **Investimentos → Carteira**, informe quantidade, preço médio unitário e valor atual total. As cotações são manuais. O cofrinho já entra no patrimônio consolidado. O rebalanceamento estima aportes por classe sem exigir a venda de ativos.

## Configuração

| Serviço | Endereço local |
| --- | --- |
| Frontend | `http://127.0.0.1:3000` |
| API | `http://127.0.0.1:8080/api` |
| PostgreSQL gerenciado pelo projeto | `127.0.0.1:55432` |

O React encaminha chamadas de `/api` ao Spring Boot. O inicializador procura o Maven do NetBeans 21 ou `mvn.cmd` no `PATH`. Se o JDK ou o PostgreSQL estiverem em outro diretório, ajuste as variáveis no mesmo terminal antes de iniciar.

| Variável | Finalidade |
| --- | --- |
| `JAVA21_HOME` | Diretório do JDK 21. Tem prioridade sobre a instalação detectada e `JAVA_HOME`. |
| `PG_BIN` | Pasta com `initdb.exe` e `pg_ctl.exe`. O padrão é `C:\Program Files\PostgreSQL\16\bin`. |
| `FINANCE_DATA` | Diretório da instância local. O padrão é `.local/` na raiz do projeto. |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Conexão JDBC com um PostgreSQL administrado separadamente. |
| `GEMINI_MODEL` | Modelo opcional. O padrão configurado é `gemini-3.1-flash-lite`. |

Com `DB_URL` definida, o inicializador não cria, inicia ou encerra o PostgreSQL. Use um banco dedicado. A aplicação executa os scripts de inicialização e precisa de permissão para criar tabelas e schemas.

### Usuários e privacidade

O titular cria novas contas em **Usuários**. O usuário 1 utiliza o schema `public` para as finanças. Os demais recebem schemas `finance_<id>` com carteiras independentes. As senhas usam PBKDF2 com salt individual. A sessão expira após 30 minutos de inatividade e não há recuperação de senha por e-mail.

A pasta `.local/` contém os dados e a senha gerada para o PostgreSQL. Preserve essa pasta e mantenha o servidor restrito ao computador local. Não inclua chaves, senhas, extratos reais ou backups no Git.

### Análise financeira e Gemini

**Gerar diagnóstico local** funciona sem chave. O Java calcula a pontuação, os alertas e os aportes. O índice combina equilíbrio financeiro, taxa de poupança e cobertura da reserva. Sem receita, a taxa de poupança fica indisponível.

| Pontuação | Classificação |
| --- | --- |
| 0–29 | Crítico |
| 30–54 | Atenção |
| 55–79 | Saudável |
| 80–100 | Excelente |

A análise mensal compara as cinco maiores categorias de despesa com a média dos três meses anteriores. Na anual, a diferença entre os dois períodos de 12 meses é dividida por 12 para mostrar o aumento médio mensal. O aumento não representa economia garantida.

Para usar **Analisar com Gemini**, abra **Minha conta → Gemini**, cole uma chave do [Google AI Studio](https://aistudio.google.com/apikey) e clique em **Salvar chave**. Cada usuário pode substituir ou remover a própria chave. O primeiro pedido externo verifica se a credencial é aceita. Remover a chave do aplicativo preserva os relatórios e não a revoga no Google.

A chave fica criptografada com AES-256-GCM no cadastro do usuário no PostgreSQL. A chave de criptografia é derivada da senha de login com PBKDF2 e um salt específico para essa finalidade. A interface recebe apenas o estado da configuração. O backup financeiro não inclui credenciais. Ao restaurar em uma instalação nova, configure a integração novamente.

A antiga variável compartilhada GEMINI_API_KEY deixou de ser usada. Não há migração automática. Revogue chaves expostas e crie uma nova para cada conta.

A chamada exige confirmação e envia indicadores agregados, sem nomes, descrições, datas, categorias de gastos ou valores monetários. Consulte os [termos](https://ai.google.dev/gemini-api/terms) e os [preços](https://ai.google.dev/gemini-api/docs/pricing) antes de ativar.

O histórico separa usuários, períodos, modos mensal e anual e origens local e IA. Dados idênticos reutilizam o diagnóstico salvo. Mudanças nas métricas, no modelo ou na versão do prompt podem gerar nova chamada. As sugestões têm caráter educativo.

## Importação de extratos

Em **Lançamentos**, clique em **Importar extrato**, selecione a conta, escolha o arquivo e clique em **Revisar extrato**. Confira categorias, duplicatas e transferências entre contas próprias antes de confirmar. A prévia não altera o saldo.

| Formato | Requisitos |
| --- | --- |
| CSV | Cabeçalho com Data, Descrição e Valor. Aceita UTF-8 ou Windows-1252 e separação por ponto e vírgula, vírgula ou tabulação. |
| OFX | Movimentos bancários com `STMTTRN`. O identificador `FITID` ajuda a distinguir operações semelhantes. |
| PicPay | CSV original ou PDF textual da conta no modelo A4 compatível, sem senha, com até 150 páginas. PDFs digitalizados não têm suporte. |

Cada arquivo pode ter até **4 MiB e 1.000 movimentos**. Exemplo de CSV com dados fictícios e despesas negativas.

```csv
Data;Descrição;Valor
01/12/2026;Pagamento;2600,00
02/12/2026;Mercado;-123,45
```

Sem identificador bancário, transações idênticas na mesma conta e data podem ser agrupadas. No PicPay, a comparação entre CSV e PDF usa data, hora, tipo, valor e os primeiros 50 caracteres da contraparte. Prefira o CSV para preservar nomes completos. Depósitos e resgates do cofrinho aparecem desmarcados. Selecioná-los cria lançamentos comuns e não altera a reserva.

## Backup e restauração

Abra a engrenagem ao lado do seu nome. Em **Minha conta → Backup e segurança**, confirme a senha de acesso e escolha uma frase de 12 a 128 caracteres. O arquivo `.mfb` protege a carteira com AES-256-GCM e PBKDF2-HMAC-SHA256. O limite é de 24 MiB antes da criptografia. Cadastros de usuários, credenciais e chaves de API ficam de fora.

**A restauração substitui a carteira inteira do usuário conectado.** Faça um backup do estado atual antes de continuar.

1. Entre com o mesmo e-mail usado na exportação.
2. Escolha **Restaurar**, selecione o arquivo e informe a senha de acesso e a frase original.
3. Confira as quantidades exibidas e digite `RESTAURAR` para confirmar.

Guarde a frase separadamente. O sistema não consegue recuperá-la. Após a restauração, a agenda volta a processar as regras pendentes do arquivo.

## Desenvolvimento

| Caminho | Responsabilidade |
| --- | --- |
| [frontend/src](frontend/src) | Interface React, componentes, integração HTTP e testes de tela. |
| [backend/src/main/java/br/com/financeiro](backend/src/main/java/br/com/financeiro) | API REST, regras financeiras, autenticação e integrações. |
| [backend/src/main/resources](backend/src/main/resources) | Configuração, scripts SQL e esquema JSON do diagnóstico. |
| [backend/src/test](backend/src/test) | Testes do backend. |
| [dev.cjs](dev.cjs) | Inicialização e encerramento dos serviços locais. |

### Testes e compilação

Execute na raiz, com JDK 21, `mvn.cmd` e npm disponíveis no terminal. O inicializador pula os testes Java. Execute-os separadamente antes do commit.

```powershell
mvn.cmd -f backend/pom.xml test
npm.cmd --prefix frontend test -- --watchAll=false --runInBand
npm.cmd --prefix frontend run build
```

Se ainda não iniciou a aplicação, instale as dependências do frontend com `npm.cmd --prefix frontend ci` antes dos testes.

### API local

As rotas usam o prefixo `/api`. A autenticação usa cookie de sessão HttpOnly. O [cliente HTTP](frontend/src/ledger.ts) envia `X-Finance-App: 1` nas mutações e `X-Finance-User` com o ID da sessão autenticada.

| Método e rota | Uso |
| --- | --- |
| `GET /auth/session` | Consultar a sessão e o estado do primeiro acesso. |
| `POST /auth/login` e `POST /auth/logout` | Iniciar ou encerrar a sessão. |
| `GET /entries?month=2026-12&annual=true` | Consultar os 12 meses até dezembro de 2026. Omita `annual` para consultar o mês. |
| `POST /entries` | Criar um lançamento. |
| `PUT /entries/{id}?version=0` e `DELETE /entries/{id}?version=0` | Alterar ou remover a versão consultada. Conflitos de versão retornam HTTP 409. |
| `GET /savings/history?month=2026-12` | Consultar a posição do cofrinho com o histórico de CDI. |
| `GET /savings/yield?month=2026-12&cdiAnual=0.1115` | Simular o rendimento com taxa anual de 11,15%. |
| `GET /reports` e `POST /reports` | Consultar ou gerar diagnósticos. Use `?annual=true` para o histórico anual. |

Exemplo de corpo para `POST /entries` na conta principal.

```json
{
  "date": "2026-12-02",
  "category": "Supermercado",
  "description": "Compras da semana",
  "value": "123,45",
  "accountId": 0
}
```

O extrato e os saldos de `/entries` usam centavos. A posição do CDI, a simulação e os relatórios financeiros usam reais. Para gerar uma análise local, envie `{"periodo":"2026-12","origem":"LOCAL"}` a `POST /reports`.

### Solução de problemas

| Sintoma | Como resolver |
| --- | --- |
| O PowerShell bloqueia `npm.ps1` | Use `npm.cmd run dev` na raiz. |
| Porta ocupada | Confira se outra instância está aberta nas portas 3000, 8080 ou 55432. |
| Java ou PostgreSQL não encontrado | Revise `JAVA21_HOME`, `PG_BIN` e a disponibilidade de `mvn.cmd`. |
| Uma mudança no Java não aparece | Encerre com **Ctrl + C** e execute `npm.cmd run dev` novamente para recompilar. |

## Colaboradores

[José Henrique](https://github.com/josehenriquepg)
