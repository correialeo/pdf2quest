package com.pdf2questao.aula;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.pdf2questao.aula.LessonDidacticsTest.slide;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Formato da aula pela tarefa: bloco curto ou disciplina de pouco peso = objetiva; tamanho cabe no bloco. */
class LessonFormatTest {

    @Test
    void blocoCurtoOuPoucoPesoViraAulaObjetiva() {
        // SEFAZ APOFP: 232 pontos nas objetivas. Economia (4) = 1,7%; Contabilidade (16) = 6,9%; TI (120) = 52%.
        assertFalse(LessonFormat.of(30, "Contabilidade Geral e Pública", 16.0, 232.0).objective(),
                "com peso conhecido, o peso decide: Contabilidade (6,9%) fica completa, só que curta");
        assertFalse(LessonFormat.of(45, "Ciência de Dados e TI", 120.0, 232.0).objective(), "bloco curto de TI");
        assertTrue(LessonFormat.of(30, null, null, null).objective(), "sem peso, o bloco curto decide");
        assertTrue(LessonFormat.of(60, "Economia", 4.0, 232.0).objective(), "Economia vale 1,7% da prova");
        assertTrue(LessonFormat.of(60, "Dir. Administrativo", 10.0, 232.0).objective(), "4,3% da prova");
        assertFalse(LessonFormat.of(60, "Contabilidade Geral e Pública", 16.0, 232.0).objective());
        assertFalse(LessonFormat.of(90, null, null, null).objective(), "DAX não bate com o edital: vale o bloco");
        assertFalse(LessonFormat.unbounded().objective());
        assertNull(LessonFormat.unbounded().maxCaracteres());
    }

    @Test
    void tetoProporcionalAoBloco() {
        assertEquals(10_500, LessonFormat.of(30, null, null, null).maxCaracteres());
        assertEquals(21_000, LessonFormat.of(60, null, null, null).maxCaracteres());
        assertEquals(31_500, LessonFormat.of(90, null, null, null).maxCaracteres());
        assertEquals(LessonFormat.MIN_BUDGET, LessonFormat.of(15, null, null, null).maxCaracteres());
        var f = LessonFormat.of(30, "Economia", 4.0, 232.0);
        assertTrue(f.motivo().contains("1.7%") && f.motivo().contains("objetiva"), f.motivo());
        assertTrue(f.comoEscrever().contains("Como a FCC cobra"), f.comoEscrever());
    }

    static String bancaSlide() {
        return "=== Como a FCC cobra {#banca}\nEm 14 questões de 2019 a 2025, 9 cobraram externalidades.\n";
    }

    /** Slide objetivo: caixa simples e texto corrido acima do minimo da aula objetiva, abaixo do da completa. */
    static String shortSlide(String titulo, String id) {
        return "=== " + titulo + " {#" + id + "}\n" + "Regra como a banca pergunta, com o porquê dela. ".repeat(10)
                + "\n:::simples\nÉ como a conta de luz.\n:::\n[[questão 1]]\n";
    }

    @Test
    void aulaObjetivaAbreComComoABancaCobraEAceitaSlideCurto() {
        var objetiva = LessonFormat.of(30, "Economia", 4.0, 232.0);
        var cobertura = List.of(new LessonDidactics.EditalItem("Externalidades", List.of("ext")));
        String semBanca = shortSlide("Externalidades", "ext");
        var erro = assertThrows(IllegalArgumentException.class,
                () -> LessonDidactics.check(semBanca, "Externalidades", cobertura, null, objetiva));
        assertTrue(erro.getMessage().contains("Como a FCC cobra"), erro.getMessage());

        String aula = bancaSlide() + semBanca;
        assertDoesNotThrow(() -> LessonDidactics.check(aula, "Externalidades", cobertura, null, objetiva));
        assertThrows(IllegalArgumentException.class, () -> LessonDidactics.check(aula, "Externalidades", cobertura,
                null, LessonFormat.of(60, "Contabilidade Geral e Pública", 16.0, 232.0)),
                "na aula completa o slide curto não passa");
    }

    @Test
    void aulaMaiorQueOBlocoERecusada() {
        var cobertura = List.of(new LessonDidactics.EditalItem("Restos a pagar", List.of("rp")));
        String longa = slide("Restos a pagar", "rp", "Detalhe. ".repeat(2_500));
        var erro = assertThrows(IllegalArgumentException.class, () -> LessonDidactics.check(longa, "Restos a pagar",
                cobertura, null, LessonFormat.of(60, null, null, null)));
        assertTrue(erro.getMessage().contains("teto desta tarefa é 21000"), erro.getMessage());
        assertDoesNotThrow(() -> LessonDidactics.check(longa, "Restos a pagar", cobertura, null,
                LessonFormat.unbounded()));
    }

    @Test
    void slideComoABancaCobraDispensaConceito() {
        String semId = "=== Como a FCC cobra\nEm 14 questões de 2019 a 2025, 9 cobraram externalidades.\n";
        String aula = semId + shortSlide("Externalidades", "ext") + "[[questão 2]]\n[[questão 3]]\n";
        assertDoesNotThrow(() -> LessonService.requireSlides(aula, 3));
        var erro = assertThrows(IllegalArgumentException.class, () -> LessonService.requireSlides(
                aula + "=== Outro assunto\nTexto.\n", 3), "slide de conteúdo sem {#id} continua recusado");
        assertTrue(erro.getMessage().contains("\"Outro assunto\""), erro.getMessage());
        assertFalse(erro.getMessage().contains("Como a FCC cobra"), erro.getMessage());
    }
}
