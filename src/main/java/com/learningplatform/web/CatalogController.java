package com.learningplatform.web;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.User;
import com.learningplatform.service.CourseService;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Public catalog of published courses (spec, item 3). */
@RestController
@RequiredArgsConstructor
public class CatalogController {

    private final CourseService courseService;
    private final ReviewService reviewService;
    private final CurrentUser currentUser;

    @GetMapping("/api/catalog/courses")
    public List<Dto.CourseOut> catalog() {
        return courseService.catalog().stream()
                .map(c -> Dto.CourseOut.of(c, reviewService.averageRating(c.getId())))
                .toList();
    }

    @GetMapping("/api/catalog/courses/{id}")
    public Dto.CourseOut course(@PathVariable Long id, HttpServletRequest request) {
        User viewer = optionalUser(request);
        Course course = courseService.getPublishedFor(id, viewer);
        return Dto.CourseOut.of(course, reviewService.averageRating(course.getId()));
    }

    private User optionalUser(HttpServletRequest request) {
        try {
            return currentUser.from(request);
        } catch (Exception e) {
            return null;
        }
    }
}