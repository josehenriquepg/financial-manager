package br.com.financeiro;

import jakarta.servlet.http.HttpServletRequest;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
@RequestMapping("/api/backup")
class Backup {
    // Ordem respeita as chaves estrangeiras. Dados de acesso e outros schemas ficam fora do arquivo.
    private static final List<String> TABELAS=List.of("bank_account","bank_change","ledger_entry",
        "savings_movement","savings_goal","cdi_daily","investment_asset","allocation_target",
        "financial_report","credit_card","card_charge","card_item","financial_plan","schedule","statement_link");
    private static final int LIMITE=24*1024*1024;
    private static final SecureRandom ALEATORIO=new SecureRandom();
    private final JdbcClient db;
    Backup(JdbcClient db){this.db=db;}
    record Pedido(String password,String key,String file,String confirm){}
    record Arquivo(String file){}
    record Resumo(int entries,int accounts,int schedules){}

    /** Exige novamente a senha de login, além da frase usada para cifrar o arquivo. */
    private String autorizar(Pedido p,HttpServletRequest req){
        var usuario=Sessao.atual(req);
        Sessao.limite();
        if(p.password()==null||p.password().length()>128||!db.sql("SELECT salt,senha FROM public.finance_user WHERE id=?")
            .param(usuario.id()).query((rs,i)->MessageDigest.isEqual(rs.getBytes(2),
                Sessao.derivar(p.password(),rs.getBytes(1)))).single())
            throw new IllegalArgumentException("Senha de acesso incorreta.");
        if(p.key()==null||p.key().isBlank()||p.key().length()<12||p.key().length()>128)
            throw new IllegalArgumentException("Use uma frase de backup de 12 a 128 caracteres.");
        return usuario.email();
    }

    /** Autentica conteúdo, formato e e-mail; sal e nonce são novos em cada exportação. */
    static byte[] transformar(int modo,byte[] dados,String chave,String email){
        try{
            byte[] sal=new byte[16],nonce=new byte[12];
            boolean cifrar=modo==Cipher.ENCRYPT_MODE;
            if(cifrar){ALEATORIO.nextBytes(sal);ALEATORIO.nextBytes(nonce);}
            else{
                if(dados.length<44)throw new GeneralSecurityException();
                System.arraycopy(dados,0,sal,0,16);System.arraycopy(dados,16,nonce,0,12);
            }
            var aes=Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(modo,new SecretKeySpec(Sessao.derivar(chave,sal),"AES"),new GCMParameterSpec(128,nonce));
            aes.updateAAD(("financeiro-v1:"+email).getBytes(UTF_8));
            if(!cifrar)return aes.doFinal(dados,28,dados.length-28);
            return java.nio.ByteBuffer.allocate(44+dados.length).put(sal).put(nonce).put(aes.doFinal(dados)).array();
        }catch(GeneralSecurityException ex){throw invalido();}
    }

    private static IllegalArgumentException invalido(){
        return new IllegalArgumentException("Arquivo inválido, e-mail diferente ou frase de backup incorreta.");
    }

    /** Lê uma única fotografia consistente do PostgreSQL e cifra antes de enviar. */
    @PostMapping("/export") @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Arquivo exportar(@RequestBody Pedido p,HttpServletRequest req) throws IOException {
        String email=autorizar(p,req);
        var bytes=new ByteArrayOutputStream();
        var out=new DataOutputStream(bytes);
        for(String tabela:TABELAS){
            byte[] json=db.sql("SELECT coalesce(jsonb_agg(t),'[]'::jsonb)::text FROM "+tabela+" t")
                .query(String.class).single().getBytes(UTF_8);
            out.writeUTF(tabela);out.writeInt(json.length);out.write(json);
            if(bytes.size()>LIMITE)throw new IllegalArgumentException("Backup acima de 24 MiB.");
        }
        return new Arquivo(Base64.getEncoder().encodeToString(transformar(Cipher.ENCRYPT_MODE,bytes.toByteArray(),p.key(),email)));
    }

    /** Confere autenticação e estrutura completa antes de aceitar qualquer alteração. */
    private Map<String,String> abrir(Pedido p,HttpServletRequest req){
        String email=autorizar(p,req);
        if(p.file()==null||p.file().length()>34*1024*1024)throw invalido();
        try{
            var in=new DataInputStream(new ByteArrayInputStream(transformar(Cipher.DECRYPT_MODE,
                Base64.getDecoder().decode(p.file()),p.key(),email)));
            var conteudo=new LinkedHashMap<String,String>();
            for(String tabela:TABELAS){
                if(!tabela.equals(in.readUTF()))throw invalido();
                int n=in.readInt();
                if(n<2||n>in.available())throw invalido();
                conteudo.put(tabela,new String(in.readNBytes(n),UTF_8));
            }
            if(in.available()!=0)throw invalido();
            return conteudo;
        }catch(IOException|IllegalArgumentException ex){throw invalido();}
    }

    /** Mostra contagens sem gravar dados. */
    @PostMapping("/preview")
    Resumo conferir(@RequestBody Pedido p,HttpServletRequest req){
        var dados=abrir(p,req);
        return db.sql("SELECT jsonb_array_length(?::jsonb),jsonb_array_length(?::jsonb),jsonb_array_length(?::jsonb)")
            .params(dados.get("ledger_entry"),dados.get("bank_account"),dados.get("schedule"))
            .query((rs,i)->new Resumo(rs.getInt(1),rs.getInt(2),rs.getInt(3))).single();
    }

    /** Restaura por transação, sem executar SQL do arquivo e sem alterar credenciais. */
    @PostMapping("/restore") @Transactional
    public Map<String,Boolean> restaurar(@RequestBody Pedido p,HttpServletRequest req){
        if(!"RESTAURAR".equals(p.confirm()))throw new IllegalArgumentException("Confirme a substituição.");
        var dados=abrir(p,req);
        db.sql("TRUNCATE "+String.join(",",TABELAS)+" RESTART IDENTITY").update();
        for(String tabela:TABELAS){
            String campos=db.sql("""
                SELECT string_agg(quote_ident(column_name),',' ORDER BY ordinal_position)
                FROM information_schema.columns WHERE table_schema=current_schema()
                AND table_name=? AND is_generated='NEVER'
                """).param(tabela).query(String.class).single();
            db.sql("INSERT INTO "+tabela+" ("+campos+") OVERRIDING SYSTEM VALUE SELECT "+campos+
                " FROM jsonb_populate_recordset(NULL::"+tabela+",?::jsonb)").param(dados.get(tabela)).update();
            if(Set.of("bank_account","bank_change","savings_movement","credit_card","card_charge","card_item").contains(tabela)){
                long proximo=db.sql("SELECT greatest(coalesce(max(id),0),0)+1 FROM "+tabela).query(Long.class).single();
                db.sql("ALTER TABLE "+tabela+" ALTER COLUMN id RESTART WITH "+proximo).update();
            }
        }
        if(!db.sql("SELECT EXISTS(SELECT 1 FROM bank_account WHERE id=0)").query(Boolean.class).single())throw invalido();
        return Map.of("ok",true);
    }
}
