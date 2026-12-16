package com.interviewbank.practice.service;

import static com.interviewbank.practice.PointStatus.COVERED;
import static com.interviewbank.practice.PointStatus.MISSING;
import static com.interviewbank.practice.PointStatus.PARTIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewbank.practice.PointStatus;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Score rule of FR-028 (claude_integration.md "ScoringPolicy"): computed in code, never by the AI. */
class ScoringPolicyTest {

    private final ScoringPolicy policy = new ScoringPolicy(new ScoringProperties(1.0, 0.5, 0.0, 15));

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of(List.of(COVERED, COVERED, COVERED), 0, 100),
                Arguments.of(List.of(MISSING, MISSING), 0, 0),
                Arguments.of(List.of(COVERED, COVERED, PARTIAL, MISSING), 0, 63), // 62.5 rounds half up
                Arguments.of(List.of(COVERED, PARTIAL, MISSING), 0, 50),
                Arguments.of(List.of(COVERED, MISSING, MISSING), 0, 33),
                Arguments.of(List.of(COVERED, COVERED, MISSING), 0, 67),
                Arguments.of(List.of(COVERED, COVERED, COVERED), 1, 85),
                Arguments.of(List.of(COVERED, COVERED, COVERED), 2, 70),
                Arguments.of(List.of(COVERED, MISSING), 4, 0), // 50 − 60 is clipped to 0
                Arguments.of(List.of(MISSING), 3, 0),
                Arguments.of(List.of(PARTIAL), 0, 50));
    }

    @ParameterizedTest
    @MethodSource("cases")
    void scoresByTheRule(List<PointStatus> statuses, int redFlags, int expected) {
        assertThat(policy.score(statuses, redFlags)).isEqualTo(expected);
    }

    @Test
    void weightsComeFromTheConfiguration() {
        ScoringPolicy strict = new ScoringPolicy(new ScoringProperties(1.0, 0.25, 0.0, 30));

        assertThat(strict.score(List.of(PARTIAL, COVERED), 0)).isEqualTo(63);
        assertThat(strict.score(List.of(COVERED, COVERED), 1)).isEqualTo(70);
    }

    @Test
    void scoreIsClippedTo100EvenWithGenerousWeights() {
        ScoringPolicy generous = new ScoringPolicy(new ScoringProperties(2.0, 1.0, 0.0, 0));

        assertThat(generous.score(List.of(COVERED), 0)).isEqualTo(100);
    }

    @Test
    void anAnswerWithoutCriteriaCannotBeScored() {
        assertThatThrownBy(() -> policy.score(List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
