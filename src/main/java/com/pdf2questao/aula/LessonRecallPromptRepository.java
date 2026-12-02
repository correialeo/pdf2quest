package com.pdf2questao.aula;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LessonRecallPromptRepository extends JpaRepository<LessonRecallPrompt, Long> {

    List<LessonRecallPrompt> findByLessonIdOrderByPosition(Long lessonId);

    void deleteByLessonId(Long lessonId);
}
