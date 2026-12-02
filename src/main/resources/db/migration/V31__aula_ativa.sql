-- Aula ativa: pre-teste (5 questoes no estilo da banca no slide 1, antes de estudar) e recordacao guiada (perguntas
-- abertas no fim da aula, respondidas por escrito e comparadas com os pontos-chave). Ficam fora das tabelas de quiz
-- de proposito: nao entram em desempenho, prioridades, caderno de erros nem revisoes.
CREATE TABLE lesson_pretest_question (
    id integer PRIMARY KEY AUTOINCREMENT,
    lesson_id bigint NOT NULL,
    position integer NOT NULL,
    statement clob NOT NULL,
    -- JSON: [{"letra": "A", "texto": "...", "explicacao": "..."}]
    alternatives clob NOT NULL,
    correct_answer varchar(5) NOT NULL,
    -- Questao real da banca seguida como modelo (id em question), quando houver.
    model_question_id bigint,
    selected_answer varchar(5),
    answered_at timestamp,
    created_at timestamp
);
CREATE INDEX ix_lesson_pretest_lesson ON lesson_pretest_question(lesson_id, position);

CREATE TABLE lesson_recall_prompt (
    id integer PRIMARY KEY AUTOINCREMENT,
    lesson_id bigint NOT NULL,
    position integer NOT NULL,
    prompt clob NOT NULL,
    key_points clob NOT NULL,
    answer clob,
    -- Autoavaliacao depois de comparar: completo, parcial, fraco.
    self_rating varchar(20),
    answered_at timestamp,
    created_at timestamp
);
CREATE INDEX ix_lesson_recall_lesson ON lesson_recall_prompt(lesson_id, position);
