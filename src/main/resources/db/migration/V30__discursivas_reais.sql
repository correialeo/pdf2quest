-- Discursivas reais da banca (enunciado integral, como caiu na prova), modelo para as discursivas ineditas.
-- exam_date e a data da prova: so as dos ultimos 3 anos contam como modelo.
CREATE TABLE essay_reference (
    id integer PRIMARY KEY AUTOINCREMENT,
    banca varchar(255) NOT NULL,
    orgao varchar(255) NOT NULL,
    cargo varchar(255) NOT NULL,
    area varchar(255),
    exam_date date NOT NULL,
    kind varchar(255),
    prompt clob NOT NULL,
    max_lines integer,
    max_score float,
    published_criteria clob,
    subjects varchar(1000),
    source varchar(2000) NOT NULL,
    notes clob,
    created_at timestamp
);
CREATE INDEX IF NOT EXISTS ix_essay_reference_banca ON essay_reference(banca, exam_date);

-- Discursiva inedita: o padrao da banca observado, as discursivas reais usadas de modelo (ids), os topicos do edital
-- cobrados (ids de edital_topic) e a tarefa do cronograma.
ALTER TABLE essay ADD COLUMN style_notes clob;
ALTER TABLE essay ADD COLUMN reference_ids varchar(500);
ALTER TABLE essay ADD COLUMN edital_topic_ids varchar(500);
ALTER TABLE essay ADD COLUMN task_id bigint;
