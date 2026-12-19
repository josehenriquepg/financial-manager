const fs = require('node:fs');
const path = require('node:path');
const { spawn, execFileSync } = require('node:child_process');
const { randomBytes } = require('node:crypto');
const { setTimeout: delay } = require('node:timers/promises');
const { createServer } = require('node:net');

const env = process.env;
// Não repassa a antiga chave compartilhada a nenhum processo filho.
delete env.GEMINI_API_KEY;
const local = path.resolve(env.FINANCE_DATA || '.local');
const data = path.join(local, 'data');
const pg = name => path.join(env.PG_BIN || 'C:/Program Files/PostgreSQL/16/bin', name + '.exe');
const backend = path.resolve('backend');
const frontend = path.resolve('frontend');
const children = [];
let ownsDatabase = false;
let stopping = false;

function stop(code) {
  if (stopping) return;
  stopping = true;
  for (const child of children) child.kill();
  if (ownsDatabase) {
    try {
      execFileSync(pg('pg_ctl'), ['stop','-D',data,'-m','fast','-w'], {stdio:'inherit'});
    } catch { code = 1; }
  }
  process.exit(code);
}
process.on('SIGINT', () => stop(0));
process.on('SIGTERM', () => stop(0));
if (process.send) process.on('message', m => { if (m === 'stop') stop(0); });

function launch(command, args, cwd, variables) {
  const child = spawn(command, args, {cwd, stdio:'inherit', env:variables});
  children.push(child);
  child.on('error', err => { console.error(err.message); stop(1); });
  child.on('exit', code => stop(code ?? 1));
}

function checkPort(port) {
  return new Promise((resolve,reject) => {
    const server = createServer();
    server.on('error', () => reject(new Error('Porta ocupada: ' + port)));
    server.listen(port,'127.0.0.1', () => server.close(resolve));
  });
}

function database() {
  if (env.DB_URL) return;
  fs.mkdirSync(local,{recursive:true});
  const secret = path.join(local,'password');
  if (!fs.existsSync(secret) && !fs.existsSync(data))
    fs.writeFileSync(secret,randomBytes(32).toString('hex'),{flag:'wx',mode:0o600});
  env.DB_PASSWORD = fs.readFileSync(secret,'utf8').trim();
  env.DB_USER = 'finance';
  env.DB_URL = 'jdbc:postgresql://127.0.0.1:55432/postgres';
  if (!fs.existsSync(path.join(data,'PG_VERSION'))) {
    execFileSync(pg('initdb'),['-D',data,'-U','finance','-A','scram-sha-256',
      '--pwfile='+secret,'-E','UTF8','--locale=C'],{stdio:'inherit'});
  }
  execFileSync(pg('pg_ctl'),['start','-D',data,'-l',path.join(local,'postgres.log'),
    '-o','-h 127.0.0.1 -p 55432','-w'],{stdio:'inherit'});
  ownsDatabase = true;
}

async function main() {
  for (const port of env.DB_URL ? [8080,3000] : [8080,3000,55432]) await checkPort(port);
  const installed = 'C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot';
  const home = env.JAVA21_HOME || (fs.existsSync(installed) ? installed : env.JAVA_HOME);
  if (!home) throw new Error('Configure JAVA21_HOME com o caminho do JDK 21.');
  const bundled = 'C:/Program Files/NetBeans-21/netbeans/java/maven/bin/mvn.cmd';
  const mvn = fs.existsSync(bundled) ? '"' + bundled + '"' : 'mvn.cmd';
  const client = {...env,HOST:'127.0.0.1',PORT:'3000',BROWSER:'none'};
  for (const key of Object.keys(client)) {
    if (/^(APP_ENCRYPTION_KEY|DB_|SPRING_DATASOURCE_|GEMINI_|OPENAI_|BRAPI_|JWT_)|^REACT_APP_.*(SECRET|TOKEN|PASSWORD|API_KEY)/i.test(key)) delete client[key];
  }
  const run = (cmd,cwd) => execFileSync(cmd,{cwd,shell:true,stdio:'inherit',
    env:cwd===frontend ? client : {...env,JAVA_HOME:home}});
  if (!fs.existsSync(path.join(frontend,'node_modules/react-scripts/scripts/start.js')))
    run('npm.cmd ci',frontend);
  run(mvn + ' -q -DskipTests package',backend);
  database();
  launch(path.join(home,'bin/java.exe'),['-jar','target/financial-manager-1.0.0.jar','--server.port=8080'],backend,env);
  for (let i=0;i<240;i++) {
    await delay(500);
    const response = await fetch('http://127.0.0.1:8080/api/auth/session').catch(()=>null);
    if (response?.ok) {
      launch(process.execPath,['node_modules/react-scripts/scripts/start.js'],frontend,client);
      return;
    }
  }
  throw new Error('A API não iniciou em 120 segundos.');
}
main().catch(error => { console.error(error.message); stop(1); });


