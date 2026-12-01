package com.learningplatform.service;

import com.learningplatform.domain.EventType;
import com.learningplatform.domain.Material;
import com.learningplatform.domain.MaterialAccess;
import com.learningplatform.domain.MaterialStatus;
import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionStatus;
import com.learningplatform.domain.User;
import com.learningplatform.exception.ForbiddenException;
import com.learningplatform.exception.NotFoundException;
import com.learningplatform.repository.MaterialRepository;
import com.learningplatform.repository.SubscriptionRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Material access check (spec, items 6, 7):
 *  - free materials are open to everyone;
 *  - paid materials require an active subscription to the course;
 *  - every grant/denial is recorded in the journal (spec, item 12).
 */
@Service
@RequiredArgsConstructor
public class AccessService {

    private final MaterialRepository materialRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionService subscriptionService;
    private final EventLogService eventLogService;

    @Transactional
    public String open(User user, Long materialId) {
        Material material = materialRepository.findById(materialId)
                .orElseThrow(() -> new NotFoundException("Material " + materialId + " not found"));
        if (material.getStatus() == MaterialStatus.ARCHIVED) {
            throw new NotFoundException("Material " + materialId + " not found");
        }
        // Drafts are visible only to the course author and the administrator
        if (material.getStatus() == MaterialStatus.DRAFT) {
            boolean editor = material.getCourse().getAuthor().getId().equals(user.getId());
            if (!editor && !isAdmin(user)) {
                throw new NotFoundException("Material " + materialId + " not found");
            }
            eventLogService.record(user, EventType.ACCESS_GRANTED,
                    "material " + materialId + " (private access, draft)");
            return material.getContent();
        }

        if (material.getAccess() == MaterialAccess.FREE) {
            eventLogService.record(user, EventType.ACCESS_GRANTED,
                    "material " + materialId + " (free)");
            return material.getContent();
        }

        // The course author and the administrator read everything
        // without a subscription (they also cannot request one).
        boolean author = material.getCourse().getAuthor().getId().equals(user.getId());
        if (author || isAdmin(user)) {
            eventLogService.record(user, EventType.ACCESS_GRANTED,
                    "material " + materialId
                            + (author ? " (course author)" : " (administrator)"));
            return material.getContent();
        }

        // Paid material: an active subscription is required
        Subscription active = activeSubscription(user.getId(), material.getCourse().getId());
        if (active == null) {
            eventLogService.record(user, EventType.ACCESS_DENIED,
                    "material " + materialId + " (no active subscription for course "
                            + material.getCourse().getId() + ")");
            throw new ForbiddenException(
                    "Paid material: subscribe to the course \""
                            + material.getCourse().getTitle() + "\" to get access");
        }
        eventLogService.record(user, EventType.ACCESS_GRANTED,
                "material " + materialId + " (subscription " + active.getId() + ")");
        return material.getContent();
    }

    private Subscription activeSubscription(Long userId, Long courseId) {
        Subscription s = subscriptionRepository
                .findFirstByUserIdAndCourseIdAndStatusIn(userId, courseId,
                        List.of(SubscriptionStatus.ACTIVE))
                .orElse(null);
        if (s == null) {
            return null;
        }
        Subscription after = subscriptionService.expireIfOverdue(s);
        return after.getStatus() == SubscriptionStatus.ACTIVE ? after : null;
    }

    private boolean isAdmin(User user) {
        return com.learningplatform.service.UserService.ROLE_ADMIN
                .equals(user.getRole().getName());
    }
}