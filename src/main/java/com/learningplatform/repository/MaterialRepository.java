package com.learningplatform.repository;

import com.learningplatform.domain.Material;
import com.learningplatform.domain.MaterialStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaterialRepository extends JpaRepository<Material, Long> {

    List<Material> findByCourseIdOrderBySortOrderAsc(Long courseId);

    List<Material> findByCourseIdAndStatusOrderBySortOrderAsc(Long courseId, MaterialStatus status);

    long countByCourseId(Long courseId);
}