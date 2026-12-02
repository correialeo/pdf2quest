package com.pdf2questao.question;

import com.pdf2questao.importer.parser.support.RichText;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Usado nos templates como {@code th:utext="${@richText.html(texto)}"}. Alem da marcacao do RichText, desenha as
 * tabelas em linhas "| a | b |" (duas ou mais linhas seguidas com o mesmo numero de colunas; a linha "|---|---|" e
 * opcional): o enunciado de quiz que mostra dados precisa da tabela, nao de barras soltas.
 */
@Component("richText")
public class RichTextView {

    private static final Pattern SEPARATOR = Pattern.compile("^\\|(\\s*:?-{2,}:?\\s*\\|)+$");

    public String html(String rich) {
        if (rich == null || !rich.contains("|")) {
            return RichText.toHtml(rich, "/imagens/");
        }
        String[] lines = rich.split("\\R", -1);
        StringBuilder out = new StringBuilder();
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < lines.length) {
            int end = tableEnd(lines, i);
            if (end - i >= 2) {
                flush(text, out);
                out.append(table(lines, i, end));
                i = end;
                // A quebra de linha logo depois da tabela vira espaco duplo no pre-wrap: pula uma.
                if (i < lines.length && lines[i].isBlank()) {
                    text.append('\n');
                    i++;
                }
                continue;
            }
            text.append(lines[i]);
            if (i < lines.length - 1) {
                text.append('\n');
            }
            i++;
        }
        flush(text, out);
        return out.toString();
    }

    private static void flush(StringBuilder text, StringBuilder out) {
        if (!text.isEmpty()) {
            out.append(RichText.toHtml(text.toString(), "/imagens/"));
            text.setLength(0);
        }
    }

    /** Fim (exclusivo) do bloco de linhas de tabela que comeca em {@code start}, com o mesmo numero de colunas. */
    private static int tableEnd(String[] lines, int start) {
        int cols = -1;
        int i = start;
        while (i < lines.length && row(lines[i])) {
            if (!SEPARATOR.matcher(lines[i].strip()).matches()) {
                int c = cells(lines[i]).size();
                if (cols == -1) {
                    cols = c;
                } else if (c != cols) {
                    break;
                }
            }
            i++;
        }
        return i;
    }

    private static boolean row(String line) {
        String t = line.strip();
        return t.length() >= 3 && t.startsWith("|") && t.endsWith("|");
    }

    private static List<String> cells(String line) {
        String t = line.strip();
        List<String> out = new ArrayList<>();
        for (String c : t.substring(1, t.length() - 1).split("\\|", -1)) {
            out.add(c.strip());
        }
        return out;
    }

    private static String table(String[] lines, int start, int end) {
        StringBuilder sb = new StringBuilder("<table class=\"table table-sm table-bordered quiz-table w-auto\">");
        boolean header = true;
        for (int i = start; i < end; i++) {
            if (SEPARATOR.matcher(lines[i].strip()).matches()) {
                continue;
            }
            String tag = header ? "th" : "td";
            sb.append(header ? "<thead><tr>" : "<tr>");
            for (String c : cells(lines[i])) {
                sb.append('<').append(tag).append('>').append(RichText.toHtml(c, "/imagens/")).append("</")
                        .append(tag).append('>');
            }
            sb.append(header ? "</tr></thead><tbody>" : "</tr>");
            header = false;
        }
        return sb.append("</tbody></table>").toString();
    }
}
