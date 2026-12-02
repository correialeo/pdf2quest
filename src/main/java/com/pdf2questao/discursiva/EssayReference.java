package com.pdf2questao.discursiva;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Discursiva real de uma prova anterior (enunciado integral), modelo para as discursivas ineditas. */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class EssayReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String banca;
    private String orgao;
    private String cargo;
    private String area;
    /** Data em que a prova foi aplicada: define se a discursiva ainda vale como modelo (ultimos 3 anos). */
    private LocalDate examDate;
    /** Ex.: "estudo de caso", "dissertação", "questões discursivas". */
    private String kind;
    @Lob
    private String prompt;
    private Integer maxLines;
    private Double maxScore;
    /** Grade/padrao de resposta publicado pela banca, quando houver. */
    @Lob
    private String publishedCriteria;
    /** Disciplinas que o caso cruza, separadas por virgula. */
    private String subjects;
    /** Onde foi lida: link da prova ou "PDF local: caminho". */
    private String source;
    @Lob
    private String notes;
    private LocalDateTime createdAt = LocalDateTime.now();
}
