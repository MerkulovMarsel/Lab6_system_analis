package com.learningplatform.service;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.EventType;
import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionHistory;
import com.learningplatform.domain.SubscriptionStatus;
import com.learningplatform.domain.User;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.exception.NotFoundException;
import com.learningplatform.repository.SubscriptionHistoryRepository;
import com.learningplatform.repository.SubscriptionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Subscriptions (spec, items 4, 5, 9):
 *  - a user submits a request (REQUESTED);
 *  - the administrator approves (dates + ACTIVE) or rejects it (CANCELLED);
 *  - extension = changing the end date;
 *  - the user or an administrator can cancel a subscription.
 * Every status change is saved to subscription_history (spec, section 5).
 */
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionHistoryRepository historyRepository;
    private final CourseService courseService;
    private final UserService userService;
    private final EventLogService eventLogService;

    public Subscription get(Long id) {
        return subscriptionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Subscription " + id + " not found"));
    }

    /** My subscriptions. */
    public List<Subscription> mine(Long userId) {
        return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** The latest subscription of the user for the course, if any (any status). */
    public Optional<Subscription> latestFor(Long userId, Long courseId) {
        List<Subscription> all = subscriptionRepository
                .findByUserIdAndCourseIdOrderByCreatedAtDesc(userId, courseId);
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(0));
    }

    /** Administrative queue (requests by default). */
    public List<Subscription> byStatus(SubscriptionStatus status) {
        return subscriptionRepository.findByStatusOrderByCreatedAtAsc(status);
    }

    public List<SubscriptionHistory> historyOf(Long subscriptionId) {
        return historyRepository.findBySubscriptionIdOrderByChangedAtAsc(subscriptionId);
    }

    @Transactional
    public Subscription request(User user, Long courseId) {
        Course course = courseService.getPublishedFor(courseId, user);
        if (userService.isAdmin(user)) {
            throw new BadRequestException(
                    "Administrator access does not require a subscription");
        }
        if (course.getAuthor().getId().equals(user.getId())) {
            throw new BadRequestException(
                    "You are the author of this course: full access without a subscription");
        }
        subscriptionRepository
                .findFirstByUserIdAndCourseIdAndStatusIn(
                        user.getId(), courseId,
                        List.of(SubscriptionStatus.REQUESTED, SubscriptionStatus.ACTIVE))
                .ifPresent(s -> {
                    throw new BadRequestException(
                            "You already have an active subscription or a pending request for this course");
                });
        Subscription subscription = new Subscription(user, course);
        subscription = subscriptionRepository.save(subscription);
        historyRepository.save(new SubscriptionHistory(
                subscription, null, SubscriptionStatus.REQUESTED, user));
        eventLogService.record(user, EventType.SUBSCRIPTION_REQUESTED,
                "course " + courseId);
        return subscription;
    }

    @Transactional
    public Subscription approve(Long adminId, Long subscriptionId,
                                LocalDate dateStart, LocalDate dateEnd) {
        User admin = userService.requireAdmin(adminId);
        Subscription s = get(subscriptionId);
        if (s.getStatus() != SubscriptionStatus.REQUESTED) {
            throw new BadRequestException(
                    "Only a request (status REQUESTED) can be approved, current: " + s.getStatus());
        }
        if (dateStart == null || dateEnd == null) {
            throw new BadRequestException("Provide both dates: dateStart and dateEnd");
        }
        if (dateEnd.isBefore(dateStart)) {
            throw new BadRequestException("dateEnd must not be before dateStart (DB CHECK)");
        }
        changeStatus(s, SubscriptionStatus.ACTIVE, admin);
        s.setDateStart(dateStart);
        s.setDateEnd(dateEnd);
        eventLogService.record(admin, EventType.SUBSCRIPTION_APPROVED,
                "subscription " + s.getId() + ", valid until " + dateEnd);
        return subscriptionRepository.save(s);
    }

    @Transactional
    public Subscription reject(Long adminId, Long subscriptionId) {
        User admin = userService.requireAdmin(adminId);
        Subscription s = get(subscriptionId);
        if (s.getStatus() != SubscriptionStatus.REQUESTED) {
            throw new BadRequestException(
                    "Only a request (status REQUESTED) can be rejected, current: " + s.getStatus());
        }
        changeStatus(s, SubscriptionStatus.CANCELLED, admin);
        s.setCancelledBy(admin);
        eventLogService.record(admin, EventType.SUBSCRIPTION_REJECTED,
                "subscription " + s.getId());
        return subscriptionRepository.save(s);
    }

    @Transactional
    public Subscription extend(Long adminId, Long subscriptionId, LocalDate newDateEnd) {
        User admin = userService.requireAdmin(adminId);
        Subscription s = get(subscriptionId);
        if (s.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new BadRequestException(
                    "Only an active subscription can be extended, current: " + s.getStatus());
        }
        if (newDateEnd == null || newDateEnd.isBefore(s.getDateEnd())) {
            throw new BadRequestException(
                    "New end date must not be earlier than the current end date: " + s.getDateEnd());
        }
        s.setDateEnd(newDateEnd);
        s.setUpdatedAt(Instant.now());
        eventLogService.record(admin, EventType.SUBSCRIPTION_EXTENDED,
                "subscription " + s.getId() + ", valid until " + newDateEnd);
        return subscriptionRepository.save(s);
    }

    @Transactional
    public Subscription cancel(Long actorId, Long subscriptionId) {
        User actor = userService.getActive(actorId);
        Subscription s = get(subscriptionId);
        boolean owner = s.getUser().getId().equals(actor.getId());
        if (!owner && !userService.isAdmin(actor)) {
            throw new com.learningplatform.exception.ForbiddenException(
                    "Only the owner or an administrator can cancel a subscription");
        }
        if (s.getStatus() != SubscriptionStatus.ACTIVE
                && s.getStatus() != SubscriptionStatus.REQUESTED) {
            throw new BadRequestException(
                    "Only an active subscription or a pending request can be cancelled, current: " + s.getStatus());
        }
        changeStatus(s, SubscriptionStatus.CANCELLED, actor);
        s.setCancelledBy(actor);
        eventLogService.record(actor, EventType.SUBSCRIPTION_CANCELLED,
                "subscription " + s.getId());
        return subscriptionRepository.save(s);
    }

    /** Lazy expiry: used on access checks and in notifications. */
    @Transactional
    public Subscription expireIfOverdue(Subscription s) {
        if (s.getStatus() == SubscriptionStatus.ACTIVE
                && s.getDateEnd() != null
                && s.getDateEnd().isBefore(LocalDate.now())) {
            changeStatus(s, SubscriptionStatus.EXPIRED, null);
            return subscriptionRepository.save(s);
        }
        return s;
    }

    private void changeStatus(Subscription s, SubscriptionStatus newStatus, User actor) {
        SubscriptionStatus old = s.getStatus();
        s.setStatus(newStatus);
        s.setUpdatedAt(Instant.now());
        historyRepository.save(new SubscriptionHistory(s, old, newStatus, actor));
    }
}