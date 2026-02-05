package com.B0cka.ege.dto;

import lombok.Data;

@Data
public  class TaskData {
    public String externalId;
    String id;
    String text;
    public TaskData(String id, String text) { this.id = id; this.text = text; }
}