package com.pdf2questao.discursiva;

import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enunciado da discursiva em HTML legivel: o texto vem corrido (como na prova), e aqui cada linha vira o que e —
 * paragrafo do caso, quadro de valores ("Ativo Financeiro: 48,0"), informacao numerada (I., II.), rotulo
 * ("Informações complementares:"), comando a responder (a., b.) ou observacao. Os comandos ficam num bloco proprio
 * ("O que responder"), separado do caso. Todo texto e escapado.
 */
public final class EssayPromptView {

    private static final Pattern COMMAND = Pattern.compile("^([a-z])[.)]\\s+(.+)$");
    private static final Pattern FACT = Pattern.compile("^((?:X{0,3})(?:IX|IV|V?I{0,3}))[.)]\\s+(.+)$");
    /** "Rotulo: valor" com valor numerico (quadro de dados do caso). */
    private static final Pattern DATA = Pattern.compile("^([^:]{2,60}):\\s*((?:R\\$\\s*)?-?[\\d.,]+%?)\\s*(.*)$");
    private static final Pattern NOTE = Pattern.compile("^(Observa[cç][aã]o|Obs\\.|Aten[cç][aã]o)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE);
    /** Linha separadora da tabela ("|---|:--:|"). */
    private static final Pattern TABLE_SEPARATOR = Pattern.compile("^\\|(\\s*:?-{2,}:?\\s*\\|)+$");
    private static final int LABEL_MAX = 80;

    private enum Kind { PARAGRAPH, LABEL, DATA, FACT, COMMAND, NOTE, TABLE }

    private record Line(Kind kind, String a, String b, String c) {
    }

    private EssayPromptView() {
    }

    public static String toHtml(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return "";
        }
        List<Line> lines = new ArrayList<>();
        for (String raw : prompt.strip().split("\\R")) {
            String t = raw.strip();
            if (!t.isEmpty()) {
                lines.add(classify(t));
            }
        }
        int firstCommand = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).kind() == Kind.COMMAND) {
                firstCommand = i;
                break;
            }
        }
        // O paragrafo que introduz os comandos ("Com base no caso, responda:") vai junto com eles.
        int taskStart = firstCommand;
        if (firstCommand > 0) {
            Line lead = lines.get(firstCommand - 1);
            if (lead.kind() == Kind.LABEL) {
                lines.set(firstCommand - 1, new Line(Kind.PARAGRAPH, lead.a() + ":", null, null));
                taskStart = firstCommand - 1;
            } else if (lead.kind() == Kind.PARAGRAPH && lead.a().endsWith(":")) {
                taskStart = firstCommand - 1;
            }
        }
        StringBuilder html = new StringBuilder();
        if (taskStart < 0) {
            html.append("<section class=\"essay-case\">").append(render(lines)).append("</section>");
            return html.toString();
        }
        // Observacoes depois dos comandos ficam fora do bloco, como nota final.
        int taskEnd = lines.size();
        while (taskEnd > taskStart && lines.get(taskEnd - 1).kind() == Kind.NOTE) {
            taskEnd--;
        }
        if (taskStart > 0) {
            html.append("<section class=\"essay-case\"><div class=\"essay-kicker\">Caso</div>")
                    .append(render(lines.subList(0, taskStart))).append("</section>");
        }
        html.append("<section class=\"essay-task\"><div class=\"essay-kicker\">O que responder</div>")
                .append(render(lines.subList(taskStart, taskEnd))).append("</section>");
        if (taskEnd < lines.size()) {
            html.append(render(lines.subList(taskEnd, lines.size())));
        }
        return html.toString();
    }

    private static Line classify(String t) {
        if (t.length() >= 3 && t.startsWith("|") && t.endsWith("|")) {
            return new Line(Kind.TABLE, t, null, null);
        }
        Matcher m;
        if ((m = NOTE.matcher(t)).matches()) {
            return new Line(Kind.NOTE, m.group(1), m.group(2), null);
        }
        if ((m = COMMAND.matcher(t)).matches()) {
            return new Line(Kind.COMMAND, m.group(1), m.group(2), null);
        }
        if ((m = FACT.matcher(t)).matches() && !m.group(1).isEmpty()) {
            return new Line(Kind.FACT, m.group(1), m.group(2), null);
        }
        if ((m = DATA.matcher(t)).matches()) {
            return new Line(Kind.DATA, m.group(1).strip(), m.group(2), m.group(3).strip());
        }
        if (t.endsWith(":") && t.length() <= LABEL_MAX) {
            return new Line(Kind.LABEL, t.substring(0, t.length() - 1), null, null);
        }
        return new Line(Kind.PARAGRAPH, t, null, null);
    }

    private static String render(List<Line> lines) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < lines.size()) {
            Kind kind = lines.get(i).kind();
            int j = i;
            while (j < lines.size() && lines.get(j).kind() == kind) {
                j++;
            }
            List<Line> group = lines.subList(i, j);
            switch (kind) {
                case PARAGRAPH -> group.forEach(l -> out.append("<p>").append(esc(l.a())).append("</p>"));
                case LABEL -> group.forEach(l -> out.append("<h3 class=\"essay-label\">").append(esc(l.a())).append("</h3>"));
                case NOTE -> group.forEach(l -> out.append("<aside class=\"essay-note\"><strong>").append(esc(l.a()))
                        .append("</strong> ").append(esc(l.b())).append("</aside>"));
                case DATA -> {
                    out.append("<dl class=\"essay-data\">");
                    for (Line l : group) {
                        out.append("<div><dt>").append(esc(l.a())).append("</dt><dd><span class=\"essay-value\">")
                                .append(esc(l.b())).append("</span>");
                        if (!l.c().isEmpty()) {
                            out.append("<span class=\"essay-value-note\">").append(esc(l.c())).append("</span>");
                        }
                        out.append("</dd></div>");
                    }
                    out.append("</dl>");
                }
                case FACT -> {
                    out.append("<ol class=\"essay-facts\">");
                    group.forEach(l -> out.append("<li><span class=\"essay-badge\">").append(esc(l.a()))
                            .append("</span><span>").append(esc(l.b())).append("</span></li>"));
                    out.append("</ol>");
                }
                case TABLE -> table(group, out);
                case COMMAND -> {
                    out.append("<ol class=\"essay-commands\">");
                    group.forEach(l -> out.append("<li><span class=\"essay-badge\">").append(esc(l.a()))
                            .append("</span><span>").append(esc(l.b())).append("</span></li>"));
                    out.append("</ol>");
                }
            }
            i = j;
        }
        return out.toString();
    }

    /** Linhas "| a | b |" viram tabela: a primeira e o cabecalho, a separadora "|---|" e opcional. */
    private static void table(List<Line> rows, StringBuilder out) {
        out.append("<div class=\"essay-table-wrap\"><table class=\"essay-table\">");
        boolean header = true;
        for (Line row : rows) {
            if (TABLE_SEPARATOR.matcher(row.a()).matches()) {
                continue;
            }
            String tag = header ? "th" : "td";
            out.append(header ? "<thead><tr>" : "<tr>");
            String inner = row.a().substring(1, row.a().length() - 1);
            for (String cell : inner.split("\\|", -1)) {
                out.append('<').append(tag).append('>').append(esc(cell.strip())).append("</").append(tag).append('>');
            }
            out.append(header ? "</tr></thead><tbody>" : "</tr>");
            header = false;
        }
        out.append("</tbody></table></div>");
    }

    private static String esc(String s) {
        return HtmlUtils.htmlEscape(s == null ? "" : s, "UTF-8");
    }
}
