package br.com.financeiro.repository;

import br.com.financeiro.UsuarioBanco;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import static java.nio.charset.StandardCharsets.UTF_8;

/**
 *
 * @author josé henrique
 */
@Component
public final class Cifra {
    private static final Map<String,List<String>> CAMPOS = Map.of(
        "bank_account", List.of("name","bank"),
        "bank_change", List.of("description"),
        "credit_card", List.of("name"),
        "card_charge", List.of("description"),
        "ledger_entry", List.of("description"),
        "schedule", List.of("description"),
        "investment_asset", List.of("nome","instituicao"),
        "statement_link", List.of("fingerprint"));
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec chave;

    Cifra() {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(System.getenv().getOrDefault("APP_ENCRYPTION_KEY",""));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY inválida.");
        }
        if (raw.length != 32) throw new IllegalStateException("APP_ENCRYPTION_KEY exige 32 bytes aleatórios em Base64.");
        chave = new SecretKeySpec(raw,"AES");
    }

    private byte[] aplicar(int modo, String contexto, byte[] dados) {
        try {
            byte[] iv = new byte[12];
            boolean gravar = modo == Cipher.ENCRYPT_MODE;
            if (gravar) random.nextBytes(iv);
            else {
                if (dados.length < 28) throw new GeneralSecurityException();
                System.arraycopy(dados,0,iv,0,12);
            }
            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(modo,chave,new GCMParameterSpec(128,iv));
            aes.updateAAD(contexto.getBytes(UTF_8));
            if (!gravar) return aes.doFinal(dados,12,dados.length-12);
            return ByteBuffer.allocate(dados.length+28).put(iv).put(aes.doFinal(dados)).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha de integridade. Confira a chave de criptografia.");
        }
    }

    String transformar(long id,String campo,String valor,boolean gravar) {
        String contexto = "v1:"+id+":"+campo;
        if (gravar) return Base64.getEncoder().encodeToString(aplicar(Cipher.ENCRYPT_MODE,contexto,valor.getBytes(UTF_8)));
        return new String(aplicar(Cipher.DECRYPT_MODE,contexto,Base64.getDecoder().decode(valor)),UTF_8);
    }

    String gravar(String campo,String valor) {
        return transformar(UsuarioBanco.atual(),campo,valor,true);
    }

    String ler(String campo,String valor) {
        return transformar(UsuarioBanco.atual(),campo,valor,false);
    }

    byte[] token(long id,byte[] valor,boolean gravar) {
        return aplicar(gravar ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,"gemini:"+id,valor);
    }

    String backup(ObjectMapper json,String tabela,String dados,boolean gravar) {
        if (!CAMPOS.containsKey(tabela)) return dados;
        var linhas = json.readerFor(ObjectNode[].class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .<ObjectNode[]>readValue(dados);
        for (var linha : linhas) for (var coluna : CAMPOS.get(tabela)) {
            var campo = tabela+"."+coluna;
            String valor = linha.required(coluna).asString();
            linha.put(coluna,gravar ? gravar(campo,valor) : ler(campo,valor));
        }
        return json.writeValueAsString(linhas);
    }
}
