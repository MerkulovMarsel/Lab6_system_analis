package com.learningplatform.repository;

import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    List<Subscription> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Subscription> findByStatusOrderByCreatedAtAsc(SubscriptionStatus status);

    List<Subscription> findByUserIdAndCourseIdOrderByCreatedAtDesc(Long userId, Long courseId);

    List<Subscription> findByCourseId(Long courseId);

    /** Subscriptions expiring within the next few days (for notifications, spec, item 13). */
    List<Subscription> findByStatusAndDateEndBetween(SubscriptionStatus status,
                                                     LocalDate from, LocalDate to);

    /** Duplicate request/active subscription check (partial unique index in the DB). */
    Optional<Subscription> findFirstByUserIdAndCourseIdAndStatusIn(
            Long userId, Long courseId, List<SubscriptionStatus> statuses);
}