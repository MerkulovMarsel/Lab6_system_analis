package com.learningplatform.repository;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.CourseStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository extends JpaRepository<Course, Long> {

    List<Course> findByStatusOrderByCreatedAtDesc(CourseStatus status);

    List<Course> findByAuthorIdOrderByCreatedAtDesc(Long authorId);

    List<Course> findAllByOrderByCreatedAtDesc();
}