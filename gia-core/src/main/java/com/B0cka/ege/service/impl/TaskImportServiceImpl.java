package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.normalizer.QuestionsNormalizer;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.ImageImportService;
import com.B0cka.ege.service.TaskImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskImportServiceImpl implements TaskImportService {

    private final TaskRepository taskRepository;
    private final QuestionsNormalizer questionsNormalizer;
    private final TaskIdCache cache;
    private final ImageImportService imageImportService;

    private static final Pattern IMG_SRC_PATTERN = Pattern.compile(
            "(src\\s*=\\s*[\"'])([^\"']*?)([\"'])",
            Pattern.CASE_INSENSITIVE
    );

    @Override
    public int importTasksFromJson(List<TaskEntity> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            log.warn("Пустой список задач для импорта");
            return 0;
        }

        List<TaskEntity> tasksToImport = tasks.stream()
                .peek(t -> t.setId(null))
                .peek(t -> {
                    if (t.getImages() != null) {
                        for (var img : t.getImages()) {
                            img.setId(null);
                            img.setTask(t);

                            String fileName = Paths.get(img.getUrl()).getFileName().toString();
                            img.setUrl(imageImportService.getPublicUrl(fileName));
                        }
                    }

                    t.setQuestionHtml(replaceImageUrls(t.getQuestionHtml()));
                    t.setSolutionHtml(replaceImageUrls(t.getSolutionHtml()));
                })
                .peek(t -> t.setQuestions(
                        questionsNormalizer.normalize(t.getQuestions(), t.getTaskType(), t.getSubject())
                ))
                .collect(Collectors.toList());

        if (tasksToImport.isEmpty()) {
            log.warn("Нет задач для импорта");
            return 0;
        }

        taskRepository.saveAll(tasksToImport);
        log.info("✅ Импортировано {} задач (с нормализацией questions и обновлением URL картинок)", tasksToImport.size());
        cache.reg();
        return tasksToImport.size();
    }

    private String replaceImageUrls(String html) {
        if (html == null || html.isBlank()) return html;

        Matcher matcher = IMG_SRC_PATTERN.matcher(html);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String prefix = matcher.group(1);
            String oldSrc = matcher.group(2);
            String suffix = matcher.group(3);

            String fileName = Paths.get(oldSrc).getFileName().toString();

            if (fileName.toLowerCase().matches(".*\\.(png|jpg|jpeg|gif|svg)$")) {
                String newUrl = imageImportService.getPublicUrl(fileName);
                matcher.appendReplacement(sb, Matcher.quoteReplacement(prefix + newUrl + suffix));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}