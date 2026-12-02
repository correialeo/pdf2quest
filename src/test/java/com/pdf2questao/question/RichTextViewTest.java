package com.pdf2questao.question;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Enunciado com tabela "| a | b |" aparece como tabela, não como barras soltas. */
class RichTextViewTest {

    private final RichTextView view = new RichTextView();

    @Test
    void desenhaTabelaDoEnunciado() {
        String html = view.html("Considere a tabela Notas:\n\n| Municipio | Tipo | Valor |\n| Campinas | Entrada | 120 |\n"
                + "| Santos | Saída | 50 |\n\nNa linha Saída, a medida exibe");
        assertTrue(html.contains("<table"), html);
        assertTrue(html.contains("<th>Municipio</th>"), html);
        assertTrue(html.contains("<td>Campinas</td><td>Entrada</td><td>120</td>"), html);
        assertTrue(html.startsWith("Considere a tabela Notas:"), html);
        assertTrue(html.endsWith("Na linha Saída, a medida exibe"), html);
        assertFalse(html.contains("| Campinas"), html);
    }

    @Test
    void linhaSeparadoraEhOpcionalETextoComBarraSoltaNaoViraTabela() {
        String comSeparador = view.html("| a | b |\n|---|---|\n| 1 | 2 |");
        assertTrue(comSeparador.contains("<thead><tr><th>a</th><th>b</th></tr></thead><tbody><tr><td>1</td><td>2</td></tr></tbody>"),
                comSeparador);
        assertFalse(comSeparador.contains("---"), comSeparador);
        assertEquals("x | y", view.html("x | y"));
        assertFalse(view.html("| só uma linha |").contains("<table"));
    }
}
