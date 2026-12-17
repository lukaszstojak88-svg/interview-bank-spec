package com.interviewbank.claude;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StructuredContentBlock;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.StructuredTextBlock;
import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import jakarta.annotation.PreDestroy;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * {@link ClaudeGateway} on the Anthropic Java SDK; the only class that uses {@code com.anthropic.*}.
 * Uses structured outputs (JSON schema from the response class), validates the result with Bean
 * Validation and asks once more with a description of the errors when it does not pass.
 * Logs only operation, model, duration, tokens and the validation result, never prompts or responses (FR-040).
 */
@Component
public class ClaudeGatewayImpl implements ClaudeGateway {

    private static final Logger log = LoggerFactory.getLogger(ClaudeGatewayImpl.class);

    private final ClaudeProperties properties;
    private final Validator validator;
    private final AnthropicClient client;

    public ClaudeGatewayImpl(ClaudeProperties properties, Validator validator,
            @Value("${ANTHROPIC_API_KEY:}") String apiKey) {
        this.properties = properties;
        this.validator = validator;
        this.client = apiKey == null || apiKey.isBlank() ? null : buildClient(properties, apiKey);
        if (client == null) {
            log.warn("ANTHROPIC_API_KEY is not set; AI features will answer 503, everything else works");
        }
    }

    private static AnthropicClient buildClient(ClaudeProperties properties, String apiKey) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(properties.timeout())
                .maxRetries(properties.maxRetries());
        if (properties.baseUrl() != null && !properties.baseUrl().isBlank()) {
            builder.baseUrl(properties.baseUrl());
        }
        return builder.build();
    }

    @Override
    public <T> T completeJson(ClaudeRequest request, Class<T> responseType) {
        if (client == null) {
            throw ClaudeUnavailableException.missingKey();
        }
        String correction = null;
        String lastProblem = "no attempt";
        for (int attempt = 0; attempt <= properties.maxValidationRetries(); attempt++) {
            long started = System.nanoTime();
            StructuredMessage<T> message = call(request, responseType, correction);
            long millis = (System.nanoTime() - started) / 1_000_000;
            Optional<T> parsed;
            try {
                parsed = firstText(message);
            } catch (AnthropicInvalidDataException e) {
                parsed = Optional.empty();
            }
            String problem = parsed.map(this::violations).orElse("response is not JSON matching the schema");
            log.info("claude operation={} model={} attempt={} durationMs={} inputTokens={} outputTokens={} valid={}",
                    request.operation(), properties.model(), attempt + 1, millis,
                    message.usage().inputTokens(), message.usage().outputTokens(), problem.isEmpty());
            if (problem.isEmpty()) {
                return parsed.orElseThrow();
            }
            lastProblem = problem;
            correction = "Your previous response was rejected: " + problem
                    + ". Return only JSON that matches the schema and all constraints.";
        }
        throw new ClaudeResponseInvalidException(lastProblem);
    }

    private <T> StructuredMessage<T> call(ClaudeRequest request, Class<T> responseType, String correction) {
        MessageCreateParams.Builder builder = MessageCreateParams.builder()
                .model(properties.model())
                .maxTokens(request.maxTokens())
                // effort first: outputConfig(responseType) below adds the JSON schema to this config
                .outputConfig(OutputConfig.builder()
                        .effort(OutputConfig.Effort.of(request.effort().apiValue())).build())
                .system(request.system())
                .addUserMessage(request.user());
        if (correction != null) {
            builder.addUserMessage(correction);
        }
        StructuredMessageCreateParams<T> params = builder.outputConfig(responseType).build();
        try {
            return client.messages().create(params);
        } catch (RateLimitException | InternalServerException | AnthropicIoException e) {
            // InternalServerException covers 5xx incl. overloaded (529), unavailable (503) and gateway timeout (504)
            log.warn("claude operation={} unavailable: {}", request.operation(), e.getClass().getSimpleName());
            throw ClaudeUnavailableException.unavailable(e);
        } catch (AnthropicServiceException e) {
            log.warn("claude operation={} api error status={}", request.operation(), e.statusCode());
            throw new ClaudeApiException(e);
        } catch (AnthropicInvalidDataException e) {
            throw new ClaudeResponseInvalidException("response could not be parsed");
        } catch (RuntimeException e) {
            // OkHttp wraps timeouts and connection failures in various runtime exceptions.
            if (hasCause(e, java.io.IOException.class)) {
                throw ClaudeUnavailableException.unavailable(e);
            }
            throw e;
        }
    }

    private static <T> Optional<T> firstText(StructuredMessage<T> message) {
        return message.content().stream()
                .map(StructuredContentBlock::text)
                .flatMap(Optional::stream)
                .map(StructuredTextBlock::text)
                .findFirst();
    }

    private <T> String violations(T value) {
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        return violations.stream()
                .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                .map(v -> v.getPropertyPath() + " " + v.getMessage())
                .collect(Collectors.joining("; "));
    }

    private static boolean hasCause(Throwable e, Class<? extends Throwable> type) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return true;
            }
        }
        return false;
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
        }
    }
}
