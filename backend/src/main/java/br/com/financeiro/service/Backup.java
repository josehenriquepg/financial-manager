package br.com.financeiro.service;

import br.com.financeiro.repository.BackupRepository;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 *
 * @author josé henrique
 */
@Service
public class Backup {

    private static final int LIMITE = 24 * 1024 * 1024;
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private final BackupRepository repository;

    private final SessaoHttp sessao;

    Backup(BackupRepository repository, SessaoHttp sessao) {
        this.sessao = sessao;
        this.repository = repository;
    }

    public record Pedido(@JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String key,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String file, String confirm) {
        @Override public String toString() { return "Pedido de backup"; }

    }

    public record Arquivo(String file) {
        @Override public String toString() { return "Backup protegido"; }

    }

    public record Resumo(int entries, int accounts, int schedules) {

    }

    private boolean senhaValida(long id, String senha) {
        var credencial = repository.credencial(id);
        return Sessao.verificar(senha, credencial.salt(), credencial.hash());
    }

    // Exige novamente a senha de login, além da frase usada para cifrar o arquivo.
    private String autorizar(Pedido p) {
        var usuario = sessao.usuario();
        Sessao.limite();
        if (p.password() == null || p.password().length() > 128 || !senhaValida(usuario.id(), p.password())) {
            throw new IllegalArgumentException("Senha de acesso incorreta.");
        }
        if (p.key() == null || p.key().isBlank() || p.key().length() < 12 || p.key().length() > 128) {
            throw new IllegalArgumentException("Use uma frase de backup de 12 a 128 caracteres.");
        }
        return usuario.email();
    }

    // Autentica conteúdo, formato e e-mail; sal e nonce são novos em cada exportação.
    static byte[] transformar(int modo, byte[] dados, String chave, String email) {
        try {
            byte[] sal = new byte[16], nonce = new byte[12];
            boolean cifrar = modo == Cipher.ENCRYPT_MODE;
            if (cifrar) {
                ALEATORIO.nextBytes(sal);
                ALEATORIO.nextBytes(nonce);
            } else {
                if (dados.length < 44) {
                    throw new GeneralSecurityException();
                }
                System.arraycopy(dados, 0, sal, 0, 16);
                System.arraycopy(dados, 16, nonce, 0, 12);
            }
            var aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(modo, new SecretKeySpec(Sessao.derivar(chave, sal), "AES"), new GCMParameterSpec(128, nonce));
            aes.updateAAD(("financeiro-v1:" + email).getBytes(UTF_8));
            if (!cifrar) {
                return aes.doFinal(dados, 28, dados.length - 28);
            }
            return ByteBuffer.allocate(44 + dados.length).put(sal).put(nonce).put(aes.doFinal(dados)).array();
        } catch (GeneralSecurityException ex) {
            throw invalido();
        }
    }

    private static IllegalArgumentException invalido() {
        return new IllegalArgumentException("Arquivo inválido, e-mail diferente ou frase de backup incorreta.");
    }

    // Lê uma única fotografia consistente do PostgreSQL e cifra antes de enviar.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Arquivo exportar(Pedido p) throws IOException {
        String email = autorizar(p);
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        for (String tabela : repository.tabelas()) {
            byte[] json = repository.exportar(tabela).getBytes(UTF_8);
            out.writeUTF(tabela);
            out.writeInt(json.length);
            out.write(json);
            if (bytes.size() > LIMITE) {
                throw new IllegalArgumentException("Backup acima de 24 MiB.");
            }
        }
        return new Arquivo(Base64.getEncoder().encodeToString(transformar(Cipher.ENCRYPT_MODE, bytes.toByteArray(), p.key(), email)));
    }

    // Confere autenticação e estrutura completa antes de aceitar qualquer alteração.
    private Map<String, String> abrir(Pedido p) {
        String email = autorizar(p);
        if (p.file() == null || p.file().length() > 34 * 1024 * 1024) {
            throw invalido();
        }
        try {
            var in = new DataInputStream(new ByteArrayInputStream(transformar(Cipher.DECRYPT_MODE,
                    Base64.getDecoder().decode(p.file()), p.key(), email)));
            var conteudo = new LinkedHashMap<String, String>();
            for (String tabela : repository.tabelas()) {
                if (!tabela.equals(in.readUTF())) {
                    throw invalido();
                }
                int n = in.readInt();
                if (n < 2 || n > in.available()) {
                    throw invalido();
                }
                conteudo.put(tabela, new String(in.readNBytes(n), UTF_8));
            }
            if (in.available() != 0) {
                throw invalido();
            }
            return conteudo;
        } catch (IOException | IllegalArgumentException ex) {
            throw invalido();
        }
    }

    // Mostra contagens sem gravar dados.
    public Resumo conferir(Pedido p) {
        var dados = abrir(p);
        return repository.conferir(dados.get("ledger_entry"), dados.get("bank_account"), dados.get("schedule"));
    }

    // Restaura por transação, sem executar SQL do arquivo e sem alterar credenciais.
    @Transactional
    public Map<String, Boolean> restaurar(Pedido p) {
        if (!"RESTAURAR".equals(p.confirm())) {
            throw new IllegalArgumentException("Confirme a substituição.");
        }
        var dados = abrir(p);
        repository.restaurar(dados);
        if (!repository.contaPrincipal()) {
            throw invalido();
        }
        return Map.of("ok", true);
    }
}
