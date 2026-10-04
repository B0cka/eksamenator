-- Run as schema owner after gia-core Liquibase changeSet product-metrics-v1.
-- Works for an already-created hint_generator role; no credentials are changed.
GRANT SELECT, INSERT ON ai_call_usage, ai_generation_results TO hint_generator;
