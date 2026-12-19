package br.com.financeiro.service;

import br.com.financeiro.UsuarioBanco;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 *
 * @author josé henrique
 */
class BancoTest {
    @Test void datasFechamento(){
        assertEquals(LocalDate.parse("2027-01-05"),Cartoes.vencimento(LocalDate.parse("2026-12-19"),20,5));
        assertEquals(LocalDate.parse("2027-02-05"),Cartoes.vencimento(LocalDate.parse("2026-12-20"),20,5));
        assertEquals(LocalDate.parse("2028-02-29"),Cartoes.vencimento(LocalDate.parse("2028-02-01"),10,31));
    }

    @Test void centavos(){
        for(int n=1;n<=120;n++){
            long soma=0;
            for(int j=0;j<n;j++) soma+=Cartoes.parcela(10001,n,j);
            assertEquals(10001,soma);
        }
        assertThrows(IllegalArgumentException.class,()->Contas.valor("-10",true));
        assertEquals(-1000,Contas.valor("-10",false));
    }

    @Test void titular(){
        assertEquals("public",UsuarioBanco.schema(1));
        assertEquals("finance_2",UsuarioBanco.schema(2));
        assertThrows(IllegalArgumentException.class,()->UsuarioBanco.schema(-1));
    }
}
