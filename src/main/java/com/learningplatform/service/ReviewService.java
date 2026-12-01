package com.learningplatform.service;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.CourseStatus;
import com.learningplatform.domain.EventType;
import com.learningplatform.domain.Review;
import com.learningplatform.domain.User;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.repository.ReviewRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Course reviews and ratings (secondary feature, spec, item 14). */
@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final CourseService courseService;
    private final EventLogService eventLogService;

    public List<Review> byCourse(Long courseId) {
        // Reviews are visible only for published courses
        courseService.getPublishedFor(courseId, null);
        return reviewRepository.findByCourseIdOrderByCreatedAtDesc(courseId);
    }

    public double averageRating(Long courseId) {
        return reviewRepository.findByCourseIdOrderByCreatedAtDesc(courseId).stream()
                .mapToInt(Review::getRating)
                .average()
                .orElse(0.0);
    }

    @Transactional
    public Review add(User user, Long courseId, Integer rating, String comment) {
        if (UserService.ROLE_ADMIN.equals(user.getRole().getName())) {
            throw new BadRequestException("Administrator cannot leave reviews");
        }
        Course course = courseService.get(courseId);
        if (course.getStatus() != CourseStatus.PUBLISHED) {
            throw new BadRequestException("Reviews are allowed only for published courses");
        }
        if (course.getAuthor().getId().equals(user.getId())) {
            throw new BadRequestException("You cannot review your own course");
        }
        if (rating == null || rating < 1 || rating > 5) {
            throw new BadRequestException("Rating must be between 1 and 5 (DB CHECK)");
        }
        Review review = reviewRepository.save(new Review(user, course, rating, comment));
        eventLogService.record(user, EventType.REVIEW_ADDED,
                "course " + courseId + ", rating " + rating);
        return review;
    }
}