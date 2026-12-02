package com.pdf2questao.aula;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Pergunta da recordacao guiada no fim da aula: o usuario responde por escrito, de memoria, e so depois ve os
 * pontos-chave para comparar e se autoavaliar. Fora das metricas de quiz, como o pre-teste.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class LessonRecallPrompt {

    public static final java.util.Set<String> RATINGS = java.util.Set.of("completo", "parcial", "fraco");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long lessonId;
    private Integer position;
    @Lob
    private String prompt;
    /** O que uma boa resposta precisa conter (mostrado so depois que o usuario responde). */
    @Lob
    private String keyPoints;
    @Lob
    private String answer;
    /** Autoavaliacao depois de comparar: completo, parcial ou fraco (nulo = ainda nao avaliou). */
    private String selfRating;
    private LocalDateTime answeredAt;
    private LocalDateTime createdAt = LocalDateTime.now();

    public boolean answered() {
        return answer != null && !answer.isBlank();
    }
}
