package br.com.financeiro.service;

import javax.crypto.spec.SecretKeySpec;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChavesGeminiTest {
    @Test void protegeContraTrocaDeUsuarioEAlteracao(){
        var segredo=new SecretKeySpec(new byte[32],"AES");
        byte[] texto={5,6,7};
        var salvo=ChavesGemini.transformar(texto,segredo,1,true);
        assertFalse(Arrays.equals(salvo,ChavesGemini.transformar(texto,segredo,1,true)));
        assertArrayEquals(texto,ChavesGemini.transformar(salvo,segredo,1,false));
        assertThrows(IllegalStateException.class,()->ChavesGemini.transformar(salvo,segredo,2,false));
        salvo[12]^=1;
        assertThrows(IllegalStateException.class,()->ChavesGemini.transformar(salvo,segredo,1,false));
    }
}
