package com.interviewbank.practice.service;

import static com.interviewbank.practice.PointStatus.COVERED;
import static com.interviewbank.practice.PointStatus.MISSING;
import static com.interviewbank.practice.PointStatus.PARTIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.practice.persistence.EvaluationSnapshot;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.AnswerEvaluationValidator;
import com.interviewbank.practice.service.evaluation.PointAssessment;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The evaluation must match the criteria of the question; red flags come only from its list (FR-027). */
class AnswerEvaluationValidatorTest {

    private static final List<String> CRITERIA = List.of("proxy AOP", "self-invocation omija proxy", "obejścia");
    private static final List<String> RED_FLAGS = List.of("myli proxy z dziedziczeniem", "twierdzi, że działa zawsze");

    private final AnswerEvaluationValidator validator = new AnswerEvaluationValidator();

    @Test
    void mapsPointsByTextInTheOrderOfTheCriteria() {
        AnswerEvaluation evaluation = new AnswerEvaluation(List.of(
                new PointAssessment("Obejścia ", PARTIAL, "brak AspectJ"),
                new PointAssessment("PROXY  AOP", COVERED, "dobrze"),
                new PointAssessment("self-invocation omija proxy", MISSING, null)),
                List.of(), "Feedback.", "Wskazówka.");

        EvaluationSnapshot snapshot = validator.validate(evaluation, CRITERIA, RED_FLAGS);

        assertThat(snapshot.points()).extracting(EvaluationSnapshot.Point::text).containsExactlyElementsOf(CRITERIA);
        assertThat(snapshot.points()).extracting(EvaluationSnapshot.Point::status)
                .containsExactly(COVERED, MISSING, PARTIAL);
        assertThat(snapshot.points().getFirst().comment()).isEqualTo("dobrze");
        assertThat(snapshot.feedback()).isEqualTo("Feedback.");
        assertThat(snapshot.betterAnswerHint()).isEqualTo("Wskazówka.");
    }

    @Test
    void mapsPointsByIndexWhenTheModelRewordedThem() {
        AnswerEvaluation evaluation = new AnswerEvaluation(List.of(
                new PointAssessment("proxy", COVERED, null),
                new PointAssessment("wywołanie wewnętrzne", PARTIAL, null),
                new PointAssessment("rozwiązania", MISSING, null)),
                List.of(), "f", "h");

        EvaluationSnapshot snapshot = validator.validate(evaluation, CRITERIA, RED_FLAGS);

        assertThat(snapshot.points()).extracting(EvaluationSnapshot.Point::text).containsExactlyElementsOf(CRITERIA);
        assertThat(snapshot.points()).extracting(EvaluationSnapshot.Point::status)
                .containsExactly(COVERED, PARTIAL, MISSING);
    }

    @Test
    void keepsOnlyKnownRedFlagsWithTheirTextFromTheQuestion() {
        AnswerEvaluation evaluation = new AnswerEvaluation(points(COVERED, COVERED, COVERED),
                List.of("Twierdzi, że działa zawsze", "nieznana red flaga", "twierdzi, że działa zawsze"), "f", "h");

        EvaluationSnapshot snapshot = validator.validate(evaluation, CRITERIA, RED_FLAGS);

        assertThat(snapshot.redFlagsHit()).containsExactly("twierdzi, że działa zawsze");
    }

    @Test
    void redFlagsOfAQuestionWithoutRedFlagsAreIgnored() {
        AnswerEvaluation evaluation = new AnswerEvaluation(points(COVERED, COVERED, COVERED), List.of("cokolwiek"),
                "f", "h");

        assertThat(validator.validate(evaluation, CRITERIA, List.of()).redFlagsHit()).isEmpty();
    }

    @Test
    void wrongNumberOfPointsIsAnInvalidResponse() {
        AnswerEvaluation tooFew = new AnswerEvaluation(points(COVERED, COVERED), List.of(), "f", "h");
        AnswerEvaluation tooMany = new AnswerEvaluation(points(COVERED, COVERED, COVERED, COVERED), List.of(),
                "f", "h");

        assertThatThrownBy(() -> validator.validate(tooFew, CRITERIA, RED_FLAGS))
                .isInstanceOf(ClaudeResponseInvalidException.class);
        assertThatThrownBy(() -> validator.validate(tooMany, CRITERIA, RED_FLAGS))
                .isInstanceOf(ClaudeResponseInvalidException.class);
    }

    @Test
    void missingStatusIsAnInvalidResponse() {
        AnswerEvaluation evaluation = new AnswerEvaluation(List.of(
                new PointAssessment("proxy AOP", COVERED, null),
                new PointAssessment("self-invocation omija proxy", null, null),
                new PointAssessment("obejścia", MISSING, null)),
                List.of(), "f", "h");

        assertThatThrownBy(() -> validator.validate(evaluation, CRITERIA, RED_FLAGS))
                .isInstanceOf(ClaudeResponseInvalidException.class);
    }

    private static List<PointAssessment> points(com.interviewbank.practice.PointStatus... statuses) {
        return java.util.Arrays.stream(statuses).map(status -> new PointAssessment("x", status, null)).toList();
    }
}
