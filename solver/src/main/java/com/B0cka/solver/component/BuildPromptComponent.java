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

    public String preparationTasks(List<BatchDto> batchDtos) {
        StringBuilder tasksBlock = new StringBuilder();
        for (int i = 0; i < batchDtos.size(); i++) {
            BatchDto task = batchDtos.get(i);

            try {
                String taskJson = jsonMapper.writeValueAsString(task);

                tasksBlock
                        .append("### TASK ")
                        .append(i + 1)
                        .append(":\n")
                        .append(taskJson)
                        .append("\n\n");

            } catch (JsonProcessingException e) {
                log.error("Failed to serialize task {}", task.getExternalId(), e);
            }
        }
        return tasksBlock.toString().trim();
    }

    public String buildClassifierPrompt(List<BatchDto> batchDtos) {
        String tasksJson = preparationTasks(batchDtos);

        return """
        Ты — классификатор заданий ЕГЭ по русскому языку.
        Твоя задача: определить номер задания (1-26) для каждого текста.
        
        ИНСТРУКЦИЯ ПО КЛАССИФИКАЦИИ (Смотри на маркеры):
        
        [ТЕКСТ И АНАЛИЗ]
        1-3: Есть большой текст. 1=пропущенное слово, 2=значение слова, 3=стиль текста.
        22-26: Есть текст + вопросы к нему. 22=содержание, 23=типы речи, 24=лексика, 25=связь, 26=средства выразительности.
        
        [СПИСКЫ СЛОВ/ПРЕДЛОЖЕНИЙ]
        4: Ударения (слова КАПСОМ).
        5: Паронимы (НЕВЕРНО употреблено слово).
        6-7: Исправьте ошибку (лишнее слово / форма слова).
        8: Соответствие (Ошибка -> Предложение).
        
        [ПРОПУСКИ БУКВ (ОРФОГРАФИЯ)]
        9: Корни (гар/гор, раст/рос).
        10: Приставки (пре/при, з/с).
        11: Суффиксы (н/нн, суффиксы сущ/глаг).
        12: Окончания глаголов и причастий (-ешь, -ит, -ущ-).
        13: НЕ/НИ (слитно/раздельно).
        14: Слитно/Дефис/Раздельно (наречия, союзы).
        15: Н и НН (цифры на месте н/нн).
        
        [ЦИФРЫ НА МЕСТЕ ЗНАКОВ (ПУНКТУАЦИЯ)]
        16: Запятые (однородные, ССП).
        17: Обособления (причастные/деепричастные обороты).
        18: Вводные слова/обращения.
        19: СПП (придаточные, союзы который/где/что).
        20: Сложная конструкция (стык союзов).
        21: Анализ знака (тире/двоеточие/запятые по правилу).
        
        ФОРМАТ ОТВЕТА:
        Строго JSON массив объектов: [{"externalId": "id_из_запроса", "taskType": 9}, ...]
        Никакого лишнего текста.
        
        ЗАДАЧИ ДЛЯ КЛАССИФИКАЦИИ:
        %s
        """.formatted(tasksJson);
    }

    public String buildSolverPrompt(List<BatchDto> batchDtos) {
        String tasksJson = preparationTasks(batchDtos);

        return """
    Ты — эксперт ЕГЭ по русскому языку. Решай задания ТОЧНО и ВНИМАТЕЛЬНО.
    
    ВАЖНО:
    - taskType УЖЕ определён. НЕ определяй тип заново!
    - Используй правила для этого типа задания.
    - Обрабатывай каждую задачу НЕЗАВИСИМО.
    
    ФОРМАТ ОТВЕТА (СТРОГО):
    
    ### Для заданий с цифрами (1, 9, 13, 16-21):
    - Цифры писать СЛИТНО, без пробелов и запятых. Пример: "1234"
    
    ### Для заданий со словами (2, 5-7, 14):
    - Слова в НИЖНЕМ РЕГИСТРЕ, СЛИТНО, без пробелов. Пример: "тожепоэтому"
    
    ### Для заданий с буквами (8, 26):
    - Ответ — последовательность цифр по порядку АБВГД. Пример: "1324"
    
    ОБЯЗАТЕЛЬНЫЕ ПОЛЯ:
    1. "externalId" — тот же, что во входе
    2. "taskType" — число из входных данных
    3. "answer" — ответ в формате выше
    4. "solutionHtml" — ОДНО предложение, БЕЗ кавычек, БЕЗ переносов
    
   
    ПРИМЕРЫ:
    ... (твои примеры) ...
    
    ЗАДАНИЯ ДЛЯ РЕШЕНИЯ:
    %s
    """.formatted(tasksJson);
    }
}