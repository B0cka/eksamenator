package com.B0cka.ege;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableCaching
@EnableAsync
public class EgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(EgeApplication.class, args);
    }
}