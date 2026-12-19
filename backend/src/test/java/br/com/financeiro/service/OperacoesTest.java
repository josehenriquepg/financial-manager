package br.com.financeiro.service;

import java.time.LocalDate;
import javax.crypto.Cipher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 *
 * @author josé henrique
 */
class OperacoesTest {
    @Test void ancoraMensalEAnual(){
        var inicio=LocalDate.of(2028,1,31);
        var fevereiro=Agenda.proxima(inicio,inicio,"MONTHLY");
        assertEquals(LocalDate.of(2028,2,29),fevereiro);
        assertEquals(LocalDate.of(2028,3,31),Agenda.proxima(inicio,fevereiro,"MONTHLY"));
        assertEquals(LocalDate.of(2029,2,28),Agenda.proxima(fevereiro,fevereiro,"YEARLY"));
        assertEquals(inicio.plusDays(7),Agenda.proxima(inicio,inicio,"WEEKLY"));
        assertNull(Agenda.proxima(inicio,inicio,"ONCE"));
    }

    @Test void autenticaBackupEUsuario(){
        var original=new byte[]{1,2,3};
        var chave="teste automatizado";
        var arquivo=Backup.transformar(Cipher.ENCRYPT_MODE,original,chave,"a");
        assertArrayEquals(original,Backup.transformar(Cipher.DECRYPT_MODE,arquivo,chave,"a"));
        assertThrows(IllegalArgumentException.class,()->Backup.transformar(Cipher.DECRYPT_MODE,arquivo,chave,"b"));
        arquivo[30]^=1;
        assertThrows(IllegalArgumentException.class,()->Backup.transformar(Cipher.DECRYPT_MODE,arquivo,chave,"a"));
    }
}
