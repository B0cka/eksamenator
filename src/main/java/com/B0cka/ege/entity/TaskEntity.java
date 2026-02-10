package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;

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

    private String subject;

    @Column(name = "external_id")
    private String externalId;

    @Column(columnDefinition = "TEXT")
    private String questionHtml;

    private String answer;

    private String taskType;

    @Column(columnDefinition = "TEXT")
    private String solutionHtml;

    private String source;

    @Override
    public String toString() {
        return "TaskEntity{" +
                "id=" + id +
                ", subject='" + subject + '\'' +
                ", externalId='" + externalId + '\'' +
                ", questionHtml='" + questionHtml + '\'' +
                ", answer='" + answer + '\'' +
                ", taskType='" + taskType + '\'' +
                ", solutionHtml='" + solutionHtml + '\'' +
                ", source='" + source + '\'' +
                '}';
    }
}