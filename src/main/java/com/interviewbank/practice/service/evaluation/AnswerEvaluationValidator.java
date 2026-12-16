package com.interviewbank.practice.service.evaluation;

import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.practice.persistence.EvaluationSnapshot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Checks the model's evaluation against the question (claude_integration.md §5, constitution V): there must be one
 * assessment with a status per criterion, matched by text (case and spacing ignored) or, when the model reworded
 * the points, by index; red flags are kept only when they are on the question's list. The result carries the
 * texts of the question, never the model's wording of them.
 */
@Component
public class AnswerEvaluationValidator {

    private static final Logger log = LoggerFactory.getLogger(AnswerEvaluationValidator.class);

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** @throws ClaudeResponseInvalidException when the points do not match the criteria */
    public EvaluationSnapshot validate(AnswerEvaluation evaluation, List<String> criteria, List<String> redFlags) {
        List<PointAssessment> points = evaluation.points();
        if (points.size() != criteria.size() || points.stream().anyMatch(p -> p == null || p.status() == null)) {
            // counts only: the model's wording may quote the candidate's answer (FR-040)
            log.warn("answer evaluation rejected expectedPoints={} returnedPoints={} withoutStatus={}",
                    criteria.size(), points.size(), points.stream().filter(p -> p == null || p.status() == null).count());
            throw new ClaudeResponseInvalidException("points do not match the criteria: expected " + criteria.size()
                    + ", got " + points.size());
        }
        List<PointAssessment> ordered = byText(points, criteria);
        List<EvaluationSnapshot.Point> result = new ArrayList<>();
        for (int i = 0; i < criteria.size(); i++) {
            PointAssessment point = ordered == null ? points.get(i) : ordered.get(i);
            result.add(new EvaluationSnapshot.Point(criteria.get(i), Objects.requireNonNull(point.status()),
                    blankToNull(point.comment())));
        }
        return new EvaluationSnapshot(result, knownRedFlags(evaluation.redFlagsHit(), redFlags),
                evaluation.feedback().strip(), evaluation.betterAnswerHint().strip());
    }

    /** The assessments in the order of the criteria when every criterion is named exactly once, else null. */
    private static @Nullable List<PointAssessment> byText(List<PointAssessment> points, List<String> criteria) {
        Map<String, PointAssessment> byKey = new HashMap<>();
        for (PointAssessment point : points) {
            if (point.point() == null || byKey.putIfAbsent(key(point.point()), point) != null) {
                return null;
            }
        }
        List<PointAssessment> ordered = new ArrayList<>();
        for (String criterion : criteria) {
            PointAssessment point = byKey.get(key(criterion));
            if (point == null) {
                return null;
            }
            ordered.add(point);
        }
        return ordered;
    }

    private static List<String> knownRedFlags(List<String> hit, List<String> known) {
        List<String> hitKeys = hit.stream().filter(Objects::nonNull).map(AnswerEvaluationValidator::key).toList();
        return known.stream().filter(flag -> hitKeys.contains(key(flag))).distinct().toList();
    }

    private static String key(String text) {
        return WHITESPACE.matcher(text.strip()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
