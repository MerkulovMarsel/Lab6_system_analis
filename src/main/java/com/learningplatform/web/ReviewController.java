package com.learningplatform.web;

import com.learningplatform.domain.User;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.ReviewService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Course reviews and ratings (secondary feature, spec, item 14). */
@RestController
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;
    private final CurrentUser currentUser;

    @GetMapping("/api/courses/{courseId}/reviews")
    public Map<String, Object> list(@PathVariable Long courseId) {
        return Map.of(
                "courseId", courseId,
                "avgRating", reviewService.averageRating(courseId),
                "reviews", reviewService.byCourse(courseId).stream()
                        .map(Dto.ReviewOut::of)
                        .toList());
    }

    @PostMapping("/api/courses/{courseId}/reviews")
    public Dto.ReviewOut add(@PathVariable Long courseId, @RequestBody Dto.ReviewIn in,
                             HttpServletRequest request) {
        User user = currentUser.from(request);
        return Dto.ReviewOut.of(
                reviewService.add(user, courseId, in.rating(), in.comment() == null ? "" : in.comment()));
    }
}