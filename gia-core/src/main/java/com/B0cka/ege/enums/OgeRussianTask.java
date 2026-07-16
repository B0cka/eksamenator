package com.B0cka.ege.enums;

public enum OgeRussianTask {
    TASK_01(1, "Изложение"),
    TASK_02(2, "Синтаксический анализ (грамматическая основа)"),
    TASK_03(3, "Синтаксический анализ предложений (характеристика предложений)"),
    TASK_04(4, "Пунктуационный анализ предложений (установление соответствий)"),
    TASK_05(5, "Пунктуационный анализ (предложение)"),
    TASK_06(6, "Орфографический анализ слов"),
    TASK_07(7, "Орфографический анализ слов (орфограммы в тексте)"),
    TASK_08(8, "Грамматические (морфологические) нормы"),
    TASK_09(9, "Грамматическая синонимия словосочетаний"),
    TASK_10(10, "Анализ содержания текста"),
    TASK_11(11, "Анализ средств выразительности"),
    TASK_12(12, "Лексический анализ"),
    TASK_13(13, "Сочинение");

    private final int taskNumber;
    private final String description;

    OgeRussianTask(int taskNumber, String description) {
        this.taskNumber = taskNumber;
        this.description = description;
    }

    public int getTaskNumber() {
        return taskNumber;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return "Задание " + taskNumber + ": " + description;
    }
}