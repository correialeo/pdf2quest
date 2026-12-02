package com.pdf2questao.discursiva;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EssayPromptViewTest {

    private static final String PROMPT = """
            O Município X encerrou 2025 com o balanço abaixo (R$ milhões):

            Ativo Financeiro: 48,0 (dos quais 12,0 vinculados)
            Passivo Financeiro: 30,0

            Informações complementares:
            I. Crédito especial reaberto.
            II. LOA autoriza 5%.

            Com base no caso, responda:
            a. Apure o superávit.
            b. Indique o <limite>.

            Observação: É obrigatório indicar a letra.""";

    @Test
    void separaCasoComandosEObservacao() {
        String html = EssayPromptView.toHtml(PROMPT);
        assertTrue(html.indexOf("essay-case") < html.indexOf("essay-task"));
        assertTrue(html.contains("<dt>Ativo Financeiro</dt><dd><span class=\"essay-value\">48,0</span>"
                + "<span class=\"essay-value-note\">(dos quais 12,0 vinculados)</span>"));
        assertTrue(html.contains("<h3 class=\"essay-label\">Informações complementares</h3>"));
        assertTrue(html.contains("<span class=\"essay-badge\">II</span>"));
        assertTrue(html.contains("<section class=\"essay-task\"><div class=\"essay-kicker\">O que responder</div>"
                + "<p>Com base no caso, responda:</p><ol class=\"essay-commands\">"));
        assertTrue(html.contains("&lt;limite&gt;"), "texto escapado");
        assertTrue(html.endsWith("</section><aside class=\"essay-note\"><strong>Observação</strong> É obrigatório "
                + "indicar a letra.</aside>"), "observação fora do bloco de comandos");
    }

    @Test
    void semComandosFicaSoOCaso() {
        assertEquals("<section class=\"essay-case\"><p>Disserte sobre o tema.</p></section>",
                EssayPromptView.toHtml("Disserte sobre o tema."));
        assertEquals("", EssayPromptView.toHtml(null));
    }

    @Test
    void linhasComBarrasViramTabela() {
        String html = EssayPromptView.toHtml("""
                Ela levantou a seguinte situação:
                | Empenho | Situação | Valor (R$) |
                |---|---|---|
                | E1 – Reforma | obra não iniciada | 1.240.000 |
                | E2 – <Limpeza> | serviço prestado | 318.000 |

                a. Classifique os empenhos.""");
        assertTrue(html.contains("<table class=\"essay-table\"><thead><tr><th>Empenho</th><th>Situação</th>"
                + "<th>Valor (R$)</th></tr></thead><tbody><tr><td>E1 – Reforma</td>"));
        assertTrue(html.contains("<td>E2 – &lt;Limpeza&gt;</td><td>serviço prestado</td><td>318.000</td></tr></tbody>"));
        assertTrue(!html.contains("|---|"), "separador some");
        assertTrue(html.indexOf("essay-table") < html.indexOf("essay-task"), "tabela fica no caso");
    }
}
