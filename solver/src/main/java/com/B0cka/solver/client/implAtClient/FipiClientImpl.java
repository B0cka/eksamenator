package com.B0cka.solver.client.implAtClient;

import com.B0cka.common.dto.AnswerCheckDto;
import com.B0cka.common.dto.AnswerCheckedDto;
import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.dto.BatchDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FipiClientImpl implements FipiClient {

    private final RestTemplate fipiRestTemplate;

    // URL можно вынести в application.properties, но для простоты хардкодим или берем из конфига
    private static final String VERIFICATION_URL = "http://localhost:8082/parser/fipi/verifacate";
    // Если сервис на другом хосте, замени localhost на нужный адрес

    @Override
    public List<BatchDto> verificationOfAnswers(List<BatchDto> batchDtos) {
        if (batchDtos == null || batchDtos.isEmpty()) {
            return Collections.emptyList();
        }

        log.info("SUBJECT FIRST " + batchDtos.getFirst().getSubject());

        // 1. Подготовка данных для отправки
        // Берем только те задачи, у которых есть ID и ответ от AI
        List<AnswerCheckDto> requestList = batchDtos.stream()
                .filter(b -> b.getExternalId() != null && b.getAnswer() != null && !b.getAnswer().isEmpty())
                .map(b -> new AnswerCheckDto(b.getExternalId(), b.getAnswer()))
                .collect(Collectors.toList());

        if (requestList.isEmpty()) {
            log.warn("No valid answers to verify in batch");
            return Collections.emptyList();
        }

        try {
            log.debug("Sending {} answers for verification", requestList.size());

            // 2. Настройка заголовков
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<List<AnswerCheckDto>> entity = new HttpEntity<>(requestList, headers);

            // 3. Отправка запроса
            // Используем exchange для более гибкой обработки ответа
            ResponseEntity<List<AnswerCheckedDto>> response = fipiRestTemplate.exchange(
                    VERIFICATION_URL + "/" + batchDtos.getFirst().getSubject() ,
                    org.springframework.http.HttpMethod.POST,
                    entity,
                    new ParameterizedTypeReference<List<AnswerCheckedDto>>() {}
            );

            List<AnswerCheckedDto> checkedResults = response.getBody();

            if (checkedResults == null || checkedResults.isEmpty()) {
                log.warn("FIPI verification returned empty result");
                return Collections.emptyList();
            }

            // 4. Обработка результатов
            // Создаем Map для быстрого поиска статуса по ID
            Map<String, Boolean> verificationStatusMap = new HashMap<>();
            for (AnswerCheckedDto check : checkedResults) {
                if (check.getExternalId() != null) {
                    verificationStatusMap.put(check.getExternalId(), check.isRight());
                }
            }

            // 5. Фильтрация исходного списка
            // Возвращаем только те BatchDto, которые прошли проверку (right == true)
            List<BatchDto> verifiedBatches = batchDtos.stream()
                    .filter(batch -> {
                        Boolean isRight = verificationStatusMap.get(batch.getExternalId());
                        // Если ID нет в ответе сервиса, считаем задачу непроверенной/неудачной
                        return Boolean.TRUE.equals(isRight);
                    })
                    .collect(Collectors.toList());

            int successCount = verifiedBatches.size();
            int totalCount = batchDtos.size();
            log.info("Verification complete: {}/{} tasks passed", successCount, totalCount);

            return verifiedBatches;

        } catch (Exception e) {
            log.error("Error during FIPI verification call: {}", e.getMessage(), e);
            // В случае ошибки сети или сервера возвращаем пустой список,
            // чтобы в основном солвере эти задачи не были засчитаны как решенные.
            return Collections.emptyList();
        }
    }
}