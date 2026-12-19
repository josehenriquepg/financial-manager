package br.com.financeiro.service;

import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 *
 * @author josé henrique
 */
class PicPayPdfTest {
    @Test void juntaOrigemEmDuasLinhasSemIncluirSaldo() throws Exception {
        var bytes=new ByteArrayOutputStream();
        try(var doc=new PDDocument()){
            var pagina=new PDPage();
            doc.addPage(pagina);
            try(var stream=new PDPageContentStream(doc,pagina)){
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),8);
                escrever(stream,44,680,"02 de dezembro 2026");
                escrever(stream,430,680,"Saldo ao final do dia: R$ 100,00");
                escrever(stream,44,610,"09:35");
                escrever(stream,121,610,"Pix enviado");
                escrever(stream,243,615,"Loja");
                escrever(stream,243,605,"Central");
                escrever(stream,351,610,"Com saldo");
                escrever(stream,510,610,"-R$ 15,90");
            }
            doc.save(bytes);
        }
        var itens=PicPayPdf.extrair(bytes.toByteArray());
        assertEquals(1,itens.size());
        assertEquals(new PicPayPdf.Movimento("2026-12-02","09:35","Pix enviado","Loja Central","-R$15,90"),itens.getFirst());
    }

    private void escrever(PDPageContentStream stream,int x,int y,String texto) throws Exception {
        stream.beginText();
        stream.newLineAtOffset(x,y);
        stream.showText(texto);
        stream.endText();
    }

    @Test void rejeitaArquivoInvalido(){
        assertThrows(IllegalArgumentException.class,()->PicPayPdf.extrair(new byte[]{0,1}));
    }
}
