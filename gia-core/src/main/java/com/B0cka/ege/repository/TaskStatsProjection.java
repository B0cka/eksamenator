package com.B0cka.ege.repository;

public interface TaskStatsProjection {
    String getType();
    Long getSolved();
    Long getNotSolved();
    Long getSumCount();
}