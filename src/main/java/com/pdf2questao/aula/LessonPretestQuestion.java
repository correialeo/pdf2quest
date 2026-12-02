package com.pdf2questao.aula;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Questao do pre-teste da aula: respondida no slide 1, ANTES de estudar (errar antes prepara a memoria para a
 * explicacao). Fica fora das tabelas de quiz: nao conta em desempenho, prioridades, caderno de erros nem revisoes.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class LessonPretestQuestion {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long lessonId;
    private Integer position;
    @Lob
    private String statement;
    /** JSON: [{"letra": "A", "texto": "...", "explicacao": "..."}], como em {@link QuizQuestion}. */
    @Lob
    private String alternatives;
    private String correctAnswer;
    /** Questao real da banca (id em question) seguida como modelo; nulo = sem modelo no sistema. */
    private Long modelQuestionId;
    private String selectedAnswer;
    private LocalDateTime answeredAt;
    private LocalDateTime createdAt = LocalDateTime.now();

    public List<QuizQuestion.Alternative> alternativeList() {
        try {
            return MAPPER.readValue(alternatives, new TypeReference<List<QuizQuestion.Alternative>>() { });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    public void setAlternativeList(List<QuizQuestion.Alternative> list) {
        try {
            this.alternatives = MAPPER.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean answered() {
        return selectedAnswer != null;
    }
}
