package com.learningplatform.web;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.Material;
import com.learningplatform.domain.Review;
import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionHistory;
import com.learningplatform.domain.User;
import java.time.Instant;
import java.time.LocalDate;

/** REST API requests and responses. */
public final class Dto {

    private Dto() {
    }

    // ---------- Requests ----------

    public record RegisterRequest(String login, String email, String password, String fullName) {
    }

    public record LoginRequest(String login, String password) {
    }

    public record CourseIn(String title, String description) {
    }

    public record MaterialIn(String title, String type, String access,
                             String content, Integer sortOrder, String label) {
    }

    public record ApproveRequest(LocalDate dateStart, LocalDate dateEnd) {
    }

    public record ExtendRequest(LocalDate newDateEnd) {
    }

    public record ReviewIn(Integer rating, String comment) {
    }

    public record ChangeRoleRequest(String role) {
    }

    // ---------- Responses ----------

    public record UserOut(Long id, String login, String email, String fullName,
                          String role, String status) {

        public static UserOut of(User u) {
            return new UserOut(u.getId(), u.getLogin(), u.getEmail(), u.getFullName(),
                    u.getRole().getName(), u.getStatus().name());
        }
    }

    public record CourseOut(Long id, String title, String description, String status,
                            Long authorId, String authorName, double avgRating) {

        public static CourseOut of(Course c, double avgRating) {
            return new CourseOut(c.getId(), c.getTitle(), c.getDescription(),
                    c.getStatus().name(), c.getAuthor().getId(), c.getAuthor().getFullName(),
                    avgRating);
        }
    }

    public record MaterialOut(Long id, Long courseId, String title, String type,
                              String label, String access, String status, Integer sortOrder) {

        public static MaterialOut of(Material m) {
            return new MaterialOut(m.getId(), m.getCourse().getId(), m.getTitle(),
                    m.getType().name(), m.getLabel(), m.getAccess().name(), m.getStatus().name(),
                    m.getSortOrder());
        }
    }

    public record MaterialContent(Long id, String title, String content) {
    }

    public record SubscriptionOut(Long id, Long userId, Long courseId, String courseTitle,
                                  LocalDate dateStart, LocalDate dateEnd,
                                  String status, Long cancelledById) {

        public static SubscriptionOut of(Subscription s) {
            return new SubscriptionOut(s.getId(), s.getUser().getId(), s.getCourse().getId(),
                    s.getCourse().getTitle(), s.getDateStart(), s.getDateEnd(),
                    s.getStatus().name(),
                    s.getCancelledBy() == null ? null : s.getCancelledBy().getId());
        }
    }

    public record HistoryOut(Long id, String oldStatus, String newStatus,
                             Long changedById, Instant changedAt) {

        public static HistoryOut of(SubscriptionHistory h) {
            return new HistoryOut(h.getId(),
                    h.getOldStatus() == null ? null : h.getOldStatus().name(),
                    h.getNewStatus().name(),
                    h.getChangedBy() == null ? null : h.getChangedBy().getId(),
                    h.getChangedAt());
        }
    }

    public record ReviewOut(Long id, String userName, Integer rating,
                            String comment, Instant createdAt) {

        public static ReviewOut of(Review r) {
            return new ReviewOut(r.getId(), r.getUser().getFullName(),
                    r.getRating(), r.getComment(), r.getCreatedAt());
        }
    }

    public record NotificationOut(Long subscriptionId, String courseTitle,
                                  LocalDate dateEnd, int daysLeft) {
    }

    public record EventOut(Long id, Long userId, String eventType,
                           String details, Instant eventDate) {

        public static EventOut of(com.learningplatform.domain.EventLog e) {
            return new EventOut(e.getId(),
                    e.getUser() == null ? null : e.getUser().getId(),
                    e.getEventType().name(), e.getDetails(), e.getEventDate());
        }
    }
}