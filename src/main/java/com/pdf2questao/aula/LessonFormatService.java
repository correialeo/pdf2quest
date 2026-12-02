package com.pdf2questao.aula;

import com.pdf2questao.concurso.PriorityService;
import com.pdf2questao.study.StudyTask;
import com.pdf2questao.study.StudyTaskRepository;
import com.pdf2questao.study.StudyTaskService;
import org.springframework.stereotype.Service;

/** Formato da aula de cada tarefa: minutos do bloco e peso da disciplina no edital do concurso da tarefa. */
@Service
public class LessonFormatService {

    private final StudyTaskRepository taskRepository;
    private final StudyTaskService taskService;
    private final PriorityService priorityService;

    public LessonFormatService(StudyTaskRepository taskRepository, StudyTaskService taskService,
                               PriorityService priorityService) {
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.priorityService = priorityService;
    }

    public LessonFormat forTask(Long taskId) {
        return taskId == null ? LessonFormat.unbounded()
                : taskRepository.findById(taskId).map(this::forTask).orElse(LessonFormat.unbounded());
    }

    public LessonFormat forTask(StudyTask task) {
        var weight = priorityService.weight(taskService.concursoOf(task), task.getSubject(), task.getTitle());
        return LessonFormat.of(task.getEstimatedMinutes(), weight.map(PriorityService.SubjectWeight::disciplina).orElse(null),
                weight.map(PriorityService.SubjectWeight::pontos).orElse(null),
                weight.map(PriorityService.SubjectWeight::totalDaProva).orElse(null));
    }
}
