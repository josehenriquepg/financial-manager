package br.com.financeiro.service;

import br.com.financeiro.repository.MinhaContaRepository;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;

/**
 *
 * @author josé henrique
 */
@Service
public class MinhaConta {
    private final ChavesGemini chaves;
    private final MinhaContaRepository repository;
    private final SessaoHttp sessao;

    MinhaConta(ChavesGemini chaves, MinhaContaRepository repository, SessaoHttp sessao) {
        this.chaves = chaves;
        this.repository = repository;
        this.sessao = sessao;
    }
    public record Perfil(String nome){}
    public record Credencial(@JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String chave){
        @Override public String toString(){return "Credencial protegida";}
    }
    public record Estado(boolean configurada){}

    /** Altera o nome de exibição e conserva o e-mail que identifica os backups. */
    public Sessao.Usuario atualizar(Perfil perfil) {
        var nome=perfil.nome()==null?"":perfil.nome().strip();
        if(nome.isEmpty()||nome.length()>80)throw new IllegalArgumentException("Informe o nome com até 80 caracteres.");
        var atual=sessao.usuario();
        repository.alterarNome(nome,atual.id());
        var novo=new Sessao.Usuario(atual.id(),nome,atual.email());
        sessao.atualizar(novo);
        return novo;
    }

    public Estado estado() {return new Estado(chaves.configurada());}

    public Estado salvar(Credencial dados) {chaves.salvar(dados.chave());return new Estado(true);}

    public Estado remover() {chaves.remover();return new Estado(false);}
}
