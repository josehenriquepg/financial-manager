package br.com.financeiro.service;

import br.com.financeiro.repository.ChavesGeminiRepository;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 *
 * @author josé henrique
 */
@Service
class ChavesGemini {
    private final ChavesGeminiRepository repository;
    private final SessaoHttp sessao;
    private static final SecureRandom RANDOM=new SecureRandom();

    ChavesGemini(ChavesGeminiRepository repository,SessaoHttp sessao){this.repository = repository;this.sessao=sessao;}

    /** Deriva uma chave de sessão com finalidade distinta do hash de autenticação. */
    static SecretKeySpec derivarChave(String senha,byte[] salt){
        byte[] contexto="financeiro/gemini/v1".getBytes(UTF_8);
        byte[] separado=ByteBuffer.allocate(contexto.length+salt.length).put(contexto).put(salt).array();
        var bytes=Sessao.derivar(senha,separado);
        try{return new SecretKeySpec(bytes,"AES");}
        finally{Arrays.fill(bytes,(byte)0);}
    }

    /** O identificador vem exclusivamente da sessão autenticada. */
    private long titular(){return sessao.usuario().id();}

    private SecretKeySpec segredo(){
        var chave = sessao.chave();
        if (chave != null) return chave;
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
        return repository.configurada(titular());
    }

    void salvar(String valor){
        if(valor==null||!valor.strip().matches("[A-Za-z0-9._-]{20,256}"))
            throw new IllegalArgumentException("Confira a chave do Gemini e cole o valor completo.");
        long id=titular();
        byte[] cifrado=transformar(valor.strip().getBytes(UTF_8),segredo(),id,true);
        repository.salvar(cifrado,id);
    }

    void remover(){
        repository.remover(titular());
    }

    /** Só abre a credencial para uma análise externa solicitada e sem resultado em cache. */
    String obter(){
        long id=titular();
        var bytes=repository.obter(id)
            .orElseThrow(()->new IllegalStateException("Configure o Gemini em Minha conta."));
        var aberto=transformar(bytes,segredo(),id,false);
        try{return new String(aberto,UTF_8);}
        finally{Arrays.fill(aberto,(byte)0);}
    }
}
