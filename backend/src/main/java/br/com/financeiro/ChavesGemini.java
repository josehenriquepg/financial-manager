package br.com.financeiro;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.ByteBuffer;
import java.security.*;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
class ChavesGemini {
    private final JdbcClient db;
    private final HttpServletRequest req;
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final String ATRIBUTO="gemini.wrappingKey";

    ChavesGemini(JdbcClient db,HttpServletRequest req){this.db=db;this.req=req;}

    /** Deriva uma chave de sessão com finalidade distinta do hash de autenticação. */
    static void iniciar(HttpServletRequest req,String senha,byte[] salt){
        byte[] contexto="financeiro/gemini/v1".getBytes(UTF_8);
        byte[] separado=ByteBuffer.allocate(contexto.length+salt.length).put(contexto).put(salt).array();
        var bytes=Sessao.derivar(senha,separado);
        try{req.getSession().setAttribute(ATRIBUTO,new SecretKeySpec(bytes,"AES"));}
        finally{Arrays.fill(bytes,(byte)0);}
    }

    /** O identificador vem exclusivamente da sessão autenticada. */
    private long titular(){return Sessao.atual(req).id();}

    private SecretKeySpec segredo(){
        if(req.getSession(false).getAttribute(ATRIBUTO) instanceof SecretKeySpec chave)return chave;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Entre novamente para configurar o Gemini.");
    }

    /** Vincula cada credencial à conta e autentica o conteúdo com um nonce novo por gravação. */
    static byte[] transformar(byte[] dados,SecretKeySpec chave,long id,boolean gravar){
        byte[] nonce=new byte[12];
        if(gravar)RANDOM.nextBytes(nonce);
        else{
            if(dados.length<28)throw new IllegalStateException("Credencial inválida. Substitua a chave em Minha conta.");
            System.arraycopy(dados,0,nonce,0,12);
        }
        try{
            var cifra=Cipher.getInstance("AES/GCM/NoPadding");
            cifra.init(gravar?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,chave,new GCMParameterSpec(128,nonce));
            cifra.updateAAD(ByteBuffer.allocate(8).putLong(id).array());
            if(!gravar)return cifra.doFinal(dados,12,dados.length-12);
            return ByteBuffer.allocate(dados.length+28).put(nonce).put(cifra.doFinal(dados)).array();
        }catch(GeneralSecurityException ex){
            throw new IllegalStateException("Não foi possível acessar a chave. Configure-a novamente em Minha conta.");
        }
    }

    boolean configurada(){
        return db.sql("SELECT gemini_secret IS NOT NULL FROM public.finance_user WHERE id=?")
            .param(titular()).query(Boolean.class).single();
    }

    void salvar(String valor){
        if(valor==null||!valor.strip().matches("[A-Za-z0-9._-]{20,256}"))
            throw new IllegalArgumentException("Confira a chave do Gemini e cole o valor completo.");
        long id=titular();
        byte[] cifrado=transformar(valor.strip().getBytes(UTF_8),segredo(),id,true);
        db.sql("UPDATE public.finance_user SET gemini_secret=? WHERE id=?").params(cifrado,id).update();
    }

    void remover(){
        db.sql("UPDATE public.finance_user SET gemini_secret=NULL WHERE id=?").param(titular()).update();
    }

    /** Só abre a credencial para uma análise externa solicitada e sem resultado em cache. */
    String obter(){
        long id=titular();
        var bytes=db.sql("SELECT gemini_secret FROM public.finance_user WHERE id=? AND gemini_secret IS NOT NULL")
            .param(id).query((rs,i)->rs.getBytes(1)).optional()
            .orElseThrow(()->new IllegalStateException("Configure o Gemini em Minha conta."));
        var aberto=transformar(bytes,segredo(),id,false);
        try{return new String(aberto,UTF_8);}
        finally{Arrays.fill(aberto,(byte)0);}
    }
}

@RestController
@RequestMapping("/api/me")
class MinhaConta {
    private final ChavesGemini chaves;
    private final JdbcClient db;
    MinhaConta(ChavesGemini chaves,JdbcClient db){this.chaves=chaves;this.db=db;}
    record Perfil(String nome){}
    record Credencial(String chave){
        @Override public String toString(){return "Credencial protegida";}
    }
    record Estado(boolean configurada){}

    /** Altera o nome de exibição e conserva o e-mail que identifica os backups. */
    @PutMapping
    Sessao.Usuario atualizar(@RequestBody Perfil perfil,HttpServletRequest req){
        var nome=perfil.nome()==null?"":perfil.nome().strip();
        if(nome.isEmpty()||nome.length()>80)throw new IllegalArgumentException("Informe o nome com até 80 caracteres.");
        var atual=Sessao.atual(req);
        db.sql("UPDATE public.finance_user SET nome=? WHERE id=?").params(nome,atual.id()).update();
        var novo=new Sessao.Usuario(atual.id(),nome,atual.email());
        req.getSession(false).setAttribute("usuario",novo);
        return novo;
    }

    @GetMapping("/gemini")
    Estado estado(){return new Estado(chaves.configurada());}

    @PutMapping("/gemini")
    Estado salvar(@RequestBody Credencial dados){chaves.salvar(dados.chave());return new Estado(true);}

    @DeleteMapping("/gemini")
    Estado remover(){chaves.remover();return new Estado(false);}
}
