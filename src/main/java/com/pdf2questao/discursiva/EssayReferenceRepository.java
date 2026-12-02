package com.pdf2questao.discursiva;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EssayReferenceRepository extends JpaRepository<EssayReference, Long> {

    List<EssayReference> findByBancaIgnoreCaseOrderByExamDateDesc(String banca);
}
