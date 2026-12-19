package br.com.financeiro.controller;

import br.com.financeiro.UsuarioBanco;
import br.com.financeiro.service.Sessao;
import br.com.financeiro.service.SessaoHttp;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 *
 * @author josé henrique
 */
@Component
class Protecao extends OncePerRequestFilter {
    private final CorsConfiguration cors = new CorsConfiguration();
    private final DefaultCorsProcessor processor = new DefaultCorsProcessor();

    Protecao(@Value("${finance.origins}") List<String> origins) {
        if (origins.isEmpty() || origins.stream().anyMatch(o -> !o.matches("https?://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")))
            throw new IllegalArgumentException("Origem inválida.");
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET","POST","PUT","DELETE"));
        cors.setAllowedHeaders(List.of("Content-Type","X-Finance-App","X-Finance-User"));
        cors.setAllowCredentials(true);
    }

    /** Autoriza por sessão e exige cabeçalho próprio nas mutações para bloquear formulários externos. */
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException, IOException {
        res.setHeader("Cache-Control","no-store");
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("Content-Security-Policy","default-src 'none'; frame-ancestors 'none'");
        String origin=req.getHeader("Origin");
        if (origin!=null && cors.checkOrigin(origin)==null) {res.setStatus(403);return;}
        if (!processor.processRequest(cors,req,res) || "OPTIONS".equals(req.getMethod())) return;
        var usuario=SessaoHttp.atual(req);
        var path=req.getRequestURI();
        boolean livre = ("GET".equals(req.getMethod()) && path.equals("/api/auth/session"))
            || ("POST".equals(req.getMethod()) && Set.of("/api/auth/login","/api/auth/users").contains(path));
        if(!livre && usuario==null){res.sendError(401);return;}
        if(!"GET".equals(req.getMethod()) && !"1".equals(req.getHeader("X-Finance-App"))){
            res.sendError(403);return;
        }
        if(usuario!=null && !Set.of("/api/auth/session","/api/auth/login","/api/auth/logout").contains(path) &&
            !Long.toString(usuario.id()).equals(req.getHeader("X-Finance-User"))){
            res.sendError(401);return;
        }
        try {
            if(usuario!=null) UsuarioBanco.selecionar(usuario.id());
            chain.doFilter(req,res);
        } finally {UsuarioBanco.limpar();}
    }
}
