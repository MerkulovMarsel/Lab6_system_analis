package com.learningplatform.web;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.User;
import com.learningplatform.service.CourseService;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Course management: create, edit, publish (spec, item 8) — course author only. */
@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;
    private final CurrentUser currentUser;
    private final ReviewService reviewService;

    @PostMapping
    public Dto.CourseOut create(@RequestBody Dto.CourseIn in, HttpServletRequest request) {
        User author = currentUser.from(request);
        Course course = courseService.create(author, in.title(), in.description());
        return Dto.CourseOut.of(course, 0);
    }

    @PatchMapping("/{id}")
    public Dto.CourseOut update(@PathVariable Long id, @RequestBody Dto.CourseIn in,
                                HttpServletRequest request) {
        User editor = currentUser.from(request);
        Course course = courseService.update(editor, id, in.title(), in.description());
        return Dto.CourseOut.of(course, reviewService.averageRating(course.getId()));
    }

    @PostMapping("/{id}/publish")
    public Dto.CourseOut publish(@PathVariable Long id, HttpServletRequest request) {
        User editor = currentUser.from(request);
        Course course = courseService.publish(editor, id);
        return Dto.CourseOut.of(course, reviewService.averageRating(course.getId()));
    }
}