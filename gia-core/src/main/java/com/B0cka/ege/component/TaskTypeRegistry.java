package com.B0cka.ege.component;

import com.B0cka.ege.enums.EgeRussianTask;
import com.B0cka.ege.enums.OgeRussianTask;
import org.springframework.stereotype.Component;

@Component
public class TaskTypeRegistry {

    public long getTotalTaskCount(Long grade, String subject) {
        if (grade == 11L) return EgeRussianTask.values().length;  // 27
        if (grade == 9L) return OgeRussianTask.values().length;   // 13
        return 0;
    }

    public String getDescription(Long grade, String subject, String taskType) {
        if (grade == null || subject == null || taskType == null) {
            return "Задание " + taskType;
        }

        // Только русский язык пока
        if (!"rus".equalsIgnoreCase(subject) && !"russian".equalsIgnoreCase(subject)) {
            return "Задание " + taskType;
        }

        try {
            int typeNum = Integer.parseInt(taskType);

            if (grade == 11L) {
                // ЕГЭ
                for (EgeRussianTask task : EgeRussianTask.values()) {
                    if (task.getTaskNumber() == typeNum) {
                        return task.toString();
                    }
                }
            } else if (grade == 9L) {
                // ОГЭ
                for (OgeRussianTask task : OgeRussianTask.values()) {
                    if (task.getTaskNumber() == typeNum) {
                        return task.toString();
                    }
                }
            }
        } catch (NumberFormatException e) {
            // taskType не число (например, "FIPI") — fallback
        }

        return "Задание " + taskType;
    }
}