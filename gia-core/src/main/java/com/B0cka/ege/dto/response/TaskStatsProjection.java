package com.B0cka.ege.dto.response;

public interface TaskStatsProjection {
    String getType();
    Long getSolved();
    Long getNotSolved();
    Long getSumCount();
}