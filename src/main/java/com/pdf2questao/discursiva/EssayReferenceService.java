package com.pdf2questao.discursiva;

import com.pdf2questao.scoring.ScoringCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Banco de discursivas reais da banca. So contam as aplicadas nos ultimos {@link #WINDOW_YEARS} anos, contados de
 * hoje: a banca muda o formato do caso e a grade, e um modelo antigo ensina o padrao errado.
 */
@Service
public class EssayReferenceService {

    public static final int WINDOW_YEARS = 3;
    /** Enunciado real com menos que isto e resumo, nao a discursiva como caiu. */
    static final int MIN_PROMPT_CHARS = 200;
    /** Mesmo enunciado (ou quase) da mesma prova: devolve o que ja existe em vez de duplicar. */
    static final double DUPLICATE_THRESHOLD = 0.8;

    private final EssayReferenceRepository repository;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public EssayReferenceService(EssayReferenceRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    EssayReferenceService(EssayReferenceRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Prova mais antiga que ainda vale como modelo. */
    public LocalDate cutoff() {
        return LocalDate.now(clock).minusYears(WINDOW_YEARS);
    }

    public boolean inWindow(EssayReference ref) {
        return ref.getExamDate() != null && !ref.getExamDate().isBefore(cutoff());
    }

    public record Registered(EssayReference reference, boolean duplicate) {
    }

    @Transactional
    public Registered register(EssayReference ref) {
        require(ref.getBanca(), "banca");
        require(ref.getOrgao(), "órgão");
        require(ref.getCargo(), "cargo");
        require(ref.getSource(), "fonte (link da prova ou \"PDF local: caminho\")");
        if (ref.getExamDate() == null) {
            throw new IllegalArgumentException("Informe a data da prova (AAAA-MM-DD); sem ela não dá para saber se "
                    + "está nos últimos " + WINDOW_YEARS + " anos.");
        }
        if (ref.getExamDate().isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("A data da prova (" + ref.getExamDate() + ") está no futuro.");
        }
        if (!inWindow(ref)) {
            throw new IllegalArgumentException("Prova de " + ref.getExamDate() + " está fora da janela: só contam "
                    + "discursivas aplicadas a partir de " + cutoff() + " (últimos " + WINDOW_YEARS + " anos).");
        }
        if (ref.getPrompt() == null || ref.getPrompt().strip().length() < MIN_PROMPT_CHARS) {
            throw new IllegalArgumentException("Registre o enunciado INTEGRAL, como caiu na prova (texto do caso, "
                    + "dados e comandos), não um resumo (mínimo " + MIN_PROMPT_CHARS + " caracteres).");
        }
        ref.setBanca(ref.getBanca().strip());
        ref.setPrompt(ref.getPrompt().strip());
        Set<String> tokens = tokens(ref.getPrompt());
        for (EssayReference other : repository.findByBancaIgnoreCaseOrderByExamDateDesc(ref.getBanca())) {
            if (ref.getExamDate().equals(other.getExamDate())
                    && similarity(tokens, tokens(other.getPrompt())) >= DUPLICATE_THRESHOLD) {
                return new Registered(other, true);
            }
        }
        return new Registered(repository.save(ref), false);
    }

    public record Listing(LocalDate desde, List<EssayReference> discursivas, int foraDaJanela) {
    }

    /**
     * Discursivas da banca na janela, mais recentes primeiro. {@code termo} filtra por orgao, cargo, area ou
     * disciplinas (sem diferenciar acentos).
     */
    public Listing ofBanca(String banca, String termo) {
        List<EssayReference> all = repository.findByBancaIgnoreCaseOrderByExamDateDesc(banca == null ? "" : banca.strip());
        String t = termo == null || termo.isBlank() ? null : ScoringCalculator.normalize(termo);
        List<EssayReference> matching = all.stream().filter(r -> t == null || ScoringCalculator.normalize(
                String.join(" ", nz(r.getOrgao()), nz(r.getCargo()), nz(r.getArea()), nz(r.getSubjects()))).contains(t))
                .toList();
        List<EssayReference> inside = matching.stream().filter(this::inWindow).toList();
        return new Listing(cutoff(), inside, matching.size() - inside.size());
    }

    public EssayReference find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Discursiva real " + id + " não existe."));
    }

    /** Palavras de 4+ letras e numeros, como na deteccao de pergunta repetida do quiz. */
    static Set<String> tokens(String text) {
        Set<String> out = new HashSet<>();
        for (String t : ScoringCalculator.normalize(text == null ? "" : text).split("[^a-z0-9]+")) {
            if (t.length() >= 4 || !t.isEmpty() && Character.isDigit(t.charAt(0))) {
                out.add(t);
            }
        }
        return out;
    }

    /** Fracao das palavras do texto menor que tambem estao no maior (pega copia mesmo com trechos acrescentados). */
    static double similarity(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        return common.size() / (double) Math.min(a.size(), b.size());
    }

    /** Palavras em comum sobre o total (Jaccard): mede se o caso novo e uma reescrita do modelo. */
    static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(a);
        common.retainAll(b);
        return common.size() / (double) (a.size() + b.size() - common.size());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Informe " + field + ".");
        }
    }
}
