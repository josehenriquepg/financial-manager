package br.com.financeiro.controller;

import br.com.financeiro.UsuarioBanco;
import br.com.financeiro.service.SessaoHttp;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class Protecao extends OncePerRequestFilter {
    /** Autoriza por sessão e exige cabeçalho próprio nas mutações para bloquear formulários externos. */
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException, IOException {
        res.setHeader("Cache-Control","no-store");
        var usuario=SessaoHttp.atual(req);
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
            if(usuario!=null) UsuarioBanco.selecionar(usuario.id());
            chain.doFilter(req,res);
        } finally {UsuarioBanco.limpar();}
    }
}
