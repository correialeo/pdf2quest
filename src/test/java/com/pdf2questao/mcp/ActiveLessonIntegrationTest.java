package com.pdf2questao.mcp;

import com.pdf2questao.Pdf2QuestaoApplication;
import com.pdf2questao.aula.LessonActivityService;
import com.pdf2questao.aula.LessonRepository;
import com.pdf2questao.aula.LessonService;
import com.pdf2questao.aula.QuizAttemptRepository;
import com.pdf2questao.mcp.LessonMcpTools.PretestQuestion;
import com.pdf2questao.mcp.LessonMcpTools.QuizAlternative;
import com.pdf2questao.mcp.LessonMcpTools.QuizItem;
import com.pdf2questao.mcp.LessonMcpTools.RecallQuestion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Aula ativa: pre-teste no slide 1 e recordacao guiada no fim. Exigidos no criar_aula, mostrados na tela e fora de
 * todas as metricas de quiz.
 */
@SpringBootTest(classes = Pdf2QuestaoApplication.class)
@AutoConfigureMockMvc
class ActiveLessonIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + tempDir.resolve("test.db"));
        registry.add("pdf2questao.pdf-dir", () -> tempDir.resolve("pdfs").toString());
    }

    @Autowired
    LessonMcpTools tools;
    @Autowired
    LessonService lessonService;
    @Autowired
    LessonActivityService activityService;
    @Autowired
    LessonRepository lessonRepository;
    @Autowired
    QuizAttemptRepository attemptRepository;
    @Autowired
    MockMvc mvc;

    private static final String LINK = "[Lei 4.320](https://www.planalto.gov.br/ccivil_03/leis/l4320.htm)";
    private static final String KEY_POINTS = "Inscrição em RP: despesa empenhada e não paga até 31/12; processados "
            + "(liquidados) × não processados (só empenhados).";

    private static final String[][] TEMAS = {
            {"inscrição", "empenho", "dezembro", "exercício", "orçamento", "credor"},
            {"cancelamento", "prescrição", "quinquenal", "baixa", "registro", "contábil"},
            {"processados", "liquidação", "entrega", "material", "fornecedor", "nota"},
            {"limite", "mandato", "disponibilidade", "caixa", "vedação", "titular"},
            {"pagamento", "ordem", "cronológica", "tesouraria", "fila", "precedência"}};

    /** Cinco questoes de assuntos diferentes (o sistema recusa as parecidas entre si). */
    static List<PretestQuestion> pretest(String tag) {
        return IntStream.range(0, 5).mapToObj(i -> {
            String[] w = TEMAS[i];
            String t = tag + String.join(" ", w);
            return new PretestQuestion("Sobre " + w[0] + " de restos a pagar, " + w[1] + " e " + w[2] + ", com "
                    + w[3] + " no caso " + t + ", assinale a correta.",
                    List.of(new QuizAlternative(w[4] + " certa " + t, "Certa: é a regra."),
                            new QuizAlternative(w[5] + " errada " + t, "Errada: troca o conceito."),
                            new QuizAlternative(w[1] + " invertida " + t, "Errada: inverte a exceção."),
                            new QuizAlternative(w[2] + " trocada " + t, "Errada: prazo trocado."),
                            new QuizAlternative(w[3] + " confundida " + t, "Errada: outro tema.")),
                    "A", null);
        }).toList();
    }

    static List<RecallQuestion> recall() {
        return List.of(
                new RecallQuestion("Explique com suas palavras por que uma despesa vira restos a pagar.", KEY_POINTS),
                new RecallQuestion("Compare RP processado e não processado: o que muda e por quê?", KEY_POINTS + " (1)"),
                new RecallQuestion("Num caso novo, uma despesa empenhada em dezembro e liquidada em janeiro: o que é?",
                        KEY_POINTS + " (2)"));
    }

    private LessonMcpTools.LessonCreated create(List<QuizItem> fixacao, List<PretestQuestion> pre,
                                                List<RecallQuestion> rec) {
        var t = tools.registerExcerpt("https://www.planalto.gov.br/ccivil_03/leis/l4320.htm", "Lei 4.320, art. 36",
                "Art. 36. Consideram-se Restos a Pagar as despesas empenhadas mas não pagas até o dia 31 de dezembro "
                        + "distinguindo-se as processadas das não processadas.", "curl do HTML do Planalto, recorte");
        String texto = "Explicação em texto corrido do conceito, passo a passo, para quem nunca viu o assunto. ".repeat(12);
        String aula = "=== Inscrição {#regra}\n" + texto + "A despesa vira restos a pagar no fim do ano.\n:::simples\n"
                + "É a conta que ficou para janeiro.\n:::\n[[questão 1]]\n=== Cancelamento {#rp-cancelamento}\n"
                + texto + "\n:::simples\nÉ riscar a conta da lista.\n:::\n[[questão 2]]\n[[questão 3]]";
        var cobertura = List.of(new LessonMcpTools.EditalItem("Restos a pagar: inscrição", List.of("regra")),
                new LessonMcpTools.EditalItem("cancelamento", List.of("rp-cancelamento")));
        return tools.createLesson("Restos a pagar", "AFO", "Restos a pagar: inscrição e cancelamento", aula, LINK,
                null, null, null, null, fixacao, LessonMcpToolsIntegrationTest.ESTILO,
                LessonMcpToolsIntegrationTest.REFS, null, List.of(t.trechoId()), cobertura, null, pre, rec);
    }

    @Test
    void criarAulaExigePreTesteERecordacaoEMostraOsDoisSlides() throws Exception {
        long before = lessonRepository.count();
        var sem = assertThrows(IllegalArgumentException.class,
                () -> create(LessonMcpToolsIntegrationTest.fixacao(), null, recall()));
        assertTrue(sem.getMessage().contains("preTeste"), sem.getMessage());
        var quatro = assertThrows(IllegalArgumentException.class,
                () -> create(LessonMcpToolsIntegrationTest.fixacao(), pretest("q").subList(0, 4), recall()));
        assertTrue(quatro.getMessage().contains("exatamente 5"), quatro.getMessage());
        var curta = assertThrows(IllegalArgumentException.class, () -> create(LessonMcpToolsIntegrationTest.fixacao(),
                pretest("c"), List.of(new RecallQuestion("Por quê?", "x"), recall().get(0), recall().get(1))));
        assertTrue(curta.getMessage().contains("Recordação, pergunta 1"), curta.getMessage());
        assertEquals(before, lessonRepository.count(), "recusada antes de gravar: nenhuma aula pela metade");

        var criada = create(LessonMcpToolsIntegrationTest.fixacao(), pretest("ok"), recall());
        assertEquals(5, criada.questoesPreTeste());
        assertEquals(3, criada.perguntasRecordacao());

        String html = mvc.perform(get("/aulas/" + criada.aulaId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Antes de estudar, tente responder")))
                .andExpect(content().string(containsString("Recordação guiada")))
                .andExpect(content().string(not(containsString(KEY_POINTS))))
                .andReturn().getResponse().getContentAsString();
        int pre = html.indexOf("lesson-pretest");
        int firstContent = html.indexOf("data-slide=\"0\"", html.indexOf("lesson-slide\""));
        int rec = html.indexOf("lesson-recall");
        int sources = html.lastIndexOf(">Fontes</h2>");
        assertTrue(pre > 0 && pre < firstContent, "pré-teste é o primeiro slide");
        assertTrue(rec > firstContent && rec < sources, "recordação depois do conteúdo, antes das fontes");
    }

    @Test
    void preTesteNaoPodeRepetirFixacao() {
        List<QuizItem> fixacao = LessonMcpToolsIntegrationTest.fixacao();
        QuizItem f = fixacao.get(0);
        List<PretestQuestion> pre = new ArrayList<>(pretest("dup"));
        pre.set(2, new PretestQuestion(f.enunciado(), f.alternativas(), "A", null));
        var e = assertThrows(IllegalArgumentException.class, () -> create(fixacao, pre, recall()));
        assertTrue(e.getMessage().contains("repete uma questão de fixação"), e.getMessage());
    }

    @Test
    void respostasFicamForaDasMetricasEPreTesteValeSoAPrimeira() throws Exception {
        var criada = create(LessonMcpToolsIntegrationTest.fixacao(), pretest("m"), recall());
        long attempts = attemptRepository.count();
        int openErrors = lessonService.openErrors(null).size();
        var questions = activityService.pretest(criada.aulaId());

        mvc.perform(post("/aulas/" + criada.aulaId() + "/preteste").contentType("application/json")
                        .content("{\"questionId\":" + questions.get(0).getId() + ",\"selected\":\"c\"}"))
                .andExpect(jsonPath("$.correct").value(false)).andExpect(jsonPath("$.correctAnswer").value("A"))
                .andExpect(jsonPath("$.respondidas").value(1)).andExpect(jsonPath("$.acertos").value(0));
        mvc.perform(post("/aulas/" + criada.aulaId() + "/preteste").contentType("application/json")
                        .content("{\"questionId\":" + questions.get(0).getId() + ",\"selected\":\"A\"}"))
                .andExpect(jsonPath("$.correct").value(false));

        var prompts = activityService.recall(criada.aulaId());
        assertThrows(IllegalArgumentException.class,
                () -> activityService.saveRecall(criada.aulaId(), prompts.get(0).getId(), "  "));
        assertThrows(IllegalArgumentException.class,
                () -> activityService.rateRecall(criada.aulaId(), prompts.get(0).getId(), "completo"),
                "autoavaliação só depois de responder");
        mvc.perform(post("/aulas/" + criada.aulaId() + "/recordacao").contentType("application/json")
                        .content("{\"promptId\":" + prompts.get(0).getId() + ",\"answer\":\"Fica para o ano seguinte.\"}"))
                .andExpect(jsonPath("$.keyPoints").value(KEY_POINTS));
        mvc.perform(post("/aulas/" + criada.aulaId() + "/recordacao/avaliar").contentType("application/json")
                        .content("{\"promptId\":" + prompts.get(0).getId() + ",\"rating\":\"parcial\"}"))
                .andExpect(jsonPath("$.rating").value("parcial"));
        mvc.perform(get("/aulas/" + criada.aulaId())).andExpect(content().string(containsString(KEY_POINTS)));

        assertEquals(attempts, attemptRepository.count(), "nada vira tentativa de quiz");
        assertEquals(openErrors, lessonService.openErrors(null).size(), "erro do pré-teste não vai ao caderno");

        var r = tools.activeLessonResult(criada.aulaId());
        assertEquals(0, r.preTesteAcertos());
        assertEquals(1, r.preTesteRespondidas());
        assertEquals("C", r.preTeste().get(0).suaResposta());
        assertFalse(r.preTeste().get(0).acertou());
        assertNull(r.preTeste().get(1).acertou());
        assertEquals(1, r.recordacaoRespondidas());
        assertEquals("parcial", r.recordacao().get(0).autoavaliacao());
    }

    @Test
    void completarAulaAntigaComPreTesteERecordacao() {
        var antiga = tools.createLesson("Antiga", "AFO", "RP", LessonMcpToolsIntegrationTest.SLIDES, LINK, null, null,
                null, null, LessonMcpToolsIntegrationTest.fixacao(), LessonMcpToolsIntegrationTest.ESTILO,
                LessonMcpToolsIntegrationTest.REFS, null);
        assertEquals(0, antiga.questoesPreTeste());
        assertThrows(IllegalArgumentException.class, () -> tools.completeActiveLesson(antiga.aulaId(), null, null));
        var completa = tools.completeActiveLesson(antiga.aulaId(), pretest("antiga"), recall());
        assertEquals(5, completa.questoesPreTeste());
        assertEquals(3, completa.perguntasRecordacao());
        // Trocar só a recordação mantém o pré-teste.
        var trocada = tools.completeActiveLesson(antiga.aulaId(), null, recall().subList(0, 3));
        assertEquals(5, trocada.questoesPreTeste());
    }
}
