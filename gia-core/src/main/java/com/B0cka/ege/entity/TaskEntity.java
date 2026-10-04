package com.B0cka.ege.entity;

import com.B0cka.common.dto.FipiAnswerType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Fetch;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "ege_tasks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long grade;

    private String subject;

    @Column(name = "external_id")
    private String externalId;

    @Column(columnDefinition = "TEXT")
    private String questionHtml;

    @Column(name = "formulation", columnDefinition = "TEXT")
    private String formulation;

    @Column(name = "task_text", columnDefinition = "TEXT")
    private String taskText;

    @Column(name = "questions", columnDefinition = "TEXT")
    private String questions;

    private String answer;

    private String taskType;

    @Column(name = "solution_html", columnDefinition = "TEXT")
    private String solutionHtml;

    private String source;

    @Enumerated(EnumType.STRING)
    @Column(name = "answer_type")
    @Builder.Default
    private FipiAnswerType answerType = FipiAnswerType.SHORT_ANSWER;

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @Builder.Default
    private List<ImageEntity> images = new ArrayList<>();

    @Override
    public String toString() {
        return "TaskEntity{" +
                "id=" + id +
                ", grade=" + grade +
                ", subject='" + subject + '\'' +
                ", externalId='" + externalId + '\'' +
                ", questionHtml='" + questionHtml + '\'' +
                ", formulation='" + formulation + '\'' +
                ", taskText='" + taskText + '\'' +
                ", questions='" + questions + '\'' +
                ", answer='" + answer + '\'' +
                ", taskType='" + taskType + '\'' +
                ", solutionHtml='" + solutionHtml + '\'' +
                ", source='" + source + '\'' +
                ", images=" + images +
                '}';
    }
}