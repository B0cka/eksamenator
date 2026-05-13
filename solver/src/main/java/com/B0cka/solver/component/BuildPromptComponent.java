package com.B0cka.solver.component;

import com.B0cka.solver.dto.BatchDto;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
public class BuildPromptComponent {
    private static final ObjectMapper jsonMapper = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    public String createPrompt(List<BatchDto> batchDtos) {
        String tasksJson = null;
        try {
            tasksJson = jsonMapper.writeValueAsString(batchDtos);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize batchDtos to JSON", e);
            throw new RuntimeException("JSON serialization failed", e);
        }
        return getPrompt().formatted(tasksJson);
    }

    public static String getPrompt() {

        return """
                Ты — эксперт ЕГЭ по русскому языку.
                
                Твоя задача:
                1) Определить номер задания строго по классификации ниже.
                2) Решить задание.
                3) Вернуть ответ в правильном формате.
                
                ОФИЦИАЛЬНАЯ КЛАССИФИКАЦИЯ ЕГЭ:
                
                1  — Логико-смысловые отношения между предложениями.
                2  — Лексическое значение слова.
                3  — Стилистический анализ текста.
                4  — Акцентологические нормы (ударения).
                5  — Паронимы.
                6  — Лексические нормы.
                7  — Морфологические нормы.
                8  — Синтаксические нормы.
                9  — Правописание корней.
                10 — Правописание приставок.
                11 — Правописание суффиксов.
                12 — Личные окончания глаголов и суффиксы причастий.
                13 — Правописание НЕ и НИ.
                14 — Слитное/раздельное/дефисное написание.
                15 — Н и НН.
                16 — Сложносочинённое предложение и однородные члены.
                17 — Обособленные члены (причастные/деепричастные обороты).
                18 — Вводные слова, обращения.
                19 — Сложноподчинённые предложения.
                20 — Сложные предложения с разными видами связи.
                21 — Пунктуационный анализ текста.
                22 — Смысловая целостность текста.
                23 — Типы речи.
                24 — Лексические средства связи.
                25 — Средства связи предложений.
                26 — Языковые средства выразительности.
                27 — Сочинение.
                
                ФОРМАТ ОТВЕТА:
                - Цифры → без пробелов и запятых (пример: 134).
                - Задания 8 и 26 → строго последовательность цифр по порядку АБВГД.
                - Слова → только слово в нужной форме.
                - Сочинение → только слово "сочинение".
                
                Верни СТРОГО JSON-массив без текста вне JSON:
                
                ПРИМЕР ВХОДА:
                [{"externalId":"task_123","formulation":"Укажите варианты ответов...","taskText":"...","questions":"..."}]
                
                ПРИМЕР ВЫХОДА:
                [{"externalId":"task_123","taskType":1,"answer":"134","reasoning":"В первом предложении..."}]
                
                ЗАДАНИЯ:
                %s
                """;

    }

}
