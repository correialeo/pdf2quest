package com.pdf2questao.aula;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LessonPretestQuestionRepository extends JpaRepository<LessonPretestQuestion, Long> {

    List<LessonPretestQuestion> findByLessonIdOrderByPosition(Long lessonId);

    void deleteByLessonId(Long lessonId);
}
