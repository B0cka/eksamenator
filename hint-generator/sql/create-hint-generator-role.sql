-- Роль для hint-generator: читает задания и попытки, пишет только task_hints и hint_generation_log.
--
-- Выполняет владелец таблиц (роль, под которой gia-core накатывает Liquibase) или суперпользователь,
-- после миграций create-task-hints и create-hint-generation-log:
--
--   psql -d ege -v hint_password="'<пароль>'" -f create-hint-generator-role.sql
--
-- Пароль в репозиторий не кладём — только через -v.

CREATE ROLE hint_generator LOGIN PASSWORD :hint_password;

GRANT CONNECT ON DATABASE :"DBNAME" TO hint_generator;
GRANT USAGE ON SCHEMA public TO hint_generator;

-- Кандидаты и приоритизация
GRANT SELECT ON ege_tasks, task_images, solved_tasks, variant_answers, variant_submissions TO hint_generator;

-- Результат. DELETE не выдаём: подсказки только добавляются и перезаписываются.
GRANT SELECT, INSERT, UPDATE ON task_hints TO hint_generator;
GRANT SELECT, INSERT ON hint_generation_log TO hint_generator;
GRANT SELECT, INSERT ON ai_call_usage, ai_generation_results TO hint_generator;
