package com.learningplatform.web;

import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.User;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Subscription expiry notifications (secondary feature, spec, item 13):
 * built dynamically — no separate table is required.
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUser currentUser;

    @GetMapping("/expiring")
    public List<Dto.NotificationOut> expiring(HttpServletRequest request) {
        User user = currentUser.from(request);
        return notificationService.expiringSoon(user.getId()).stream()
                .map(this::toOut)
                .toList();
    }

    private Dto.NotificationOut toOut(Subscription s) {
        return new Dto.NotificationOut(s.getId(), s.getCourse().getTitle(), s.getDateEnd(),
                (int) ChronoUnit.DAYS.between(LocalDate.now(), s.getDateEnd()));
    }
}