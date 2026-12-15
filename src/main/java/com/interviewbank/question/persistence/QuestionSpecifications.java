package com.interviewbank.question.persistence;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Builds the query of the bank list from {@link QuestionCriteria}. */
public final class QuestionSpecifications {

    private static final char ESCAPE = '\\';

    private QuestionSpecifications() {
    }

    public static Specification<QuestionEntity> matching(QuestionCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!criteria.includeInactive()) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            if (criteria.categorySlug() != null) {
                predicates.add(cb.equal(root.get("category").get("slug"), criteria.categorySlug()));
            }
            if (criteria.difficulty() != null) {
                predicates.add(cb.equal(root.get("difficulty"), criteria.difficulty()));
            }
            if (criteria.language() != null) {
                predicates.add(cb.equal(root.get("language"), criteria.language()));
            }
            String phrase = criteria.phrase();
            if (phrase != null && !phrase.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("text")), containsPattern(phrase), ESCAPE));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** {@code %phrase%} in lower case, with LIKE wildcards in the phrase matched literally. */
    static String containsPattern(String phrase) {
        String escaped = phrase.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
