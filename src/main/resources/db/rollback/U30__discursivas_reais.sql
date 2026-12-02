-- Desfaz V30. Rodar manualmente e depois: DELETE FROM flyway_schema_history WHERE version = '30';
ALTER TABLE essay DROP COLUMN task_id;
ALTER TABLE essay DROP COLUMN edital_topic_ids;
ALTER TABLE essay DROP COLUMN reference_ids;
ALTER TABLE essay DROP COLUMN style_notes;
DROP TABLE essay_reference;
