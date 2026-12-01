package com.learningplatform.web;

import com.learningplatform.domain.EventLog;
import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionStatus;
import com.learningplatform.domain.User;
import com.learningplatform.domain.UserStatus;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.repository.EventLogRepository;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.SubscriptionService;
import com.learningplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administrative operations (spec, items 8, 9, 12):
 * users (role, blocking), the subscription request queue
 * (approve/reject/extend), and the event journal.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final SubscriptionService subscriptionService;
    private final CurrentUser currentUser;
    private final EventLogRepository eventLogRepository;

    @GetMapping("/users")
    public List<Dto.UserOut> users(HttpServletRequest request) {
        userService.requireAdmin(currentUser.from(request).getId());
        return userService.findAll().stream()
                .map(Dto.UserOut::of)
                .toList();
    }

    @PatchMapping("/users/{id}/role")
    public Dto.UserOut changeRole(@PathVariable Long id, @RequestBody Dto.ChangeRoleRequest req,
                                  HttpServletRequest request) {
        User admin = currentUser.from(request);
        return Dto.UserOut.of(userService.changeRole(admin.getId(), id, req.role()));
    }

    @PatchMapping("/users/{id}/status")
    public Dto.UserOut setStatus(@PathVariable Long id, @RequestBody Dto.ChangeRoleRequest req,
                                 HttpServletRequest request) {
        User admin = currentUser.from(request);
        UserStatus status;
        try {
            status = UserStatus.valueOf(req.role().toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Status must be ACTIVE or BLOCKED");
        }
        return Dto.UserOut.of(userService.setStatus(admin.getId(), id, status));
    }

    /** Subscription queue, unprocessed requests by default (spec, item 9). */
    @GetMapping("/subscriptions")
    public List<Dto.SubscriptionOut> subscriptions(
            @RequestParam(required = false) String status, HttpServletRequest request) {
        userService.requireAdmin(currentUser.from(request).getId());
        SubscriptionStatus st = SubscriptionStatus.REQUESTED;
        if (status != null && !status.isBlank()) {
            try {
                st = SubscriptionStatus.valueOf(status.toUpperCase());
            } catch (Exception e) {
                throw new BadRequestException("Status must be REQUESTED, ACTIVE, EXPIRED, CANCELLED");
            }
        }
        return subscriptionService.byStatus(st).stream()
                .map(Dto.SubscriptionOut::of)
                .toList();
    }

    @PostMapping("/subscriptions/{id}/approve")
    public Dto.SubscriptionOut approve(@PathVariable Long id, @RequestBody Dto.ApproveRequest req,
                                       HttpServletRequest request) {
        User admin = currentUser.from(request);
        Subscription s = subscriptionService.approve(admin.getId(), id,
                req.dateStart(), req.dateEnd());
        return Dto.SubscriptionOut.of(s);
    }

    @PostMapping("/subscriptions/{id}/reject")
    public Dto.SubscriptionOut reject(@PathVariable Long id, HttpServletRequest request) {
        User admin = currentUser.from(request);
        return Dto.SubscriptionOut.of(subscriptionService.reject(admin.getId(), id));
    }

    @PostMapping("/subscriptions/{id}/extend")
    public Dto.SubscriptionOut extend(@PathVariable Long id, @RequestBody Dto.ExtendRequest req,
                                      HttpServletRequest request) {
        User admin = currentUser.from(request);
        return Dto.SubscriptionOut.of(
                subscriptionService.extend(admin.getId(), id, req.newDateEnd()));
    }

    /** Event journal (spec, item 12). */
    @GetMapping("/journal")
    public List<Dto.EventOut> journal(HttpServletRequest request) {
        userService.requireAdmin(currentUser.from(request).getId());
        return eventLogRepository.findTop50ByOrderByEventDateDesc().stream()
                .map(Dto.EventOut::of)
                .toList();
    }
}