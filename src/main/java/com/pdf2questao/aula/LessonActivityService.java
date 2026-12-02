package com.pdf2questao.aula;

import com.pdf2questao.question.QuestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Aula ativa: o pre-teste (questoes no estilo da banca no slide 1, antes de estudar) e a recordacao guiada (perguntas
 * abertas no fim, respondidas de memoria e comparadas com os pontos-chave). As duas ficam em tabelas proprias, fora
 * dos quizzes: nao entram em desempenho, prioridades, caderno de erros, flashcards nem revisoes.
 */
@Service
public class LessonActivityService {

    public static final int PRETEST_SIZE = 5;
    public static final int MIN_RECALL = 3;
    public static final int MAX_RECALL = 5;
    static final int MIN_PROMPT = 25;
    static final int MIN_KEY_POINTS = 60;

    private final LessonRepository lessonRepository;
    private final LessonPretestQuestionRepository pretestRepository;
    private final LessonRecallPromptRepository recallRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuestionRepository questionRepository;

    public LessonActivityService(LessonRepository lessonRepository, LessonPretestQuestionRepository pretestRepository,
                                 LessonRecallPromptRepository recallRepository, QuizRepository quizRepository,
                                 QuizQuestionRepository quizQuestionRepository, QuestionRepository questionRepository) {
        this.lessonRepository = lessonRepository;
        this.pretestRepository = pretestRepository;
        this.recallRepository = recallRepository;
        this.quizRepository = quizRepository;
        this.quizQuestionRepository = quizQuestionRepository;
        this.questionRepository = questionRepository;
    }

    /** Questao do pre-teste como o agente envia. Letra nula na alternativa = A, B, C... pela ordem. */
    public record NewPretest(String statement, List<QuizQuestion.Alternative> alternatives, String correct,
                             Long model) {
    }

    /** Pergunta da recordacao guiada e o que a boa resposta precisa conter. */
    public record NewRecall(String prompt, String keyPoints) {
    }

    // ---- gravacao (agente) ----

    /**
     * Troca o pre-teste e/ou a recordacao da aula (lista nula = mantem o que ja existe). Trocar apaga as respostas
     * anteriores daquela parte. Tudo e conferido antes de gravar: falhando uma regra, nada muda.
     */
    @Transactional
    public void replace(Long lessonId, List<NewPretest> pretest, List<NewRecall> recall) {
        if (!lessonRepository.existsById(lessonId)) {
            throw new IllegalArgumentException("Aula " + lessonId + " não encontrada.");
        }
        List<LessonPretestQuestion> questions = pretest == null ? null
                : pretestQuestions(lessonId, pretest, fixationFingerprints(lessonId));
        List<LessonRecallPrompt> prompts = recall == null ? null : recallPrompts(lessonId, recall);
        if (questions != null) {
            pretestRepository.deleteByLessonId(lessonId);
            pretestRepository.flush();
            pretestRepository.saveAll(questions);
        }
        if (prompts != null) {
            recallRepository.deleteByLessonId(lessonId);
            recallRepository.flush();
            recallRepository.saveAll(prompts);
        }
    }

    /** Questao (enunciado e alternativas) com que o pre-teste nao pode se parecer: as de fixacao da aula. */
    public record QuestionText(String statement, List<String> alternatives) {
    }

    /**
     * Confere o pre-teste e a recordacao sem gravar (lista nula = nao confere aquela parte). Usado antes de criar a
     * aula, com as questoes de fixacao que vao junto: a aula so e criada se tudo passar.
     */
    public void check(List<NewPretest> pretest, List<NewRecall> recall, List<QuestionText> fixation) {
        if (pretest != null) {
            pretestQuestions(null, pretest, fixation == null ? List.of() : fixation.stream()
                    .map(f -> QuestionSimilarity.Fingerprint.of(f.statement(), f.alternatives())).toList());
        }
        if (recall != null) {
            recallPrompts(null, recall);
        }
    }

    private List<LessonPretestQuestion> pretestQuestions(Long lessonId, List<NewPretest> items,
                                                         List<QuestionSimilarity.Fingerprint> fixation) {
        if (items.size() != PRETEST_SIZE) {
            throw new IllegalArgumentException("O pré-teste tem exatamente " + PRETEST_SIZE + " questões (recebidas: "
                    + items.size() + ").");
        }
        List<QuestionSimilarity.Fingerprint> seen = new ArrayList<>();
        List<LessonPretestQuestion> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            NewPretest item = items.get(i);
            String label = "Pré-teste, questão " + (i + 1) + ": ";
            if (item == null || blank(item.statement())) {
                throw new IllegalArgumentException(label + "falta o enunciado.");
            }
            List<QuizQuestion.Alternative> alternatives = alternatives(item.alternatives(), label);
            String correct = blank(item.correct()) ? null : item.correct().strip().toUpperCase(Locale.ROOT);
            if (correct == null || alternatives.stream().noneMatch(a -> a.letra().equals(correct))) {
                throw new IllegalArgumentException(label + "a resposta \"" + item.correct()
                        + "\" não é uma das alternativas.");
            }
            if (item.model() != null && !questionRepository.existsById(item.model())) {
                throw new IllegalArgumentException(label + "o modelo #" + item.model() + " não existe; use o id de "
                        + "uma questão real de exemplos_da_banca.");
            }
            var fp = QuestionSimilarity.Fingerprint.of(item.statement(),
                    alternatives.stream().map(QuizQuestion.Alternative::texto).toList());
            if (seen.stream().anyMatch(fp::repeats)) {
                throw new IllegalArgumentException(label + "repete outra questão do pré-teste.");
            }
            if (fixation.stream().anyMatch(fp::repeats)) {
                throw new IllegalArgumentException(label + "repete uma questão de fixação da aula: o pré-teste "
                        + "cobre os mesmos conceitos com outras questões (senão a fixação vira releitura).");
            }
            seen.add(fp);
            LessonPretestQuestion q = new LessonPretestQuestion();
            q.setLessonId(lessonId);
            q.setPosition(i + 1);
            q.setStatement(item.statement().strip());
            q.setAlternativeList(alternatives);
            q.setCorrectAnswer(correct);
            q.setModelQuestionId(item.model());
            out.add(q);
        }
        return out;
    }

    private static List<QuizQuestion.Alternative> alternatives(List<QuizQuestion.Alternative> raw, String label) {
        if (raw == null || raw.size() < 2 || raw.size() > 5) {
            throw new IllegalArgumentException(label + "use de 2 a 5 alternativas (FCC: 5).");
        }
        List<QuizQuestion.Alternative> out = new ArrayList<>();
        Set<String> letters = new HashSet<>();
        Set<String> texts = new HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            QuizQuestion.Alternative a = raw.get(i);
            String letter = a == null || blank(a.letra()) ? String.valueOf((char) ('A' + i))
                    : a.letra().strip().toUpperCase(Locale.ROOT);
            if (a == null || blank(a.texto())) {
                throw new IllegalArgumentException(label + "a alternativa " + letter + " está vazia.");
            }
            if (blank(a.explicacao())) {
                throw new IllegalArgumentException(label + "a alternativa " + letter + " precisa da explicação de "
                        + "por que está certa ou errada (aparece depois que o usuário responde).");
            }
            if (!letters.add(letter) || !texts.add(a.texto().strip().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(label + "alternativa " + letter + " repetida.");
            }
            out.add(new QuizQuestion.Alternative(letter, a.texto().strip(), a.explicacao().strip()));
        }
        return out;
    }

    private List<QuestionSimilarity.Fingerprint> fixationFingerprints(Long lessonId) {
        List<QuestionSimilarity.Fingerprint> out = new ArrayList<>();
        for (Quiz quiz : quizRepository.findByLessonIdOrderByCreatedAt(lessonId)) {
            for (QuizQuestion q : quizQuestionRepository.findByQuizIdOrderByPosition(quiz.getId())) {
                out.add(QuestionSimilarity.Fingerprint.of(q.getStatement(),
                        q.alternativeList().stream().map(QuizQuestion.Alternative::texto).toList()));
            }
        }
        return out;
    }

    private List<LessonRecallPrompt> recallPrompts(Long lessonId, List<NewRecall> items) {
        if (items.size() < MIN_RECALL || items.size() > MAX_RECALL) {
            throw new IllegalArgumentException("A recordação guiada tem de " + MIN_RECALL + " a " + MAX_RECALL
                    + " perguntas (recebidas: " + items.size() + ").");
        }
        Set<String> seen = new HashSet<>();
        List<LessonRecallPrompt> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            NewRecall item = items.get(i);
            String label = "Recordação, pergunta " + (i + 1) + ": ";
            if (item == null || blank(item.prompt()) || item.prompt().strip().length() < MIN_PROMPT) {
                throw new IllegalArgumentException(label + "escreva a pergunta inteira (mínimo " + MIN_PROMPT
                        + " caracteres), pedindo para explicar, comparar, aplicar a um caso ou justificar.");
            }
            if (blank(item.keyPoints()) || item.keyPoints().strip().length() < MIN_KEY_POINTS) {
                throw new IllegalArgumentException(label + "os pontos-chave dizem o que a boa resposta precisa conter "
                        + "(mínimo " + MIN_KEY_POINTS + " caracteres): é com eles que o usuário confere a própria "
                        + "resposta.");
            }
            if (!seen.add(item.prompt().strip().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(label + "pergunta repetida.");
            }
            LessonRecallPrompt p = new LessonRecallPrompt();
            p.setLessonId(lessonId);
            p.setPosition(i + 1);
            p.setPrompt(item.prompt().strip());
            p.setKeyPoints(item.keyPoints().strip());
            out.add(p);
        }
        return out;
    }

    // ---- leitura ----

    public List<LessonPretestQuestion> pretest(Long lessonId) {
        return pretestRepository.findByLessonIdOrderByPosition(lessonId);
    }

    public List<LessonRecallPrompt> recall(Long lessonId) {
        return recallRepository.findByLessonIdOrderByPosition(lessonId);
    }

    // ---- respostas (tela) ----

    /** Resposta do pre-teste: correta? e quantas certas ate agora (de quantas respondidas). */
    public record PretestAnswer(String correctAnswer, boolean correct, int acertos, int respondidas, int total) {
    }

    /**
     * Grava a resposta do pre-teste. Vale so a primeira: o pre-teste mede o "antes de estudar", entao responder de
     * novo depois da aula nao troca o registro.
     */
    @Transactional
    public PretestAnswer answerPretest(Long lessonId, Long questionId, String selected) {
        LessonPretestQuestion q = pretestRepository.findById(questionId)
                .filter(x -> x.getLessonId().equals(lessonId))
                .orElseThrow(() -> new IllegalArgumentException("Questão do pré-teste não encontrada nesta aula."));
        String letter = blank(selected) ? null : selected.strip().toUpperCase(Locale.ROOT);
        if (letter == null || q.alternativeList().stream().noneMatch(a -> a.letra().equals(letter))) {
            throw new IllegalArgumentException("Alternativa inválida: " + selected);
        }
        if (!q.answered()) {
            q.setSelectedAnswer(letter);
            q.setAnsweredAt(LocalDateTime.now());
            pretestRepository.save(q);
        }
        List<LessonPretestQuestion> all = pretest(lessonId);
        int answered = (int) all.stream().filter(LessonPretestQuestion::answered).count();
        int right = (int) all.stream().filter(x -> x.answered() && x.getSelectedAnswer().equals(x.getCorrectAnswer()))
                .count();
        return new PretestAnswer(q.getCorrectAnswer(), q.getSelectedAnswer().equals(q.getCorrectAnswer()), right,
                answered, all.size());
    }

    /** Grava (ou atualiza) a resposta escrita de memoria e devolve os pontos-chave para comparar. */
    @Transactional
    public LessonRecallPrompt saveRecall(Long lessonId, Long promptId, String answer) {
        LessonRecallPrompt p = prompt(lessonId, promptId);
        if (blank(answer)) {
            throw new IllegalArgumentException("Escreva o que você lembra antes de ver os pontos-chave.");
        }
        p.setAnswer(answer.strip());
        p.setAnsweredAt(LocalDateTime.now());
        return recallRepository.save(p);
    }

    /** Autoavaliacao depois de comparar com os pontos-chave: completo, parcial ou fraco. */
    @Transactional
    public LessonRecallPrompt rateRecall(Long lessonId, Long promptId, String rating) {
        LessonRecallPrompt p = prompt(lessonId, promptId);
        String r = blank(rating) ? null : rating.strip().toLowerCase(Locale.ROOT);
        if (r == null || !LessonRecallPrompt.RATINGS.contains(r)) {
            throw new IllegalArgumentException("Autoavaliação: completo, parcial ou fraco.");
        }
        if (!p.answered()) {
            throw new IllegalArgumentException("Responda antes de se autoavaliar.");
        }
        p.setSelfRating(r);
        return recallRepository.save(p);
    }

    private LessonRecallPrompt prompt(Long lessonId, Long promptId) {
        return recallRepository.findById(promptId).filter(x -> x.getLessonId().equals(lessonId))
                .orElseThrow(() -> new IllegalArgumentException("Pergunta da recordação não encontrada nesta aula."));
    }

    // ---- resumo (agente) ----

    public record PretestItem(int numero, String enunciado, String resposta, String suaResposta, Boolean acertou,
                              Long modelo) {
    }

    public record RecallItem(int numero, String pergunta, String pontosChave, String suaResposta,
                             String autoavaliacao) {
    }

    /**
     * O que o usuario fez nas partes ativas da aula: o pre-teste (o que ja sabia antes de estudar) e a recordacao
     * (o que conseguiu explicar de memoria no fim, com a autoavaliacao).
     */
    public record Summary(Long aulaId, int preTesteAcertos, int preTesteRespondidas, int preTesteTotal,
                          List<PretestItem> preTeste, int recordacaoRespondidas, List<RecallItem> recordacao) {
    }

    public Summary summary(Long lessonId) {
        if (!lessonRepository.existsById(lessonId)) {
            throw new IllegalArgumentException("Aula " + lessonId + " não encontrada.");
        }
        List<PretestItem> pre = pretest(lessonId).stream().map(q -> new PretestItem(q.getPosition(),
                q.getStatement(), q.getCorrectAnswer(), q.getSelectedAnswer(),
                q.answered() ? q.getSelectedAnswer().equals(q.getCorrectAnswer()) : null, q.getModelQuestionId()))
                .toList();
        List<RecallItem> rec = recall(lessonId).stream().map(p -> new RecallItem(p.getPosition(), p.getPrompt(),
                p.getKeyPoints(), p.getAnswer(), p.getSelfRating())).toList();
        return new Summary(lessonId, (int) pre.stream().filter(x -> Boolean.TRUE.equals(x.acertou())).count(),
                (int) pre.stream().filter(x -> x.suaResposta() != null).count(), pre.size(), pre,
                (int) rec.stream().filter(x -> x.suaResposta() != null).count(), rec);
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
