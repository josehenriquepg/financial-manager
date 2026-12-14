package br.com.financeiro;

import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/statements")
class PicPayPdf {
    record Movimento(String date,String time,String type,String origin,String amount){}
    private static final List<String> MESES=List.of("janeiro","fevereiro","março","abril","maio","junho",
        "julho","agosto","setembro","outubro","novembro","dezembro");
    private static final Pattern DATA=Pattern.compile("(\\d{1,2}) de (\\p{L}+) (?:de )?(\\d{4})");
    private static final Pattern HORA=Pattern.compile("\\d{2}:\\d{2}");
    private static final Pattern VALOR=Pattern.compile("[+−-]R\\$[\\d.]+,\\d{2}");

    /** Lê somente a tabela textual do PicPay. Não armazena o arquivo ou os dados do cabeçalho. */
    @PostMapping(value="/picpay",consumes="application/pdf")
    List<Movimento> ler(jakarta.servlet.http.HttpServletRequest request) throws IOException {
        return extrair(request.getInputStream().readNBytes(4*1024*1024+1));
    }

    static List<Movimento> extrair(byte[] pdf){
        if(pdf.length>4*1024*1024)throw new IllegalArgumentException("PDF acima de 4 MiB.");
        try(var documento=Loader.loadPDF(pdf)){
            if(documento.isEncrypted()||documento.getNumberOfPages()>150)throw formato();
            var leitor=new Leitor();
            leitor.writeText(documento,java.io.Writer.nullWriter());
            if(leitor.itens.isEmpty())throw formato();
            return leitor.itens;
        }catch(IOException|DateTimeException ex){throw formato();}
    }

    private static IllegalArgumentException formato(){
        return new IllegalArgumentException("Não foi possível conferir a tabela do PicPay. Use o PDF original sem senha ou exporte o CSV.");
    }

    /** Coordenadas em pontos do modelo A4. Cada página tem cabeçalhos de data e horários por linha. */
    private static class Leitor extends PDFTextStripper {
        final List<Movimento> itens=new ArrayList<>();
        final TreeMap<Integer,List<TextPosition>> linhas=new TreeMap<>();
        int caracteres;

        @Override protected void processTextPosition(TextPosition p){
            if(++caracteres>1000000)throw formato();
            linhas.computeIfAbsent(Math.round(p.getYDirAdj()),y->new ArrayList<>()).add(p);
        }

        /** Ordena os fragmentos de uma célula e recompõe espaços ausentes no texto do PDF. */
        String celula(int y,int margem,int x,int fim){
            return linhas.subMap(y-margem,true,y+margem,true).values().stream().map(linha->{
                var texto=new StringBuilder();
                float anterior=-1;
                for(var p:linha){
                    float pos=p.getXDirAdj();
                    if(pos<x||pos>=fim)continue;
                    if(anterior>=0&&pos-anterior>1.4)texto.append(' ');
                    texto.append(p.getUnicode());
                    anterior=pos+p.getWidthDirAdj();
                }
                return texto.toString().strip();
            }).filter(s->!s.isEmpty()).collect(Collectors.joining(" ")).replaceAll("\\s+"," ");
        }

        /** Associa descrições de até três linhas ao horário e ignora saldos de fechamento. */
        @Override protected void endPage(PDPage pagina) throws IOException {
            linhas.values().forEach(l->l.sort(Comparator.comparingDouble(TextPosition::getXDirAdj)));
            LocalDate dia=null;
            int valores=0,registros=0;
            for(int y:linhas.keySet()){
                String esquerda=celula(y,0,40,220);
                var data=DATA.matcher(esquerda);
                if(data.matches()){
                    dia=LocalDate.of(Integer.parseInt(data.group(3)),MESES.indexOf(data.group(2).toLowerCase(Locale.ROOT))+1,
                        Integer.parseInt(data.group(1)));
                }
                String valor=celula(y,0,465,570).replaceAll("[\\s\\u00a0]","");
                if(VALOR.matcher(valor).matches())valores++;
                String hora=celula(y,0,40,100);
                if(!HORA.matcher(hora).matches())continue;
                String tipo=celula(y,12,115,235),origem=celula(y,12,240,348);
                if(dia==null||tipo.isBlank()||!VALOR.matcher(valor).matches())throw formato();
                itens.add(new Movimento(dia.toString(),hora,tipo,origem,valor));
                if(itens.size()>1000)throw new IllegalArgumentException("Limite de 1.000 lançamentos por arquivo.");
                registros++;
            }
            if(valores!=registros)throw formato();
            linhas.clear();
            super.endPage(pagina);
        }
    }
}
