package com.B0cka.ege.dto.request;

import lombok.Data;

import java.util.List;

@Data
public class RequestDto {

    private List<String> links;

    public RequestDto(List<String> links) {
        this.links = links;
    }
}
