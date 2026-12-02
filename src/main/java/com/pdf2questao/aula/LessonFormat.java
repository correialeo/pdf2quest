package com.pdf2questao.aula;

import java.util.Locale;

/**
 * Formato da aula de uma tarefa do cronograma: o tamanho cabe no bloco e o tom segue o peso da disciplina no edital.
 * <ul>
 *   <li><b>objetiva</b> (disciplina de pouco peso no edital; sem peso conhecido, bloco curto): engenharia reversa da banca. Abre com o slide
 *   "Como a FCC cobra", ensina só o que as questões reais cobram, do que mais cai ao que menos cai, e cada slide é
 *   curto (regra como a banca pergunta, pegadinha, questão).</li>
 *   <li><b>completa</b>: a aula didática de sempre, mas também dentro do tempo do bloco.</li>
 * </ul>
 * Nos dois, o texto escrito tem teto de caracteres proporcional aos minutos do bloco: a leitura ocupa cerca de metade
 * dele e o resto fica para as questões de fixação e o quiz.
 */
public record LessonFormat(String modo, Integer minutosDoBloco, Integer maxCaracteres, String disciplinaDoEdital,
                           Double pontosNoEdital, Double percentualDaProva, String motivo, String comoEscrever) {

    public static final String OBJECTIVE = "objetiva";
    public static final String FULL = "completa";
    /** Sem peso conhecido no edital, bloco ate este tamanho = aula objetiva. */
    public static final int OBJECTIVE_MAX_MINUTES = 45;
    /** Disciplina com ate esta fatia dos pontos das provas objetivas = aula objetiva. */
    public static final double OBJECTIVE_MAX_SHARE = 0.05;
    /** Caracteres de aula por minuto de bloco (~700/min de leitura atenta x metade do bloco). */
    public static final int CHARS_PER_MINUTE = 350;
    public static final int MIN_BUDGET = 9_000;
    /** Texto corrido minimo por slide de conteudo na aula objetiva (na completa, LessonDidactics.MIN_PROSE). */
    public static final int OBJECTIVE_MIN_PROSE = 400;

    public boolean objective() {
        return OBJECTIVE.equals(modo);
    }

    /** Sem tarefa (aula avulsa): completa e sem teto. */
    public static LessonFormat unbounded() {
        return new LessonFormat(FULL, null, null, null, null, null, "aula sem tarefa do cronograma: sem teto de tamanho",
                guide(FULL, null));
    }

    /**
     * @param minutes   minutos planejados do bloco (nulo = sem teto)
     * @param subject   disciplina do edital que a tarefa cobre (nulo se nao bate com o perfil)
     * @param points    pontos dela na prova (peso x questoes)
     * @param total     total de pontos das provas objetivas
     */
    public static LessonFormat of(Integer minutes, String subject, Double points, Double total) {
        Double share = points == null || total == null || total <= 0 ? null : points / total;
        // Com o peso no edital, ele decide (bloco curto de TI, que vale metade da prova, continua completo); sem
        // peso conhecido, decide o tamanho do bloco. O teto de caracteres vale nos dois casos.
        boolean objective = share != null ? share <= OBJECTIVE_MAX_SHARE
                : minutes != null && minutes <= OBJECTIVE_MAX_MINUTES;
        String modo = objective ? OBJECTIVE : FULL;
        Integer budget = minutes == null ? null : Math.max(MIN_BUDGET, minutes * CHARS_PER_MINUTE);
        String sharePct = share == null ? null : String.format(Locale.ROOT, "%.1f%%", share * 100);
        StringBuilder why = new StringBuilder();
        if (minutes != null) {
            why.append("bloco de ").append(minutes).append(" min");
        }
        if (share != null) {
            if (!why.isEmpty()) {
                why.append("; ");
            }
            why.append(subject).append(" vale ").append(fmt(points)).append(" de ").append(fmt(total))
                    .append(" pontos (").append(sharePct).append(" da prova)");
        }
        if (why.isEmpty()) {
            why.append("sem minutos nem peso no edital");
        }
        why.append(" → aula ").append(modo);
        return new LessonFormat(modo, minutes, budget, subject, points,
                share == null ? null : Math.round(share * 1000) / 10.0, why.toString(), guide(modo, budget));
    }

    private static String guide(String modo, Integer budget) {
        String size = budget == null ? "" : " Teto: " + budget + " caracteres no 'conteudo' (o sistema recusa acima "
                + "disso; se o tópico não cabe, ensine o que mais cai e deixe o resto para outra tarefa).";
        if (OBJECTIVE.equals(modo)) {
            return "AULA OBJETIVA (engenharia reversa da banca). Antes de escrever, leia as questões reais da banca "
                    + "sobre o tópico (exemplos_da_banca, provas_da_banca) e conte o que cai. O PRIMEIRO slide é "
                    + "\"=== Como a FCC cobra\" (ou o nome da banca): os assuntos do tópico do mais cobrado ao menos "
                    + "cobrado, o formato típico do enunciado, as alternativas-armadilha que se repetem e o que nunca "
                    + "caiu (dispensado de propósito). Depois, um slide curto por assunto, na ordem de incidência: "
                    + ":::simples de 2 ou 3 frases, a regra do jeito que a banca pergunta (texto corrido, mínimo "
                    + OBJECTIVE_MIN_PROSE + " caracteres), a pegadinha e a questão de fixação. Item do edital pouco "
                    + "cobrado ainda entra em coberturaEdital, mas pode ser ensinado num slide de \"Pontos rápidos\" "
                    + "(vários conceitos curtos). Sem história, sem doutrina que a banca não pede, sem número de "
                    + "dispositivo que ela não cobra. Quiz de 5 ou 6 perguntas." + size;
        }
        return "AULA COMPLETA: a aula didática de sempre (DIDÁTICA e TESTE DO LEIGO), na ordem do que mais cai ao "
                + "que menos cai. Quiz de 6 a 10 perguntas." + size;
    }

    private static String fmt(Double d) {
        return d == null ? "?" : d % 1 == 0 ? String.valueOf(d.longValue()) : String.valueOf(d);
    }
}
