package com.B0cka.ege.service.impl;

import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuEgeParserService implements AdminServiceLink {

    @Value("${application.dog.name}")
    private String COOKIES;

    private final TaskRepository taskRepository;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    @Async
    public void parseAndSaveAsync(List<String> urls) {
        log.info("Начинаю фоновый парсинг {} ссылок...", urls.size());

        for (String url : urls) {
            log.info("Обрабатываю ссылку: {}", url);
            try {
                parseOnePage(url);

            } catch (Exception e) {
                log.error("Сбой при обработке {}: {}", url, e.getMessage());
            }
        }
        log.info("Парсинг завершен!");
    }

    private void parseOnePage(String url) throws Exception {
        Document doc = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .header("Cookie", COOKIES)
                .timeout(30000)
                .get();

        Elements blocks = doc.select(".prob_maindiv");
        if (blocks.isEmpty()) {
            log.warn("Пусто! Ссылка {} не содержит заданий или защита сработала.", url);
            return;
        }

        for (Element block : blocks) {
            TaskData data = extractTaskData(block, doc);

            if (data == null) continue;

            if (taskRepository.existsByExternalId(data.externalId)) {
                continue;
            }

            TaskEntity entity = TaskEntity.builder()
                    .source("RESHU")
                    .subject("rus")
                    .externalId(data.externalId)
                    .questionHtml(data.htmlText)
                    .answer(data.answer)
                    .solutionHtml(data.solution)
                    .taskType("UNKNOWN")
                    .build();

            taskRepository.save(entity);
        }
        log.info("Ссылка обработана, найдено заданий: {}", blocks.size());
    }

    private TaskData extractTaskData(Element block, Document doc) {
        try {

            String externalId = "???";
            Element numEl = block.selectFirst(".prob_nums a");
            if (numEl != null) externalId = numEl.text().trim();

            String blockId = block.id().replace("maindiv", "");
            Element bodyEl = doc.selectFirst("#body" + blockId);

            if (bodyEl == null) return null;

            Element clone = bodyEl.clone();
            clone.select(".solution, .probtext, .prob_nums, .minor, .prob_answer").remove();

            String htmlText = clone.html();

            String answer = "СКРЫТ";
            Element answerEl = block.selectFirst(".answer");
            if (answerEl != null) {
                answer = answerEl.text().replace("Ответ:", "").trim();
            }

            String solution = null;
            Element solEl = block.selectFirst(".solution");
            if (solEl != null) {
                solution = solEl.html();
            }

            return new TaskData(externalId, htmlText, answer, solution);
        } catch (Exception e) {
            return null;
        }
    }

    private record TaskData(String externalId, String htmlText, String answer, String solution) {}
}

