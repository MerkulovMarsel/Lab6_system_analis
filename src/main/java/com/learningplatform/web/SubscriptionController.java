package com.learningplatform.web;

import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.User;
import com.learningplatform.exception.ForbiddenException;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.SubscriptionService;
import com.learningplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** User subscriptions: access request, cancellation, my subscriptions (spec, items 4, 5, 9). */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
    private final CurrentUser currentUser;
    private final UserService userService;

    /** Access request for a course (spec, item 4). */
    @PostMapping("/courses/{courseId}/subscribe")
    public Dto.SubscriptionOut request(@PathVariable Long courseId,
                                       HttpServletRequest request) {
        User user = currentUser.from(request);
        return Dto.SubscriptionOut.of(
                subscriptionService.request(user, courseId));
    }

    /** My subscriptions (spec, item 5: cancellation, viewing dates). */
    @GetMapping("/subscriptions/mine")
    public List<Dto.SubscriptionOut> mine(HttpServletRequest request) {
        User user = currentUser.from(request);
        return subscriptionService.mine(user.getId()).stream()
                .map(subscriptionService::expireIfOverdue)
                .map(Dto.SubscriptionOut::of)
                .toList();
    }

    @GetMapping("/subscriptions/{id}")
    public Dto.SubscriptionOut get(@PathVariable Long id, HttpServletRequest request) {
        User user = currentUser.from(request);
        Subscription s = subscriptionService.get(id);
        if (!s.getUser().getId().equals(user.getId()) && !userService.isAdmin(user)) {
            throw new ForbiddenException("A subscription of another user is available only to an administrator");
        }
        return Dto.SubscriptionOut.of(subscriptionService.expireIfOverdue(s));
    }

    /** Status change history (spec, section 5). */
    @GetMapping("/subscriptions/{id}/history")
    public List<Dto.HistoryOut> history(@PathVariable Long id, HttpServletRequest request) {
        User user = currentUser.from(request);
        Subscription s = subscriptionService.get(id);
        if (!s.getUser().getId().equals(user.getId()) && !userService.isAdmin(user)) {
            throw new ForbiddenException("A subscription of another user is available only to an administrator");
        }
        return subscriptionService.historyOf(id).stream()
                .map(Dto.HistoryOut::of)
                .toList();
    }

    /** Cancellation: owner or administrator (spec, items 5, 9). */
    @PostMapping("/subscriptions/{id}/cancel")
    public Dto.SubscriptionOut cancel(@PathVariable Long id, HttpServletRequest request) {
        User actor = currentUser.from(request);
        return Dto.SubscriptionOut.of(subscriptionService.cancel(actor.getId(), id));
    }
}