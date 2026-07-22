package com.B0cka.ege.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;

public interface ActivityAnalProjection {

    Long getTotalAttempts();
    LocalDateTime getSolvedTime();

}
