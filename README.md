[🇧🇷 Português](#-português) | [🇺🇸 English](#-english)

# Meu Financeiro

## 🇧🇷 Português

[**Abrir demonstração online**](https://josehenriquepg.github.io/financial-manager/)

A demonstração no GitHub Pages é estática. Usa dados fictícios no `localStorage` deste navegador, sem servidor de aplicação, banco de dados ou chamadas ao Gemini. Use **Restaurar dados originais** para desfazer as alterações. Evite inserir dados pessoais. A versão local completa usa a API Java, PostgreSQL e, opcionalmente, o Gemini. Importação de extratos, usuários e backups estão disponíveis na versão local.

### Visão geral

Meu Financeiro é uma aplicação local de finanças pessoais. Reúne movimentações bancárias, faturas e investimentos para mostrar quanto sobrou no período, quais despesas aumentaram e por quantos meses a reserva cobre os gastos médios.

### Telas do sistema

[![Visão geral com fluxo de caixa e taxa de poupança](docs/images/financial-manager.png)](docs/images/financial-manager.png)

<table>
  <tr><th width="50%">Investimentos</th><th width="50%">Análise financeira</th></tr>
  <tr>
    <td><a href="docs/images/financial-manager-investimentos.png"><img src="docs/images/financial-manager-investimentos.png" alt="Distribuição da carteira e reserva de emergência" width="100%"></a></td>
    <td><a href="docs/images/financial-manager-analise.png"><img src="docs/images/financial-manager-analise.png" alt="Diagnóstico mensal de saúde financeira" width="100%"></a></td>
  </tr>
</table>

*Telas com dados fictícios. Clique para ampliar.*

### Funcionalidades

- **Fluxo de caixa** — Consulte o mês selecionado ou os 12 meses encerrados nele. O saldo final de cada mês passa a ser o saldo inicial do seguinte.
- **Lançamentos** — Cadastre, pesquise e edite movimentações. Revise extratos CSV, OFX ou PDF com texto do PicPay antes de importar. Limite de 4 MiB e 1.000 movimentos por arquivo.
- **Contas e cartões** — Transfira valores, concilie saldos e acompanhe limites, parcelas, faturas, estornos e agendamentos.
- **Planejamento** — Defina limites por categoria, acompanhe metas financeiras e compare a alocação da carteira com os percentuais desejados.
- **Cofrinho** — Consulte o CDI diário do Banco Central, simule rendimentos e acompanhe o principal, o IOF e o IR por aporte.
- **Análise financeira** — Compare diagnósticos mensais ou anuais, identifique gastos recorrentes e consulte sugestões de aportes. O diagnóstico local funciona sem chave de API.
- **Usuários e backup** — O titular cadastra usuários com dados financeiros separados. Cada usuário pode exportar e restaurar sua carteira em um arquivo criptografado `.mfb`.

### Cotações e rendimento do cofrinho

Em **Investimentos → Carteira**, informe o ticker e a quantidade. Ao abrir a carteira, o sistema consulta os preços em reais e recalcula o valor das posições, o retorno e o lucro ou prejuízo. Use **Atualizar Cotações** para repetir a consulta e confira o horário da última atualização.

| Ativo | Exemplos de ticker | Fonte |
| --- | --- | --- |
| Ações, FIIs e ETFs da B3 | `PETR4`, `HGLG11`, `BOVA11` | Yahoo Finance |
| Criptomoedas com par em reais | `BTC`, `ETH` | Binance |

As consultas dispensam chave de API. O backend reutiliza preços por até cinco minutos. Se uma cotação falhar, a carteira mantém o valor anterior e indica o ticker afetado. A demonstração simula variações no navegador.

**CDI pendente.** A consulta à série 12 do Banco Central inclui dez dias anteriores à primeira data ausente. Para cada dia útil sem índice, o cofrinho estima o rendimento com a última taxa oficial dos dez dias anteriores ou aplica rendimento zero se não houver taxa recente. O saldo aparece como estimado e os resgates ficam pausados até a confirmação dos índices.

### Aplicativo instalável (PWA)

Quando o navegador oferecer a instalação, clique em **Instalar App** no cabeçalho. O aplicativo abre em janela própria e usa a mesma identidade visual do [favicon](frontend/public/favicon.svg).

O [service worker](frontend/public/sw.js) guarda a interface e os arquivos estáticos da versão de produção para uso offline após o primeiro acesso. A demonstração usa dados do navegador. Na versão completa, login e operações financeiras continuam dependendo da API. As respostas da API ficam fora do cache.

### Tecnologias e arquitetura

| Camada | Implementação |
| --- | --- |
| [Interface](frontend/src) | React 18, TypeScript e React Scripts. O [proxy de desenvolvimento](frontend/src/setupProxy.js) encaminha `/api` para a aplicação Java. |
| [API REST](backend/src/main/java/br/com/financeiro) | Java 21, Spring Boot 4.1.1 e Maven. Centraliza regras financeiras, autenticação e integrações. Apache PDFBox extrai texto de extratos PDF. |
| [Persistência](backend/src/main/resources) | PostgreSQL via Spring Data JPA (Hibernate). Scripts SQL inicializam as tabelas. O titular usa o esquema `public` e os demais usuários usam `finance_<id>`. |

#### Estrutura do backend

A API REST segue três camadas. O controller encaminha a requisição ao serviço, que consulta o repositório quando precisa acessar o banco.

| Pacote | Responsabilidade |
| --- | --- |
| [`controller`](backend/src/main/java/br/com/financeiro/controller) | Mapeia as rotas HTTP, recebe os dados das requisições e retorna respostas e códigos de erro. |
| [`service`](backend/src/main/java/br/com/financeiro/service) | Valida regras de negócio, calcula saldos e rendimentos e coordena transações e integrações externas. |
| [`repository`](backend/src/main/java/br/com/financeiro/repository) | Interfaces `JpaRepository` usam SQL nativo em blocos de texto Java com `@Query(nativeQuery = true)`, parâmetros nomeados via `@Param` e `@Modifying` nas gravações. JDBC auxilia na criação dos esquemas. |

[FinanceApplication.java](backend/src/main/java/br/com/financeiro/FinanceApplication.java) inicia o Spring Boot. [UsuarioBanco.java](backend/src/main/java/br/com/financeiro/UsuarioBanco.java) configura o pool de conexões e seleciona o esquema de cada usuário. Os [testes do backend](backend/src/test/java/br/com/financeiro/service) seguem a estrutura do pacote de serviços.

### Segurança e migração

- **Acesso** — O servidor identifica o usuário pela sessão e seleciona o esquema correspondente. O cookie `FINANCE_SESSION` usa `HttpOnly` e `SameSite=Strict`. A sessão expira após 15 minutos de inatividade.
- **Senhas** — O backend aplica BCrypt com custo 12 ao valor derivado por PBKDF2-HMAC-SHA256. A inicialização atualiza hashes legados automaticamente.
- **Dados em repouso** — AES-256-GCM protege campos selecionados, como nomes de contas e cartões, descrições de lançamentos, dados de investimentos e chaves do Gemini. Cada gravação usa um novo nonce aleatório.
- **Backups** — Os arquivos `.mfb` usam uma chave derivada da frase de backup. O sistema verifica a integridade com AES-GCM antes de restaurar.

### Execução local

O [inicializador](dev.cjs) utiliza **Windows e PowerShell**. Instale Node.js 20 ou superior com npm, JDK 21, Maven e os binários do PostgreSQL 16. Se já clonou o projeto, abra o PowerShell na raiz do repositório.

```powershell
git clone https://github.com/josehenriquepg/financial-manager.git
cd financial-manager
```

**Antes da primeira inicialização com criptografia**, faça uma cópia do PostgreSQL existente. O backend migra os campos protegidos de cada esquema automaticamente. Se a base já foi criptografada, recupere a chave original antes de iniciar. Uma chave nova não recupera os dados.

O backend exige `APP_ENCRYPTION_KEY` com 32 bytes aleatórios em Base64. Para uma instalação sem chave, execute o bloco abaixo uma vez. Ele salva a chave no ambiente do usuário do Windows. Guarde uma cópia segura separada do banco e fora do Git.

```powershell
if (-not $env:APP_ENCRYPTION_KEY) {
    $env:APP_ENCRYPTION_KEY = [Environment]::GetEnvironmentVariable('APP_ENCRYPTION_KEY', 'User')
}
if (-not $env:APP_ENCRYPTION_KEY) {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $env:APP_ENCRYPTION_KEY = [Convert]::ToBase64String($bytes)
    [Environment]::SetEnvironmentVariable('APP_ENCRYPTION_KEY', $env:APP_ENCRYPTION_KEY, 'User')
}
```

Para iniciar o sistema, execute na raiz do projeto.

```powershell
npm.cmd run dev
```

Na primeira execução, o inicializador instala as dependências do frontend, prepara o PostgreSQL local na porta `55432` e compila a API. Quando a API responde na porta `8080`, o React inicia na porta `3000`.

1. Abra [http://127.0.0.1:3000](http://127.0.0.1:3000). Em uma instalação nova, cadastre o titular com nome, e-mail e senha de 10 a 128 caracteres.
2. Em **Contas e Cartões**, informe o saldo anterior ao primeiro lançamento que será importado. Em **Lançamentos → Importar extrato**, selecione a conta e revise os movimentos.
3. Para encerrar os serviços iniciados pelo projeto, pressione **Ctrl + C** no terminal.

### Configuração opcional

O inicializador lê as variáveis do ambiente e não carrega `.env` automaticamente. Se necessário, defina as variáveis no PowerShell antes de iniciar o projeto, por exemplo, `$env:JAVA21_HOME = 'C:\Java\jdk-21'`.

| Variável | Uso |
| --- | --- |
| `JAVA21_HOME` | Diretório do JDK 21. O inicializador também verifica uma instalação local e `JAVA_HOME`. |
| `PG_BIN` | Pasta dos executáveis do PostgreSQL. Padrão `C:\Program Files\PostgreSQL\16\bin`. |
| `FINANCE_DATA` | Diretório dos dados locais. Padrão `.local/`. |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Para usar um PostgreSQL existente, defina a URL JDBC, o usuário e a senha. Com `DB_URL`, o inicializador não cria a instância local. |
| `FINANCE_ALLOWED_ORIGINS` | Origens permitidas separadas por vírgula. Por padrão, `localhost` e `127.0.0.1` nas portas 3000 e 8080 via HTTP. |
| `FINANCE_COOKIE_SECURE` | Use `true` em HTTPS. O padrão `false` permite HTTP local. |
| `GEMINI_MODEL` | Modelo usado na análise opcional com Gemini. |

**Gemini.** Em **Minha conta → Gemini**, salve uma chave individual do [Google AI Studio](https://aistudio.google.com/apikey). Após confirmação, a aplicação envia indicadores agregados sem nomes, descrições ou valores monetários. O uso da API pode gerar [custos](https://ai.google.dev/gemini-api/docs/pricing).

**Restauração.** Em **Minha conta → Backup e segurança**, use o mesmo e-mail e a frase original do backup. A restauração substitui os dados financeiros atuais. O arquivo não inclui cadastros, senhas ou chaves de API.

### Build da demonstração

O [workflow do GitHub Pages](.github/workflows/deploy.yml) publica o frontend da branch `main` com `PUBLIC_URL=/financial-manager` e `REACT_APP_DEMO=true`. Em **Settings → Pages**, selecione **GitHub Actions**. Para testar sem backend, execute `$env:REACT_APP_DEMO='true'; npm.cmd --prefix frontend start` em uma sessão separada do PowerShell após instalar as dependências.

### Testes e compilação

Execute na raiz após a instalação das dependências. O inicializador pula os testes Java.

```powershell
mvn.cmd -f backend/pom.xml test
npm.cmd --prefix frontend test -- --watchAll=false --runInBand
npm.cmd --prefix frontend run build
```

[Voltar ao topo](#meu-financeiro)

---

## 🇺🇸 English

[**Open the live demo**](https://josehenriquepg.github.io/financial-manager/)

The GitHub Pages demo is static. It stores fictional data in this browser’s `localStorage` without an application server, database or Gemini requests. Select **Restaurar dados originais** to reset your changes. Avoid entering personal information. The full local version uses the Java API, PostgreSQL and optional live Gemini integration. Statement imports, user management and backups are available locally.

### Overview

Meu Financeiro is a local personal finance application. It brings bank transactions, credit card statements and investments together to show how much money is left at the end of a period, which expenses have increased and how many months of average spending the emergency fund covers.

### Screenshots

[![Overview with cash flow and savings rate](docs/images/financial-manager.png)](docs/images/financial-manager.png)

<table>
  <tr><th width="50%">Investments</th><th width="50%">Financial analysis</th></tr>
  <tr>
    <td><a href="docs/images/financial-manager-investimentos.png"><img src="docs/images/financial-manager-investimentos.png" alt="Portfolio allocation and emergency fund" width="100%"></a></td>
    <td><a href="docs/images/financial-manager-analise.png"><img src="docs/images/financial-manager-analise.png" alt="Monthly financial health report" width="100%"></a></td>
  </tr>
</table>

*Screenshots use fictional data. Click to enlarge.*

### Features

- **Cash flow** — Review a selected month or the 12 months ending in that month. Each closing balance carries forward as the next month’s opening balance.
- **Transactions** — Add, search and edit transactions. Preview CSV, OFX or text-based PicPay PDF statements before importing. Each file supports up to 4 MiB and 1,000 transactions.
- **Accounts and cards** — Transfer funds, reconcile balances and track credit limits, installments, bills, refunds and scheduled transactions.
- **Planning** — Set category budgets, track savings goals and compare the portfolio allocation with target percentages.
- **Savings pot** — View daily CDI rates from the Central Bank of Brazil, simulate returns and track principal, financial transaction tax (IOF) and income tax (IR) for each deposit.
- **Financial analysis** — Compare monthly or rolling 12-month reports, identify recurring expenses and review suggested contributions. Local reports require no API key.
- **Users and backups** — The owner can create users with separate financial records. Each user can export and restore their data using an encrypted `.mfb` file.

### Market quotes and savings returns

Under **Investimentos → Carteira**, enter the ticker and quantity. Opening the portfolio fetches prices in Brazilian reais and recalculates position values, returns, and profit or loss. Select **Atualizar Cotações** to refresh quotes and check the last update time.

| Asset | Example tickers | Source |
| --- | --- | --- |
| B3 stocks, real estate funds (FIIs), and ETFs | `PETR4`, `HGLG11`, `BOVA11` | Yahoo Finance |
| Cryptocurrencies with BRL trading pairs | `BTC`, `ETH` | Binance |

No API key is required. The backend caches prices for up to five minutes. If a quote fails, the portfolio retains the previous value and flags the affected ticker. The demo simulates price changes in the browser.

**Pending CDI rates.** The Central Bank of Brazil series 12 query includes ten days before the first missing date. For each business day without a published rate, the savings pot estimates returns using the latest official rate from the preceding ten days, or zero if none is available. The balance is marked as estimated and withdrawals remain paused until the missing rates are confirmed.

### Installable app (PWA)

When the browser offers installation, select **Instalar App** in the header. The app opens in a standalone window and shares its visual identity with the [favicon](frontend/public/favicon.svg).

The [service worker](frontend/public/sw.js) caches the production interface and static assets for offline access after the first visit. The demo uses browser data. In the full version, sign-in and financial operations still require the API. API responses are excluded from the cache.

### Technology and architecture

| Layer | Implementation |
| --- | --- |
| [Frontend](frontend/src) | React 18, TypeScript and React Scripts. The [development proxy](frontend/src/setupProxy.js) forwards `/api` requests to the Java application. |
| [REST API](backend/src/main/java/br/com/financeiro) | Java 21, Spring Boot 4.1.1 and Maven. Handles financial calculations, authentication and integrations. Apache PDFBox extracts text from PDF statements. |
| [Storage](backend/src/main/resources) | PostgreSQL via Spring Data JPA (Hibernate). SQL scripts initialize the tables. The owner uses the `public` schema and other users use `finance_<id>`. |

#### Backend structure

The REST API follows three layers. Each request flows from the controller to a service, which calls a repository when it needs database access.

| Package | Responsibility |
| --- | --- |
| [`controller`](backend/src/main/java/br/com/financeiro/controller) | Maps HTTP routes, receives request data and returns responses and error status codes. |
| [`service`](backend/src/main/java/br/com/financeiro/service) | Validates business rules, calculates balances and investment returns, and coordinates transactions and external integrations. |
| [`repository`](backend/src/main/java/br/com/financeiro/repository) | `JpaRepository` interfaces use native SQL in Java text blocks with `@Query(nativeQuery = true)`, named `@Param` bindings and `@Modifying` for writes. JDBC assists with schema setup. |

[FinanceApplication.java](backend/src/main/java/br/com/financeiro/FinanceApplication.java) starts Spring Boot. [UsuarioBanco.java](backend/src/main/java/br/com/financeiro/UsuarioBanco.java) configures the connection pool and selects each user’s database schema. [Backend tests](backend/src/test/java/br/com/financeiro/service) mirror the service package.

### Security and migration

- **Access** — The server identifies the user from the session and selects the corresponding schema. The `FINANCE_SESSION` cookie uses `HttpOnly` and `SameSite=Strict`. Sessions expire after 15 minutes of inactivity.
- **Passwords** — The backend applies BCrypt at cost 12 to a PBKDF2-HMAC-SHA256 derived value. Startup automatically upgrades legacy hashes.
- **Data at rest** — AES-256-GCM protects selected fields, including account and card names, transaction descriptions, investment details and Gemini keys. Each write uses a fresh random nonce.
- **Backups** — Each `.mfb` file uses a key derived from the backup passphrase. The application verifies integrity with AES-GCM before restoring data.

### Run locally

The [launcher](dev.cjs) targets **Windows and PowerShell**. Install Node.js 20 or later with npm, JDK 21, Maven and the PostgreSQL 16 binaries. If you already cloned the repository, open PowerShell in its root directory.

```powershell
git clone https://github.com/josehenriquepg/financial-manager.git
cd financial-manager
```

**Before the first startup with encryption enabled**, back up your existing PostgreSQL database. The backend automatically migrates protected fields in each schema. If the database is already encrypted, restore the original key before starting. A new key cannot recover the data.

The backend requires `APP_ENCRYPTION_KEY` containing 32 random bytes encoded in Base64. For an installation without a key, run the following block once. It persists the key in the Windows user environment. Keep a secure copy separate from the database and outside Git.

```powershell
if (-not $env:APP_ENCRYPTION_KEY) {
    $env:APP_ENCRYPTION_KEY = [Environment]::GetEnvironmentVariable('APP_ENCRYPTION_KEY', 'User')
}
if (-not $env:APP_ENCRYPTION_KEY) {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $env:APP_ENCRYPTION_KEY = [Convert]::ToBase64String($bytes)
    [Environment]::SetEnvironmentVariable('APP_ENCRYPTION_KEY', $env:APP_ENCRYPTION_KEY, 'User')
}
```

Start the application from the repository root.

```powershell
npm.cmd run dev
```

On first launch, the script installs frontend dependencies, sets up local PostgreSQL on port `55432` and builds the API. Once the API responds on port `8080`, React starts on port `3000`.

1. Open [http://127.0.0.1:3000](http://127.0.0.1:3000). On a fresh installation, register the owner with a name, email address and a password of 10–128 characters.
2. Under **Contas e Cartões**, enter the balance immediately before the first transaction you plan to import. Under **Lançamentos → Importar extrato**, select the account and review the transactions.
3. Press **Ctrl + C** in the terminal to stop the services started by the launcher.

### Optional configuration

The launcher reads environment variables and does not automatically load `.env` files. If needed, set variables in PowerShell before starting the application, for example, `$env:JAVA21_HOME = 'C:\Java\jdk-21'`.

| Variable | Purpose |
| --- | --- |
| `JAVA21_HOME` | JDK 21 directory. The launcher also checks a local installation and `JAVA_HOME`. |
| `PG_BIN` | PostgreSQL executable directory. Defaults to `C:\Program Files\PostgreSQL\16\bin`. |
| `FINANCE_DATA` | Local data directory. Defaults to `.local/`. |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | To use an existing PostgreSQL instance, set the JDBC URL, username and password. Setting `DB_URL` skips local database setup. |
| `FINANCE_ALLOWED_ORIGINS` | Comma-separated allowed origins. Defaults to HTTP on `localhost` and `127.0.0.1` at ports 3000 and 8080. |
| `FINANCE_COOKIE_SECURE` | Set to `true` over HTTPS. The default `false` allows local HTTP. |
| `GEMINI_MODEL` | Model used for optional Gemini analysis. |

**Gemini.** Save a personal [Google AI Studio](https://aistudio.google.com/apikey) key under **Minha conta → Gemini**. After confirmation, the application sends aggregate indicators without names, descriptions or monetary amounts. API usage may incur [charges](https://ai.google.dev/gemini-api/docs/pricing).

**Restoring data.** Under **Minha conta → Backup e segurança**, use the same email address and original backup passphrase. Restoring replaces current financial data. The file excludes user accounts, passwords and API keys.

### Demo build

The [GitHub Pages workflow](.github/workflows/deploy.yml) deploys the frontend from `main` with `PUBLIC_URL=/financial-manager` and `REACT_APP_DEMO=true`. Select **GitHub Actions** under **Settings → Pages**. To test without a backend, run `$env:REACT_APP_DEMO='true'; npm.cmd --prefix frontend start` in a separate PowerShell session after installing dependencies.

### Tests and build

Run these commands from the repository root after installing dependencies. The launcher skips Java tests.

```powershell
mvn.cmd -f backend/pom.xml test
npm.cmd --prefix frontend test -- --watchAll=false --runInBand
npm.cmd --prefix frontend run build
```

[Back to top](#meu-financeiro)
