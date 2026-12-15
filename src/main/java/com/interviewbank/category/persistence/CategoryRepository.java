package com.interviewbank.category.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<CategoryEntity, Long> {

    Optional<CategoryEntity> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /** Categories in creation order, so the seeded ones come first as in mockup 01. */
    List<CategoryEntity> findAllByOrderByIdAsc();
}
