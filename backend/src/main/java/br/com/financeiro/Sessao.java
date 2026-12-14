package br.com.financeiro;

import java.io.IOException;
import java.security.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Component;



@RestController
@RequestMapping("/api/auth")
class Sessao {
    record Usuario(long id,String nome,String email) {}
    record Pedido(String nome,String email,String senha) {}
    record Estado(Usuario usuario,boolean primeiro) {}
    private record Credencial(Usuario usuario,byte[] salt,byte[] hash) {}
    private final JdbcClient db;
    private final JdbcTemplate jdbc;
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final Deque<Long> falhas=new ArrayDeque<>();

    Sessao(JdbcClient db, JdbcTemplate jdbc){ this.db=db; this.jdbc=jdbc; }

    private boolean primeiro(){
        return db.sql("SELECT EXISTS(SELECT 1 FROM public.finance_user WHERE id=1 AND senha IS NULL)").query(Boolean.class).single();
    }

    /** Deriva a senha com salt independente para cada usuário. */
    static byte[] derivar(String senha,byte[] salt){
        var spec=new PBEKeySpec(senha.toCharArray(),salt,600000,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch(GeneralSecurityException ex){ throw new IllegalStateException("Não foi possível processar a senha."); }
        finally {spec.clearPassword();}
    }

    private static String email(Pedido p){
        String e=p.email()==null?"":p.email().strip().toLowerCase(Locale.ROOT);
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

    static Usuario atual(HttpServletRequest req){
        var s=req.getSession(false);
        return s==null?null:(Usuario)s.getAttribute("usuario");
    }

    @GetMapping("/session")
    Estado estado(HttpServletRequest req){ return new Estado(atual(req),primeiro()); }

    /** Após o primeiro cadastro, somente o titular cria usuários. */
    @Transactional
    @PostMapping("/users")
    public Usuario cadastrar(@RequestBody Pedido p,HttpServletRequest req){
        String e=email(p);
        if(p.nome()==null || p.nome().isBlank() || p.nome().length()>80)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Informe o nome.");
        db.sql("LOCK TABLE public.finance_user IN EXCLUSIVE MODE").update();
        long id=primeiro()?1:db.sql("SELECT coalesce(max(id),0)+1 FROM public.finance_user").query(Long.class).single();
        if(id==1){
            limite();
        } else if(atual(req)==null || atual(req).id()!=1)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Somente o titular pode cadastrar usuários.");
        if(db.sql("SELECT count(*) FROM public.finance_user WHERE email=?").param(e).query(Long.class).single()>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"E-mail já cadastrado.");
        var salt=new byte[16]; RANDOM.nextBytes(salt);
        var hash=derivar(p.senha(),salt);
        if(id==1) {
            db.sql("UPDATE public.finance_user SET nome=?,email=?,salt=?,senha=? WHERE id=1 AND senha IS NULL")
                .params(p.nome().strip(),e,salt,hash).update();
        } else {
            db.sql("INSERT INTO public.finance_user(id,nome,email,salt,senha) VALUES (?,?,?,?,?)")
                .params(id,p.nome().strip(),e,salt,hash).update();
        }
        jdbc.execute((ConnectionCallback<Void>)conn->{UsuarioBanco.preparar(conn,id);return null;});
        return new Usuario(id,p.nome().strip(),e);
    }

    /** Renova a sessão para impedir que um identificador anterior continue válido. */
    @PostMapping("/login")
    Usuario entrar(@RequestBody Pedido p,HttpServletRequest req){
        limite();
        String e=email(p);
        var cred=db.sql("SELECT * FROM public.finance_user WHERE email=?").param(e)
            .query((rs,i)->new Credencial(new Usuario(rs.getLong("id"),rs.getString("nome"),e),
                rs.getBytes("salt"),rs.getBytes("senha"))).optional().orElse(null);
        var hash=derivar(p.senha(),cred==null?new byte[16]:cred.salt());
        if(cred==null || !MessageDigest.isEqual(hash,cred.hash()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"E-mail ou senha inválidos.");
        if(req.getSession(false)!=null) req.getSession().invalidate();
        ChavesGemini.iniciar(req,p.senha(),cred.salt());
        req.getSession(true).setAttribute("usuario",cred.usuario());
        return cred.usuario();
    }

    /** Mostra ao titular somente os dados cadastrais, nunca o conteúdo das carteiras. */
    @GetMapping("/users")
    List<Usuario> usuarios(HttpServletRequest req){
        if(atual(req)==null || atual(req).id()!=1)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Somente o titular pode listar usuários.");
        return db.sql("SELECT id,nome,email FROM public.finance_user ORDER BY id")
            .query((rs,i)->new Usuario(rs.getLong(1),rs.getString(2),rs.getString(3))).list();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sair(HttpServletRequest req){if(req.getSession(false)!=null) req.getSession().invalidate();}
}

@Component
class Protecao extends OncePerRequestFilter {
    /** Autoriza por sessão e exige cabeçalho próprio nas mutações para bloquear formulários externos. */
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException, IOException {
        res.setHeader("Cache-Control","no-store");
        var usuario=Sessao.atual(req);
        var path=req.getRequestURI();
        boolean livre=Set.of("/api/auth/session","/api/auth/login","/api/auth/users").contains(path);
        if(!livre && usuario==null){res.sendError(401);return;}
        if(!"GET".equals(req.getMethod()) && !"1".equals(req.getHeader("X-Finance-App"))){
            res.sendError(403);return;
        }
        if(usuario!=null && !Set.of("/api/auth/session","/api/auth/login","/api/auth/logout").contains(path) &&
            !Long.toString(usuario.id()).equals(req.getHeader("X-Finance-User"))){
            res.sendError(401);return;
        }
        try {
            if(usuario!=null) UsuarioBanco.ATUAL.set(usuario.id());
            chain.doFilter(req,res);
        } finally {UsuarioBanco.ATUAL.remove();}
    }
}


