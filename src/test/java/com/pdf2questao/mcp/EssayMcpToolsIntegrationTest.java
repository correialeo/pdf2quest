package com.pdf2questao.mcp;

import com.pdf2questao.Pdf2QuestaoApplication;
import com.pdf2questao.discursiva.EssayService;
import com.pdf2questao.mcp.ExamMcpTools.GroupInput;
import com.pdf2questao.mcp.ExamMcpTools.SubjectInput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Discursiva inedita: discursivas reais da banca (ultimos 3 anos) + edital, escrita, entrega e correcao. */
@SpringBootTest(classes = Pdf2QuestaoApplication.class)
class EssayMcpToolsIntegrationTest {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + tempDir.resolve("test.db"));
        registry.add("pdf2questao.pdf-dir", () -> tempDir.resolve("pdfs").toString());
    }

    @Autowired
    EssayMcpTools essays;
    @Autowired
    EssayService essayService;
    @Autowired
    ExamMcpTools exam;
    @Autowired
    ReviewMcpTools review;
    @Autowired
    ConcursoMcpTools concursos;

    private static final String STYLE = "Caso de 15 a 25 linhas com ente fictício, dados numéricos e 3 comandos "
            .repeat(6);
    private static final String CRITERIA = "Comando a – 40\nComando b – 40\nComando c – 20\nLíngua – 20";

    private static String realPrompt(String tema) {
        StringBuilder sb = new StringBuilder("O Estado de " + tema + " apresentou no exercício ");
        for (int i = 0; i < 40; i++) {
            sb.append(tema).append(Integer.toString(i * 7919 + tema.length() * 104729, 36)).append(" ");
        }
        return sb.append(". Com base no caso, explique, proponha e indique.").toString();
    }

    private Long real(String orgao, LocalDate data) {
        return essays.registerRealEssay("FCC", orgao, "Auditor", "Gestão", data.toString(), "estudo de caso",
                realPrompt(orgao), 30, 100.0, null, "AFO, Contabilidade", "PDF local: x.pdf", null).id();
    }

    @Test
    void discursivaSoNasceComModelosReaisRecentesETopicosDoEdital() throws Exception {
        var profile = exam.saveProfile("Teste discursiva", null, null, List.of(
                new GroupInput("P1", null, List.of(new SubjectInput("AFO", List.of(), 2, 2.0),
                        new SubjectInput("Contabilidade", List.of(), 2, 2.0))),
                new GroupInput("P2", null, List.of(new SubjectInput("TI", List.of(), 2, 3.0)))), null, null);
        review.saveTopics(profile.id(), "AFO", List.of("Créditos adicionais", "Superávit financeiro"));
        review.saveTopics(profile.id(), "Contabilidade", List.of("Balanço Patrimonial"));
        review.saveTopics(profile.id(), "TI", List.of("SQL"));
        var c = concursos.createConcurso("Teste discursiva", null, null, "FCC", null, null, null, profile.id(), true);

        LocalDate today = LocalDate.now();
        assertThrows(IllegalArgumentException.class, () -> real("Velha", today.minusYears(3).minusDays(1)),
                "fora da janela de 3 anos");
        assertThrows(IllegalArgumentException.class, () -> essays.registerRealEssay("FCC", "X", "Y", null,
                today.toString(), null, "resumo curto", null, null, null, null, "link", null), "precisa do enunciado integral");
        Long a = real("SEFAZ-SP", today.minusMonths(6));
        Long b = real("SEFAZ-GO", today.minusYears(1));
        assertTrue(essays.registerRealEssay("FCC", "SEFAZ-GO", "Auditor", null, today.minusYears(1).toString(), null,
                realPrompt("SEFAZ-GO"), null, null, null, null, "outro link", null).jaExistia(), "mesma prova não duplica");

        var listing = essays.realEssays("fcc", null);
        assertEquals(2, listing.total());
        assertEquals("SEFAZ-SP", listing.discursivas().get(0).orgao(), "mais recente primeiro");
        assertEquals(today.minusYears(3), listing.desde());

        var p1 = essays.editalTopics("P1", null);
        assertEquals(3, p1.size(), "só AFO e Contabilidade");
        Long credito = topic(p1, "Créditos adicionais");
        Long bp = topic(p1, "Balanço Patrimonial");
        Long sql = topic(essays.editalTopics(null, null), "SQL");
        String prompt = "O Município Alfa encerrou o exercício com superávit financeiro apurado no Balanço Patrimonial "
                + "e pretende abrir crédito suplementar. Explique como apurar, os limites e proponha providências.";

        assertThrows(IllegalArgumentException.class, () -> create(prompt, List.of(a, b), List.of(credito, bp)),
                "precisa de 3 modelos");
        Long c3 = real("SEFAZ-CE", today.minusYears(2));
        assertThrows(IllegalArgumentException.class, () -> create(prompt, List.of(a, b, c3), List.of(credito)),
                "interdisciplinar pede 2 disciplinas");
        assertThrows(IllegalArgumentException.class, () -> create(prompt, List.of(a, b, c3), List.of(credito, sql)),
                "TI não é da P1");
        assertThrows(IllegalArgumentException.class, () -> create(realPrompt("SEFAZ-CE") + " Fim.",
                List.of(a, b, c3), List.of(credito, bp)), "cópia de modelo");

        var created = create(prompt, List.of(a, b, c3), List.of(credito, bp));
        assertEquals(3, created.modelos().size());
        assertTrue(created.modelos().get(0).contains("SEFAZ-SP"));

        assertThrows(IllegalStateException.class, () -> essays.correctEssay(created.id(), 80, "ok", null),
                "sem a resposta transcrita não corrige");
        assertEquals("a fazer", essays.listEssays(String.valueOf(c.id())).get(0).situacao());
        assertThrows(IllegalArgumentException.class, () -> essays.correctEssay(created.id(), 130, "x",
                "Primeiro parágrafo."));
        var corrected = essays.correctEssay(created.id(), 84.5, "## Conteúdo\n- faltou a LRF",
                "Primeiro parágrafo.\nSegundo parágrafo.");
        assertEquals(84.5, corrected.nota());
        var text = essays.readEssay(created.id());
        assertTrue(text.entregue());
        assertEquals(2, text.linhasUsadas());
        assertEquals(List.of(a, b, c3), text.modelos());
        assertFalse(text.padraoDaBanca().isBlank());
        assertEquals("corrigida", essays.listEssays(String.valueOf(c.id())).get(0).situacao());
        assertTrue(essays.newEssayPrompt(null, "superávit", null).contains(today.minusYears(3).toString()));
    }

    private static Long topic(List<EssayMcpTools.Topic> topics, String name) {
        return topics.stream().filter(t -> t.topico().equals(name)).findFirst().orElseThrow().id();
    }

    private EssayMcpTools.EssayCreated create(String prompt, List<Long> models, List<Long> topics) {
        return essays.createEssay("P3 – Caso", prompt, "FCC", CRITERIA, 90, 30, 120.0, STYLE, new ArrayList<>(models),
                new ArrayList<>(topics), "P1", true, null, null);
    }
}
