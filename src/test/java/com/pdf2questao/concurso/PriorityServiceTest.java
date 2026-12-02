package com.pdf2questao.concurso;

import com.pdf2questao.scoring.ScoringCalculator.RuleSpec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Nomes livres dos quizzes caem na disciplina certa do edital. */
class PriorityServiceTest {

    private static RuleSpec rule(String subject, String... aliases) {
        return new RuleSpec(subject, Set.of(aliases), 1, 10);
    }

    private final List<RuleSpec> rules = List.of(
            rule("Adm. Geral/Pública/Auditoria", "Administração Geral e Pública"),
            rule("Dir. Administrativo", "Direito Administrativo"),
            rule("Adm. Financeira e Orçamentária"),
            rule("Contabilidade Geral e Pública", "Contabilidade Geral"),
            rule("Direito Financeiro", "Finanças Públicas"),
            rule("Mat. Financeira/Estatística"),
            rule("Português", "Língua Portuguesa"));

    @Test
    void casaSiglaAbreviacaoEPrefixo() {
        assertEquals("Adm. Financeira e Orçamentária", PriorityService.match("AFO", rules).subject());
        assertEquals("Dir. Administrativo", PriorityService.match("Dir. Adm.", rules).subject());
        assertEquals("Contabilidade Geral e Pública", PriorityService.match("Contabilidade", rules).subject());
        assertEquals("Direito Financeiro", PriorityService.match("Dir. Financeiro", rules).subject());
        assertEquals("Mat. Financeira/Estatística", PriorityService.match("Mat. Fin.", rules).subject());
        assertEquals("Português", PriorityService.match("Língua Portuguesa", rules).subject());
        assertNull(PriorityService.match("Revisão", rules));
        assertNull(PriorityService.match("FCC", rules));
    }

    @Test
    void nomeDeTrilhaCaiNaDisciplinaPelosTopicosDoEdital() {
        List<RuleSpec> sefaz = List.of(new RuleSpec("Ciência de Dados e TI", Set.of(), 3, 40),
                new RuleSpec("Fluência de Dados", Set.of(), 2, 8),
                new RuleSpec("Adm. Geral/Pública/Auditoria", Set.of(), 1, 8),
                new RuleSpec("Português", Set.of(), 1, 10));
        java.util.Map<String, List<String>> topicos = new java.util.LinkedHashMap<>();
        topicos.put("Ciência de Dados e TI", List.of("Scrum Guide 2020", "Kanban", "Redes neurais, PLN, Deep Learning, LLMs",
                "Power BI: Power Query, M, modelagem, DAX, relacionamentos", "DAX: contextos e inteligência de tempo"));
        topicos.put("Fluência de Dados", List.of("ML, Deep Learning, IA e PLN", "LGPD"));
        topicos.put("Adm. Geral/Pública/Auditoria", List.of("Gestão por processos (BPM)", "Gestão de projetos (PMBOK, Scrum, Kanban)",
                "Gestão estratégica de pessoas"));
        topicos.put("Português", List.of("Intertextualidade e figuras de linguagem"));

        assertEquals("Ciência de Dados e TI", PriorityService.byEditalTopics(
                "DAX DAX I: medidas × colunas calculadas, CALCULATE e transição de contexto", topicos, sefaz).subject());
        assertEquals("Ciência de Dados e TI", PriorityService.byEditalTopics(
                "Power Query e linguagem M Power Query e linguagem M: tipos de dados", topicos, sefaz).subject());
        // PLN e Deep learning estão nos dois: empate fica com a de mais pontos.
        assertEquals("Ciência de Dados e TI", PriorityService.byEditalTopics("PLN PLN: tokenização", topicos, sefaz)
                .subject());
        assertNull(PriorityService.byEditalTopics("Simulado completo 1 – P1", topicos, sefaz));
    }
}
