package com.pdf2questao.mcp;

import com.pdf2questao.discursiva.Essay;
import com.pdf2questao.discursiva.EssayReference;
import com.pdf2questao.discursiva.EssayReferenceService;
import com.pdf2questao.discursiva.EssayService;
import org.springaicommunity.mcp.annotation.McpArg;
import org.springaicommunity.mcp.annotation.McpPrompt;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Discursiva: o Claude cria o estudo de caso, o usuario escreve no sistema e o Claude corrige. */
@Component
public class EssayMcpTools {

    private final EssayService essayService;
    private final EssayReferenceService references;
    private final McpConcurso mcpConcurso;
    private final String baseUrl;

    public EssayMcpTools(EssayService essayService, EssayReferenceService references, McpConcurso mcpConcurso, @Value("${server.port:8080}") int port) {
        this.mcpConcurso = mcpConcurso;
        this.essayService = essayService;
        this.references = references;
        this.baseUrl = "http://localhost:" + port;
    }

    // ---- roteiro ----

    @McpPrompt(name = "nova_discursiva", title = "Nova discursiva no padrão da banca",
            description = "Roteiro para criar o enunciado/caso de uma discursiva inédita a partir das discursivas "
                    + "reais da banca (últimos 3 anos) e do edital do concurso.")
    public String newEssayPrompt(
            @McpArg(name = "tarefa", description = "Id da tarefa do cronograma (opcional).", required = false) String tarefa,
            @McpArg(name = "tema", description = "Tema pedido (opcional; vazio = escolha pelo edital).", required = false)
            String tema,
            @McpArg(name = "concurso", description = "Concurso (id ou parte do nome; vazio = o ativo).", required = false)
            String concurso) {
        return """
                Crie o ENUNCIADO/CASO de uma discursiva inédita %s%s, que pareça a discursiva REAL da banca. O sistema \
                só aceita com evidência: %d discursivas reais da mesma banca aplicadas desde %s (janela de %d anos a \
                partir de hoje), o padrão observado e os tópicos do edital. Não pule etapas.

                1. EDITAL. listar_concursos (banca, perfil, edital). Leia no PDF do edital (ler_edital com termos \
                "Discursiva, Estudo de Caso") as regras da prova discursiva: nº de questões, modalidade, se é \
                interdisciplinar, sobre qual conteúdo versa (ex.: "Conhecimentos Básicos" = a prova P1 do perfil), \
                linhas, nota máxima, mínimo, o que vale e o que não vale ponto, casos de nota zero. Depois \
                topicos_do_edital(prova=...) para os ids dos tópicos que a discursiva pode cobrar.

                2. DISCURSIVAS REAIS (crucial). discursivas_da_banca(banca): o que já está no sistema, só na janela. \
                Se houver menos de %d, ou nenhuma da mesma área, pesquise as provas discursivas da MESMA banca \
                aplicadas a partir de %s, primeiro da mesma área/cargo (fisco, planejamento/orçamento, controle, \
                finanças públicas; ex.: SEFAZ-SP AFRE, SEFAZ-GO, SEFAZ-CE, SEFAZ-PI, Prefeitura de SP AMCI, TCEs, \
                PGEs) e depois de outras áreas. Fontes: PDFs da prova (os do usuário em ~/Downloads e os já \
                importados; pesquisar_provas da PCI Concursos; site da banca), padrões de resposta/grades publicados. \
                LEIA o enunciado inteiro e registre cada uma com registrar_discursiva_real (texto integral, data \
                da prova, linhas, nota, grade se houver, fonte). Prova sem data confirmada ou fora da janela não entra.

                3. PADRÃO DA BANCA. Compare as discursivas lidas e escreva o que OBSERVOU (separado do que é \
                hipótese): tamanho do caso, se traz dados/tabelas/documentos, cenário (órgão fictício, ente \
                federativo), quantos comandos e como são pedidos (enumerados, "a)", "b)"; verbos: "explique", \
                "proponha", "indique"), se pede solução/parecer, extensão, como a grade distribui os pontos (conteúdo \
                × língua/estrutura). Isso vai em 'padraoDaBanca'.

                4. ESCRITA. Escreva o caso cruzando o padrão com o edital: tópicos do edital da prova certa, de 2+ \
                disciplinas se o edital pedir caso interdisciplinar, com o nível do cargo. Imite o formato; não copie \
                nem parafraseie nenhum caso real (o sistema recusa). Critérios no formato da grade da banca, somando \
                a nota máxima do edital. Chame criar_discursiva com modelos (ids), topicosDoEdital, prova, \
                interdisciplinar e tarefaId.

                5. ENTREGA. Passe ao usuário só o link, o tempo e as linhas, e os modelos usados (órgão/ano). NÃO \
                mostre a resposta esperada nem a grade comentada na conversa. A tela mostra só o enunciado: o \
                usuário escreve à mão no caderno e, para corrigir, manda a foto ou o texto (corrigir_discursiva com \
                'texto' = a transcrição).
                """.formatted(tema == null || tema.isBlank() ? "" : "sobre: " + tema,
                tarefa == null || tarefa.isBlank() ? "" : " (tarefa " + tarefa + "; leia a descrição em tarefas_de_hoje)",
                EssayService.MIN_REFERENCES, references.cutoff(), EssayReferenceService.WINDOW_YEARS,
                EssayService.MIN_REFERENCES, references.cutoff())
                + (concurso == null || concurso.isBlank() ? "" : "\nConcurso: " + concurso + ".");
    }

    // ---- discursivas reais ----

    public record RealEssayRegistered(Long id, boolean jaExistia, String orgao, LocalDate dataDaProva) {
    }

    @McpTool(name = "registrar_discursiva_real",
            description = "Guarda uma discursiva REAL de prova anterior (enunciado integral, como caiu), para servir de "
                    + "modelo. Só aceita provas aplicadas nos últimos 3 anos a partir de hoje. A mesma prova "
                    + "registrada de novo devolve a que já existe.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true))
    public RealEssayRegistered registerRealEssay(
            @McpToolParam(description = "Banca, ex.: FCC.") String banca,
            @McpToolParam(description = "Órgão, ex.: SEFAZ-SP.") String orgao,
            @McpToolParam(description = "Cargo, ex.: Auditor Fiscal da Receita Estadual.") String cargo,
            @McpToolParam(description = "Área/especialidade, ex.: Tecnologia da Informação.", required = false) String area,
            @McpToolParam(description = "Data em que a prova foi aplicada (AAAA-MM-DD).") String dataDaProva,
            @McpToolParam(description = "Modalidade, ex.: estudo de caso, dissertação, questões discursivas.",
                    required = false) String modalidade,
            @McpToolParam(description = "Enunciado INTEGRAL: texto do caso, dados e todos os comandos.") String enunciado,
            @McpToolParam(description = "Máximo de linhas.", required = false) Integer linhas,
            @McpToolParam(description = "Nota máxima.", required = false) Double notaMaxima,
            @McpToolParam(description = "Grade/padrão de resposta publicado pela banca, se houver.", required = false)
            String gradePublicada,
            @McpToolParam(description = "Disciplinas que o caso cruza, separadas por vírgula.", required = false)
            String disciplinas,
            @McpToolParam(description = "Onde leu: link da prova ou \"PDF local: caminho\".") String fonte,
            @McpToolParam(description = "Observações (formato, comandos, o que chamou atenção).", required = false)
            String observacoes) {
        EssayReference ref = new EssayReference();
        ref.setBanca(banca);
        ref.setOrgao(orgao);
        ref.setCargo(cargo);
        ref.setArea(area);
        try {
            ref.setExamDate(dataDaProva == null || dataDaProva.isBlank() ? null : LocalDate.parse(dataDaProva.strip()));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("Data da prova inválida: use AAAA-MM-DD.");
        }
        ref.setKind(modalidade);
        ref.setPrompt(enunciado);
        ref.setMaxLines(linhas);
        ref.setMaxScore(notaMaxima);
        ref.setPublishedCriteria(gradePublicada);
        ref.setSubjects(disciplinas);
        ref.setSource(fonte);
        ref.setNotes(observacoes);
        var r = references.register(ref);
        return new RealEssayRegistered(r.reference().getId(), r.duplicate(), r.reference().getOrgao(),
                r.reference().getExamDate());
    }

    public record RealEssay(Long id, String banca, String orgao, String cargo, String area, LocalDate dataDaProva,
                            String modalidade, String enunciado, Integer linhas, Double notaMaxima,
                            String gradePublicada, String disciplinas, String fonte, String observacoes) {
        static RealEssay of(EssayReference r) {
            return new RealEssay(r.getId(), r.getBanca(), r.getOrgao(), r.getCargo(), r.getArea(), r.getExamDate(),
                    r.getKind(), r.getPrompt(), r.getMaxLines(), r.getMaxScore(), r.getPublishedCriteria(),
                    r.getSubjects(), r.getSource(), r.getNotes());
        }
    }

    public record RealEssays(LocalDate desde, int total, int foraDaJanelaIgnoradas, List<RealEssay> discursivas) {
    }

    @McpTool(name = "discursivas_da_banca",
            description = "Discursivas REAIS da banca já guardadas no sistema, só as aplicadas nos últimos 3 anos "
                    + "(a data de corte vem em 'desde'), mais recentes primeiro, com o enunciado integral. Primeira "
                    + "fonte antes de criar_discursiva; se faltar, pesquise e registre com registrar_discursiva_real.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public RealEssays realEssays(
            @McpToolParam(description = "Banca, ex.: FCC.") String banca,
            @McpToolParam(description = "Filtro por órgão, cargo, área ou disciplina (opcional).", required = false)
            String termo) {
        var l = references.ofBanca(banca, termo);
        return new RealEssays(l.desde(), l.discursivas().size(), l.foraDaJanela(),
                l.discursivas().stream().map(RealEssay::of).toList());
    }

    public record Topic(Long id, String disciplina, String topico) {
    }

    @McpTool(name = "topicos_do_edital",
            description = "Tópicos do conteúdo programático do edital do concurso, com os ids que criar_discursiva "
                    + "pede em 'topicosDoEdital'. Com 'prova', só as disciplinas daquela prova do perfil (ex.: P1).",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public List<Topic> editalTopics(
            @McpToolParam(description = "Prova do perfil, ex.: P1 (vazio = todas).", required = false) String prova,
            @McpToolParam(description = McpConcurso.PARAM, required = false) String concurso) {
        var c = mcpConcurso.resolveOrCurrent(concurso);
        if (c == null || c.getScoringProfileId() == null) {
            throw new IllegalArgumentException("Concurso sem perfil de edital.");
        }
        return essayService.topics(c.getScoringProfileId(), prova).stream()
                .map(t -> new Topic(t.getId(), t.getSubject(), t.getTopic())).toList();
    }

    // ---- discursiva inedita ----

    public record EssayCreated(Long id, String titulo, String link, List<String> modelos) {
    }

    @McpTool(name = "criar_discursiva",
            description = "Cria o enunciado/caso de uma discursiva inédita para o usuário escrever no sistema (tempo e "
                    + "contador de linhas). Siga o prompt nova_discursiva. Exige ao menos 3 discursivas REAIS da "
                    + "mesma banca aplicadas nos últimos 3 anos (ids de discursivas_da_banca), o padrão observado "
                    + "e os tópicos do edital (topicos_do_edital). Recusa caso que repete um modelo. Não mostre a "
                    + "resposta esperada na conversa.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false))
    public EssayCreated createEssay(
            @McpToolParam(description = "Título, ex.: \"P3 – Estudo de caso: LOA e contingenciamento\".") String titulo,
            @McpToolParam(description = "Enunciado completo (caso, dados, comandos), como na prova real.") String enunciado,
            @McpToolParam(description = "Banca imitada.") String banca,
            @McpToolParam(description = "Critérios de correção com a pontuação de cada um, um por linha.") String criterios,
            @McpToolParam(description = "Tempo em minutos.", required = false) Integer tempoMinutos,
            @McpToolParam(description = "Máximo de linhas da folha de respostas (do edital).") Integer linhas,
            @McpToolParam(description = "Nota máxima (do edital, ex.: 120).") Double notaMaxima,
            @McpToolParam(description = "O que observou nas discursivas reais: formato do caso, dados, comandos, "
                    + "extensão, como a grade pontua.") String padraoDaBanca,
            @McpToolParam(description = "Ids das discursivas reais usadas de modelo (discursivas_da_banca).")
            List<Long> modelos,
            @McpToolParam(description = "Ids dos tópicos do edital que o caso cobra (topicos_do_edital).")
            List<Long> topicosDoEdital,
            @McpToolParam(description = "Prova do perfil cujo conteúdo a discursiva cobra, ex.: P1 quando o edital "
                    + "diz Conhecimentos Básicos (vazio = qualquer disciplina).", required = false) String prova,
            @McpToolParam(description = "true se o edital pede caso interdisciplinar (tópicos de 2+ disciplinas).",
                    required = false) Boolean interdisciplinar,
            @McpToolParam(description = "Id da tarefa do cronograma (tarefas_de_hoje).", required = false) Long tarefaId,
            @McpToolParam(description = McpConcurso.PARAM, required = false) String concurso) {
        Essay essay = mcpConcurso.in(concurso, () -> essayService.createFromBanca(new EssayService.NewEssay(titulo,
                enunciado, banca, criterios, tempoMinutos, linhas, notaMaxima, padraoDaBanca, modelos, topicosDoEdital,
                prova, Boolean.TRUE.equals(interdisciplinar), tarefaId)));
        List<String> used = EssayService.ids(essay.getReferenceIds()).stream().map(references::find)
                .map(r -> "#" + r.getId() + " " + r.getOrgao() + " " + r.getExamDate().getYear() + " – " + r.getCargo())
                .toList();
        return new EssayCreated(essay.getId(), essay.getTitle(), baseUrl + "/discursivas/" + essay.getId(), used);
    }

    public record EssaySummary(Long id, String titulo, String situacao, Double nota, Double notaMaxima,
                               LocalDateTime entregueEm, String link) {
    }

    @McpTool(name = "listar_discursivas",
            description = "Discursivas do usuário e a situação de cada uma (a fazer, corrigida).",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public List<EssaySummary> listEssays(
            @McpToolParam(description = McpConcurso.PARAM, required = false) String concurso) {
        return mcpConcurso.in(concurso, essayService::all).stream().map(e -> new EssaySummary(e.getId(), e.getTitle(),
                e.isCorrected() ? "corrigida" : e.isSubmitted() ? "entregue" : "a fazer", e.getScore(), e.getMaxScore(), e.getSubmittedAt(),
                baseUrl + "/discursivas/" + e.getId())).toList();
    }

    public record EssayText(Long id, String titulo, String banca, String enunciado, String criterios,
                            Integer linhasMaximas, int linhasUsadas, Long minutosEscrevendo, Integer tempoMinutos,
                            boolean entregue, String texto, Double nota, String correcao, String padraoDaBanca,
                            List<Long> modelos) {
    }

    @McpTool(name = "ler_discursiva",
            description = "Enunciado, critérios e o texto do usuário de uma discursiva, para corrigir. Traz o padrão "
                    + "da banca e os ids das discursivas reais de modelo (grade publicada em discursivas_da_banca).",
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false))
    public EssayText readEssay(@McpToolParam(description = "Id da discursiva.") Long id) {
        Essay e = essayService.find(id);
        return new EssayText(e.getId(), e.getTitle(), e.getBanca(), e.getPrompt(), e.getCriteria(), e.getMaxLines(),
                EssayService.lines(e.getText(), 70), e.getActiveMillis() == null ? null : e.getActiveMillis() / 60000,
                e.getTimeLimitMinutes(), e.isSubmitted(), e.getText(), e.getScore(), e.getFeedback(), e.getStyleNotes(),
                EssayService.ids(e.getReferenceIds()));
    }

    public record EssayCorrected(Long id, double nota, Double notaMaxima, String link) {
    }

    @McpTool(name = "corrigir_discursiva",
            description = "Grava a correção de uma discursiva. O usuário escreve à mão no caderno: peça a foto ou o "
                    + "texto da resposta e envie a transcrição em 'texto'. Nota e comentários em Markdown simples (nota "
                    + "por critério, o que faltou, erros de língua, como reescrever trechos). Corrija com o rigor da "
                    + "banca. Pode ser chamada de novo para refazer a correção.",
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true))
    public EssayCorrected correctEssay(
            @McpToolParam(description = "Id da discursiva.") Long id,
            @McpToolParam(description = "Nota final.") double nota,
            @McpToolParam(description = "Correção detalhada em Markdown (## títulos, listas com - , **negrito**).")
            String correcao,
            @McpToolParam(description = "Resposta do usuário, escrita à mão no caderno: transcreva fielmente da foto "
                    + "(ou cole o texto que ele mandou), com as quebras de parágrafo.", required = false) String texto) {
        Essay e = essayService.correct(id, nota, correcao, texto);
        return new EssayCorrected(e.getId(), e.getScore(), e.getMaxScore(), baseUrl + "/discursivas/" + e.getId());
    }
}
