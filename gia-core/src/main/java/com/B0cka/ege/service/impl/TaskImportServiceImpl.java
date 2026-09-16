package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.normalizer.QuestionsNormalizer;
import com.B0cka.ege.entity.ImageEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.ImageImportService;
import com.B0cka.ege.service.TaskImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
    @Transactional
    public int importTasksFromJson(List<TaskEntity> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            log.warn("Пустой список задач для импорта");
            return 0;
        }

        List<String> externalIds = tasks.stream()
                .map(TaskEntity::getExternalId)
                .filter(id -> id != null && !id.isBlank())
                .toList();

        Map<String, TaskEntity> existingMap = taskRepository.findAllByExternalIdIn(externalIds)
                .stream()
                .collect(Collectors.toMap(TaskEntity::getExternalId, t -> t));

        List<TaskEntity> toSave = new ArrayList<>();
        int updatedCount = 0;
        int insertedCount = 0;

        for (TaskEntity incoming : tasks) {
            if (incoming.getExternalId() == null || incoming.getExternalId().isBlank()) {
                continue;
            }

            TaskEntity existing = existingMap.get(incoming.getExternalId());
            TaskEntity target;
            boolean isUpdate = existing != null;

            List<ImageEntity> incomingImages = incoming.getImages() != null
                    ? new ArrayList<>(incoming.getImages())
                    : new ArrayList<>();

            if (isUpdate) {
                target = existing;
                target.setGrade(incoming.getGrade());
                target.setSubject(incoming.getSubject());
                target.setTaskType(incoming.getTaskType());
                target.setSource(incoming.getSource());
                target.setAnswerType(incoming.getAnswerType());
                target.setFormulation(incoming.getFormulation());
                target.setTaskText(incoming.getTaskText());
                target.setAnswer(incoming.getAnswer());

                target.getImages().clear();
                updatedCount++;
            } else {
                target = incoming;
                target.setId(null);
                if (target.getImages() == null) {
                    target.setImages(new ArrayList<>());
                } else {
                    target.getImages().clear();
                }
                insertedCount++;
            }

            target.setQuestions(questionsNormalizer.normalize(
                    incoming.getQuestions(),
                    target.getTaskType(),
                    target.getSubject()
            ));
            target.setQuestionHtml(replaceImageUrls(incoming.getQuestionHtml()));
            target.setSolutionHtml(replaceImageUrls(incoming.getSolutionHtml()));

            for (var img : incomingImages) {
                String fileName = Paths.get(img.getUrl()).getFileName().toString();
                String newUrl = imageImportService.getPublicUrl(fileName);

                ImageEntity newImg = ImageEntity.builder()
                        .kind(img.getKind())
                        .position(img.getPosition())
                        .url(newUrl)
                        .task(target)
                        .build();
                target.getImages().add(newImg);
            }

            toSave.add(target);
        }

        if (toSave.isEmpty()) {
            log.warn("Нет валидных задач для импорта");
            return 0;
        }

        taskRepository.saveAll(toSave);
        log.info("✅ Импорт завершен: {} обновлено, {} добавлено (всего {})", updatedCount, insertedCount, toSave.size());

        cache.reg();

        return toSave.size();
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