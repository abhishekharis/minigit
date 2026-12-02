package com.coolstuff.minigit.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Spring Boot entry point for the minigit REST API. */
@SpringBootApplication
public class MinigitApplication {

    public static void main(String[] args) {
        SpringApplication.run(MinigitApplication.class, args);
    }
}
