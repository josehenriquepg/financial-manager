package br.com.financeiro.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 *
 * @author josé henrique
 */
@Service
public class SessaoHttp {
    private static final String USUARIO = "usuario";
    private static final String CHAVE = "gemini.wrappingKey";
    private final HttpServletRequest request;

    SessaoHttp(HttpServletRequest request) {
        this.request = request;
    }

    public static Sessao.Usuario atual(HttpServletRequest request) {
        var sessao = request.getSession(false);
        return sessao == null ? null : (Sessao.Usuario) sessao.getAttribute(USUARIO);
    }

    Sessao.Usuario usuario() {
        return atual(request);
    }

    SecretKeySpec chave() {
        var sessao = request.getSession(false);
        return sessao != null && sessao.getAttribute(CHAVE) instanceof SecretKeySpec chave ? chave : null;
    }

    void renovar(Sessao.Usuario usuario, SecretKeySpec chave) {
        encerrar();
        var sessao = request.getSession(true);
        sessao.setAttribute(CHAVE, chave);
        sessao.setAttribute(USUARIO, usuario);
    }

    void atualizar(Sessao.Usuario usuario) {
        request.getSession(false).setAttribute(USUARIO, usuario);
    }

    void encerrar() {
        var sessao = request.getSession(false);
        if (sessao != null) sessao.invalidate();
    }
}
