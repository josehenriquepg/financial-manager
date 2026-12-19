package br.com.financeiro.service;

import br.com.financeiro.repository.MigracaoRepository;
import br.com.financeiro.repository.SessaoRepository;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.security.GeneralSecurityException;
import java.util.Base64;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static java.nio.charset.StandardCharsets.US_ASCII;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 *
 * @author josé henrique
 */
@Service
public class Sessao {
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder(12);
    private static final String AUSENTE = BCRYPT.encode(Base64.getEncoder().encodeToString(new byte[32]));

    private static byte[] proteger(byte[] derivada) {
        return BCRYPT.encode(Base64.getEncoder().encodeToString(derivada)).getBytes(US_ASCII);
    }

    static boolean verificar(String senha,byte[] salt,byte[] hash) {
        var entrada = Base64.getEncoder().encodeToString(derivar(senha,salt));
        return BCRYPT.matches(entrada,hash==null ? AUSENTE : new String(hash,US_ASCII));
    }

    public record Usuario(long id,String nome,String email) {}
    public record Pedido(String nome,String email,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String senha) {
        @Override public String toString() { return "Pedido de acesso"; }
    }
    public record Estado(Usuario usuario,boolean primeiro) {}
    public record Credencial(Usuario usuario, @JsonIgnore byte[] salt,
            @JsonIgnore byte[] hash) {}
    private final MigracaoRepository migracao;
    private final SessaoRepository repository;
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final Deque<Long> falhas=new ArrayDeque<>();

    private final SessaoHttp sessao;

    Sessao(MigracaoRepository migracao, SessaoRepository repository, SessaoHttp sessao) {
        this.migracao = migracao;
        this.repository = repository;
        this.sessao = sessao;
    }

    public List<Long> adicionais() { return repository.adicionais(); }

    @Transactional
    public void inicializar(long id) {
        if (id==1) {
            for (long usuario : repository.legadas())
                repository.atualizarHash(usuario, proteger(repository.legado(usuario)));
        }
        migracao.preparar(id);
    }

    private boolean primeiro(){
        return repository.primeiro();
    }

    /** Deriva a senha com salt independente para cada usuário. */
    static byte[] derivar(String senha,byte[] salt){
        var spec=new PBEKeySpec(senha.toCharArray(),salt,600000,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch(GeneralSecurityException ex){ throw new IllegalStateException("Não foi possível processar a senha."); }
        finally {spec.clearPassword();}
    }

    private static String email(Pedido p){
        if (p.email()==null || p.email().length()>180)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"E-mail inválido.");
        String e=p.email().strip().toLowerCase(Locale.ROOT);
        if(e.length()>180 || !e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") || p.senha()==null ||
            p.senha().length()<10 || p.senha().length()>128 || p.senha().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Informe um e-mail válido e senha de 10 a 128 caracteres.");
        return e;
    }

    /** Limita tentativas no serviço local antes de executar a derivação da senha. */
    static synchronized void limite(){
        long agora=System.currentTimeMillis();
        while(!falhas.isEmpty() && agora-falhas.getFirst()>60000) falhas.removeFirst();
        if(falhas.size()>=12) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Aguarde um minuto para tentar novamente.");
        falhas.addLast(agora);
    }

    public Estado estado() { return new Estado(sessao.usuario(),primeiro()); }

    /** Após o primeiro cadastro, somente o titular cria usuários. */
    @Transactional
    public Usuario cadastrar(Pedido p) {
        String e=email(p);
        if(p.nome()==null || p.nome().isBlank() || p.nome().length()>80)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Informe o nome.");
        repository.bloquearUsuarios();
        long id=primeiro()?1:repository.proximoId();
        if(id==1){
            limite();
        } else if(sessao.usuario()==null || sessao.usuario().id()!=1)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Somente o titular pode cadastrar usuários.");
        if(repository.contarEmail(e)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"E-mail já cadastrado.");
        var salt=new byte[16]; RANDOM.nextBytes(salt);
        var hash=proteger(derivar(p.senha(),salt));
        if(id==1) {
            repository.ativar(p.nome().strip(),e,salt,hash);
        } else {
            repository.cadastrar(id,p.nome().strip(),e,salt,hash);
        }
        migracao.preparar(id);
        return new Usuario(id,p.nome().strip(),e);
    }

    /** Renova a sessão para impedir que um identificador anterior continue válido. */
    public Usuario entrar(Pedido p) {
        limite();
        String e=email(p);
        var cred=repository.credencial(e).orElse(null);
        if(!verificar(p.senha(),cred==null?new byte[16]:cred.salt(),cred==null?null:cred.hash()) || cred==null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"E-mail ou senha inválidos.");
        sessao.renovar(cred.usuario(), ChavesGemini.derivarChave(p.senha(),cred.salt()));
        return cred.usuario();
    }

    /** Mostra ao titular somente os dados cadastrais, nunca o conteúdo das carteiras. */
    public List<Usuario> usuarios() {
        if(sessao.usuario()==null || sessao.usuario().id()!=1)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Somente o titular pode listar usuários.");
        return repository.usuarios();
    }

    public void sair() {sessao.encerrar();}
}
