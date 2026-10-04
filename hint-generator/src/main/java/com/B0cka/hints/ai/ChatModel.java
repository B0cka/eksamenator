package com.B0cka.hints.ai;

/** Одна модель за OpenAI-совместимым /chat/completions: промпт → message.content. */
public interface ChatModel {

    String complete(String prompt);

    /** Провайдер из настроек роли — для логов. */
    String provider();

    /** Идентификатор модели у провайдера — пишется в task_hints. */
    String model();
}
