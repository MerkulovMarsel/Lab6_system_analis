package com.learningplatform.service;

import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionStatus;
import com.learningplatform.repository.SubscriptionRepository;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Subscription expiry notifications (secondary feature, spec, item 13).
 * Built dynamically: subscriptions expiring within the next few days
 * (no separate table needed — see the comment in lab 3 DDL).
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionService subscriptionService;

    private static final int NOTIFY_DAYS = 3;

    public List<Subscription> expiringSoon(Long userId) {
        LocalDate today = LocalDate.now();
        List<Subscription> list = subscriptionRepository
                .findByStatusAndDateEndBetween(SubscriptionStatus.ACTIVE,
                        today, today.plusDays(NOTIFY_DAYS))
                .stream()
                .filter(s -> s.getUser().getId().equals(userId))
                .toList();
        list.forEach(subscriptionService::expireIfOverdue);
        return list;
    }
}