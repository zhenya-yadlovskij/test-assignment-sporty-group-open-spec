package com.sportygroup.f1betting;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Bootstraps the betting service and its Spring application context. */
@SpringBootApplication
public class F1BettingApplication {

    /** Starts the application using the supplied Spring Boot command-line arguments. */
    public static void main(String[] args) {
        SpringApplication.run(F1BettingApplication.class, args);
    }
}
