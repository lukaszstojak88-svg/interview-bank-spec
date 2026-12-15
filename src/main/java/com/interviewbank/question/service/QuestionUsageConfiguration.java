package com.interviewbank.question.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link NoUsageQuestionUsageChecker} only when no other {@link QuestionUsageChecker} exists. A bean
 * method condition is evaluated after component scanning, so a scanned implementation always wins.
 */
@Configuration(proxyBeanMethods = false)
class QuestionUsageConfiguration {

    @Bean
    @ConditionalOnMissingBean(QuestionUsageChecker.class)
    QuestionUsageChecker noUsageQuestionUsageChecker() {
        return new NoUsageQuestionUsageChecker();
    }
}
