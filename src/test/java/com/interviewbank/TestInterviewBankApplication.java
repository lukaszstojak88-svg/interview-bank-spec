package com.interviewbank;

import org.springframework.boot.SpringApplication;

/** Runs the application against a throwaway PostgreSQL container, without Docker Compose. */
public class TestInterviewBankApplication {

    public static void main(String[] args) {
        SpringApplication.from(InterviewBankApplication::main)
                .with(ContainersConfig.class)
                .run(args);
    }
}
