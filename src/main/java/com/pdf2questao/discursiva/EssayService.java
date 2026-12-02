package com.pdf2questao.discursiva;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Discursivas: o Claude cria (enunciado, criterios, tempo, linhas), o usuario escreve na tela com o tempo correndo
 * e entrega; o Claude le e grava a correcao. Texto entregue nao muda mais.
 */
@Service
public class EssayService {

    /** Mais de 3 h num envio so e aba esquecida aberta, nao escrita. */
    private static final long MAX_DELTA = 3 * 3_600_000L;

    /** Discursivas reais da banca, dentro da janela, que o caso novo precisa ter lido. */
    public static final int MIN_REFERENCES = 3;
    /** Padrao da banca mais curto que isto e frase generica ("estilo FCC"), nao observacao. */
    static final int MIN_STYLE_CHARS = 300;
    /** Caso novo com tantas palavras em comum com um modelo e reescrita dele, nao caso inedito. */
    static final double COPY_THRESHOLD = 0.45;

    private final EssayRepository repository;
    private final com.pdf2questao.concurso.Workspace workspace;
    private final EssayReferenceService references;
    private final com.pdf2questao.concurso.ConcursoService concursoService;
    private final com.pdf2questao.simulado.review.EditalTopicRepository topicRepository;
    private final com.pdf2questao.scoring.ScoringGroupRepository groupRepository;
    private final com.pdf2questao.scoring.ScoringRuleRepository ruleRepository;
    private final com.pdf2questao.study.StudyTaskRepository taskRepository;

    public EssayService(EssayRepository repository, com.pdf2questao.concurso.Workspace workspace,
                        EssayReferenceService references, com.pdf2questao.concurso.ConcursoService concursoService,
                        com.pdf2questao.simulado.review.EditalTopicRepository topicRepository,
                        com.pdf2questao.scoring.ScoringGroupRepository groupRepository,
                        com.pdf2questao.scoring.ScoringRuleRepository ruleRepository,
                        com.pdf2questao.study.StudyTaskRepository taskRepository) {
        this.workspace = workspace;
        this.repository = repository;
        this.references = references;
        this.concursoService = concursoService;
        this.topicRepository = topicRepository;
        this.groupRepository = groupRepository;
        this.ruleRepository = ruleRepository;
        this.taskRepository = taskRepository;
    }

    /**
     * Discursiva inedita apoiada em evidencia. {@code prova} = prova do perfil cujo conteudo a discursiva cobra (ex.:
     * "P1" quando o edital diz que a discursiva versa sobre os Conhecimentos Basicos); vazio = qualquer disciplina do
     * edital. {@code interdisciplinar} = o edital pede caso interdisciplinar (topicos de 2+ disciplinas).
     */
    public record NewEssay(String title, String prompt, String banca, String criteria, Integer timeLimit,
                           Integer maxLines, Double maxScore, String styleNotes, List<Long> referenceIds,
                           List<Long> topicIds, String prova, boolean interdisciplinar, Long taskId) {
    }

    @Transactional
    public Essay createFromBanca(NewEssay in) {
        if (in.banca() == null || in.banca().isBlank()) {
            throw new IllegalArgumentException("Informe a banca imitada.");
        }
        if (in.criteria() == null || in.criteria().isBlank()) {
            throw new IllegalArgumentException("Informe os critérios de correção (um por linha, com a pontuação), "
                    + "no formato da grade da banca.");
        }
        if (in.maxLines() == null || in.maxScore() == null) {
            throw new IllegalArgumentException("Informe o máximo de linhas e a nota máxima do edital.");
        }
        if (in.styleNotes() == null || in.styleNotes().strip().length() < MIN_STYLE_CHARS) {
            throw new IllegalArgumentException("Descreva em 'padraoDaBanca' o que OBSERVOU nas discursivas reais "
                    + "(formato do caso, tamanho, dados fornecidos, comandos, extensão, como a grade pontua), com no mínimo "
                    + MIN_STYLE_CHARS + " caracteres.");
        }
        List<EssayReference> refs = checkReferences(in.banca(), in.referenceIds(), in.prompt());
        Long concursoId = in.taskId() != null ? concursoOfTask(in.taskId()) : workspace.currentId();
        List<com.pdf2questao.simulado.review.EditalTopic> topics =
                checkTopics(concursoId, in.topicIds(), in.prova(), in.interdisciplinar());

        Essay essay = workspace.as(concursoId, () -> create(in.title(), in.prompt(), in.banca().strip(), in.criteria(),
                in.timeLimit(), in.maxLines(), in.maxScore()));
        essay.setStyleNotes(in.styleNotes().strip());
        essay.setReferenceIds(join(refs.stream().map(EssayReference::getId).toList()));
        essay.setEditalTopicIds(join(topics.stream().map(com.pdf2questao.simulado.review.EditalTopic::getId).toList()));
        essay.setTaskId(in.taskId());
        return repository.save(essay);
    }

    private List<EssayReference> checkReferences(String banca, List<Long> ids, String prompt) {
        List<Long> distinct = ids == null ? List.of() : ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        java.util.List<String> problems = new java.util.ArrayList<>();
        java.util.List<EssayReference> ok = new java.util.ArrayList<>();
        java.util.Set<String> mine = EssayReferenceService.tokens(prompt);
        for (Long id : distinct) {
            EssayReference ref = references.find(id);
            if (!ref.getBanca().equalsIgnoreCase(banca.strip())) {
                problems.add("#" + id + " é da " + ref.getBanca() + ", não da " + banca.strip());
            } else if (!references.inWindow(ref)) {
                problems.add("#" + id + " é de " + ref.getExamDate() + ", antes de " + references.cutoff());
            } else {
                double sim = EssayReferenceService.jaccard(mine, EssayReferenceService.tokens(ref.getPrompt()));
                if (sim >= COPY_THRESHOLD) {
                    throw new IllegalArgumentException(String.format("O enunciado repete a discursiva real #%d "
                            + "(%s %s, %.0f%% das palavras em comum). Escreva um caso novo: imite o formato, não o "
                            + "texto.", id, ref.getOrgao(), ref.getExamDate().getYear(), sim * 100));
                }
                ok.add(ref);
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("Modelos inválidos: " + String.join("; ", problems) + ". Só valem "
                    + "discursivas reais da mesma banca aplicadas nos últimos " + EssayReferenceService.WINDOW_YEARS
                    + " anos (veja discursivas_da_banca).");
        }
        if (ok.size() < MIN_REFERENCES) {
            throw new IllegalArgumentException("Informe em 'modelos' ao menos " + MIN_REFERENCES + " discursivas reais "
                    + "da " + banca.strip() + " aplicadas desde " + references.cutoff() + " (ids de "
                    + "discursivas_da_banca; registre as que ler com registrar_discursiva_real). Recebi " + ok.size() + ".");
        }
        return ok;
    }

    private List<com.pdf2questao.simulado.review.EditalTopic> checkTopics(Long concursoId, List<Long> ids, String prova,
                                                                         boolean interdisciplinar) {
        Long profileId = concursoId == null ? null : concursoService.find(concursoId)
                .map(com.pdf2questao.concurso.Concurso::getScoringProfileId).orElse(null);
        if (profileId == null) {
            throw new IllegalArgumentException("O concurso não tem perfil de edital; grave-o com salvar_perfil_edital.");
        }
        List<com.pdf2questao.simulado.review.EditalTopic> all = topicRepository.findByScoringProfileIdOrderByPosition(profileId);
        if (all.isEmpty()) {
            throw new IllegalArgumentException("O edital do concurso não tem conteúdo programático gravado; grave-o "
                    + "com registrar_conteudo_programatico antes de criar a discursiva.");
        }
        java.util.Set<String> allowed = subjectsOf(profileId, prova);
        java.util.Map<Long, com.pdf2questao.simulado.review.EditalTopic> byId = new java.util.HashMap<>();
        all.forEach(t -> byId.put(t.getId(), t));
        List<Long> distinct = ids == null ? List.of() : ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            throw new IllegalArgumentException("Informe em 'topicosDoEdital' os ids dos tópicos do edital que o caso "
                    + "cobra (estrutura em registrar_conteudo_programatico / auditar_simulado).");
        }
        List<com.pdf2questao.simulado.review.EditalTopic> out = new java.util.ArrayList<>();
        for (Long id : distinct) {
            var t = byId.get(id);
            if (t == null) {
                throw new IllegalArgumentException("Tópico " + id + " não é do edital deste concurso.");
            }
            if (allowed != null && !allowed.contains(com.pdf2questao.scoring.ScoringCalculator.normalize(t.getSubject()))) {
                throw new IllegalArgumentException("Tópico " + id + " (" + t.getSubject() + ") não é da " + prova
                        + "; pelo edital a discursiva cobra só: " + String.join(", ", subjectNames(profileId, prova)) + ".");
            }
            out.add(t);
        }
        if (interdisciplinar && out.stream().map(t -> t.getSubject()).distinct().count() < 2) {
            throw new IllegalArgumentException("O edital pede caso interdisciplinar: os tópicos precisam ser de ao "
                    + "menos 2 disciplinas.");
        }
        return out;
    }

    /** Topicos do edital do perfil; com {@code prova}, so as disciplinas dela. */
    public List<com.pdf2questao.simulado.review.EditalTopic> topics(Long profileId, String prova) {
        java.util.Set<String> allowed = subjectsOf(profileId, prova);
        return topicRepository.findByScoringProfileIdOrderByPosition(profileId).stream().filter(t -> allowed == null
                || allowed.contains(com.pdf2questao.scoring.ScoringCalculator.normalize(t.getSubject())))
                .sorted(java.util.Comparator.comparing(com.pdf2questao.simulado.review.EditalTopic::getId)).toList();
    }

    /** Disciplinas (normalizadas) da prova do perfil; nulo = sem restricao. */
    private java.util.Set<String> subjectsOf(Long profileId, String prova) {
        if (prova == null || prova.isBlank()) {
            return null;
        }
        return subjectNames(profileId, prova).stream().map(com.pdf2questao.scoring.ScoringCalculator::normalize)
                .collect(java.util.stream.Collectors.toSet());
    }

    private List<String> subjectNames(Long profileId, String prova) {
        var groups = groupRepository.findByProfileIdOrderByPosition(profileId).stream()
                .filter(g -> g.getName().equalsIgnoreCase(prova.strip())).map(com.pdf2questao.scoring.ScoringGroup::getId)
                .toList();
        if (groups.isEmpty()) {
            throw new IllegalArgumentException("O perfil do edital não tem a prova \"" + prova + "\".");
        }
        return ruleRepository.findByGroupIdInOrderByPosition(groups).stream()
                .map(com.pdf2questao.scoring.ScoringRule::getSubject).toList();
    }

    private Long concursoOfTask(Long taskId) {
        if (!taskRepository.existsById(taskId)) {
            throw new IllegalArgumentException("Tarefa " + taskId + " não existe.");
        }
        Long c = concursoService.concursoOfTask(taskId);
        return c != null ? c : workspace.currentId();
    }

    public List<Essay> forTasks(java.util.Collection<Long> taskIds) {
        return taskIds == null || taskIds.isEmpty() ? List.of() : repository.findByTaskIdInOrderByCreatedAt(taskIds);
    }

    public static List<Long> ids(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(csv.split(",")).map(String::strip).filter(x -> !x.isEmpty()).map(Long::valueOf)
                .toList();
    }

    private static String join(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    public List<Essay> all() {
        return repository.findAllByOrderByCreatedAtDesc().stream().filter(e -> workspace.matches(e.getConcursoId()))
                .toList();
    }

    public Essay find(Long id) {
        return repository.findById(id).orElseThrow();
    }

    @Transactional
    public Essay create(String title, String prompt, String banca, String criteria, Integer timeLimit,
                        Integer maxLines, Double maxScore) {
        if (title == null || title.isBlank() || prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("A discursiva precisa de título e enunciado.");
        }
        Essay essay = new Essay();
        essay.setTitle(title.strip());
        essay.setPrompt(prompt.strip());
        essay.setBanca(banca);
        essay.setCriteria(criteria == null ? null : criteria.strip());
        essay.setTimeLimitMinutes(timeLimit);
        essay.setMaxLines(maxLines);
        essay.setMaxScore(maxScore);
        essay.setConcursoId(workspace.currentId());
        return repository.save(essay);
    }

    /** Salvamento automatico do rascunho; {@code millis} = tempo escrevendo desde o ultimo envio. */
    @Transactional
    public Essay saveDraft(Long id, String text, Long millis) {
        Essay essay = find(id);
        if (essay.isSubmitted()) {
            throw new IllegalStateException("Esta discursiva já foi entregue.");
        }
        if (essay.getStartedAt() == null) {
            essay.setStartedAt(LocalDateTime.now());
        }
        essay.setText(text);
        long add = millis == null ? 0 : Math.max(0, Math.min(millis, MAX_DELTA));
        essay.setActiveMillis((essay.getActiveMillis() == null ? 0 : essay.getActiveMillis()) + add);
        essay.setUpdatedAt(LocalDateTime.now());
        return repository.save(essay);
    }

    @Transactional
    public Essay submit(Long id, String text, Long millis) {
        Essay essay = saveDraft(id, text, millis);
        essay.setSubmittedAt(LocalDateTime.now());
        return repository.save(essay);
    }

    /** Correcao do Claude: nota e comentarios (Markdown). So depois de entregue. */
    @Transactional
    public Essay correct(Long id, double score, String feedback) {
        return correct(id, score, feedback, null);
    }

    /**
     * Correcao do Claude. A resposta e escrita a mao no caderno: {@code text} e a transcricao dela (da foto ou digitada
     * pelo usuario) e fica guardada como a resposta entregue.
     */
    @Transactional
    public Essay correct(Long id, double score, String feedback, String text) {
        Essay essay = find(id);
        if (text != null && !text.isBlank()) {
            essay.setText(text.strip());
            if (essay.getSubmittedAt() == null) {
                essay.setSubmittedAt(LocalDateTime.now());
            }
        }
        if (!essay.isSubmitted()) {
            throw new IllegalStateException("Sem a resposta: peça ao usuário a foto ou o texto do que escreveu no "
                    + "caderno e envie a transcrição em 'texto'.");
        }
        if (score < 0 || essay.getMaxScore() != null && score > essay.getMaxScore()) {
            throw new IllegalArgumentException("Nota fora da escala (0 a " + essay.getMaxScore() + ").");
        }
        essay.setScore(score);
        essay.setFeedback(feedback);
        essay.setCorrectedAt(LocalDateTime.now());
        return repository.save(essay);
    }

    /**
     * Linhas que o texto ocuparia na folha de respostas: cada paragrafo quebra a cada {@code charsPerLine}
     * caracteres (estimativa; a folha manuscrita da FCC tem cerca de 70 caracteres por linha).
     */
    public static int lines(String text, int charsPerLine) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int lines = 0;
        for (String paragraph : text.strip().split("\\R")) {
            lines += Math.max(1, (int) Math.ceil(paragraph.strip().length() / (double) charsPerLine));
        }
        return lines;
    }
}
