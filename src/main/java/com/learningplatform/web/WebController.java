package com.learningplatform.web;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.EventLog;
import com.learningplatform.domain.Material;
import com.learningplatform.domain.MaterialAccess;
import com.learningplatform.domain.MaterialType;
import com.learningplatform.domain.Subscription;
import com.learningplatform.domain.SubscriptionStatus;
import com.learningplatform.domain.User;
import com.learningplatform.domain.UserStatus;
import com.learningplatform.exception.ForbiddenException;
import com.learningplatform.exception.NotFoundException;
import com.learningplatform.repository.EventLogRepository;
import com.learningplatform.service.AccessService;
import com.learningplatform.service.CourseService;
import com.learningplatform.service.MaterialService;
import com.learningplatform.service.ReviewService;
import com.learningplatform.service.SubscriptionService;
import com.learningplatform.service.UserService;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * A minimal web UI for the demo: login, catalog, course page,
 * subscriptions, and the admin screen. The UI calls the same services
 * as the REST API, so the behavior is identical. Authentication here is
 * a plain session that keeps the user id (the API keeps it in the
 * X-User-Id header instead).
 */
@Controller
@RequiredArgsConstructor
public class WebController {

    private final UserService userService;
    private final CourseService courseService;
    private final MaterialService materialService;
    private final SubscriptionService subscriptionService;
    private final ReviewService reviewService;
    private final AccessService accessService;
    private final EventLogRepository eventLogRepository;

    // ---------- Auth ----------

    @GetMapping("/login")
    public String loginForm(HttpSession session) {
        return user(session) == null ? "login" : "redirect:/";
    }

    @PostMapping("/login")
    public String login(@RequestParam String login, @RequestParam String password,
                        HttpSession session, RedirectAttributes ra) {
        try {
            User user = userService.findByLoginOrEmail(login.trim());
            userService.getActive(user.getId());
            if (!userService.checkPassword(user, password)) {
                throw new com.learningplatform.exception.BadRequestException("Invalid login or password");
            }
            session.setAttribute("userId", user.getId());
            return "redirect:/";
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Invalid login or password");
            return "redirect:/login";
        }
    }

    @GetMapping("/register")
    public String registerForm(HttpSession session) {
        return user(session) == null ? "register" : "redirect:/";
    }

    @PostMapping("/register")
    public String register(@RequestParam String login, @RequestParam String email,
                           @RequestParam String password, @RequestParam String fullName,
                           HttpSession session, RedirectAttributes ra) {
        try {
            User user = userService.register(login.trim(), email.trim().toLowerCase(),
                    password, fullName.trim());
            session.setAttribute("userId", user.getId());
            ra.addFlashAttribute("ok", "Account created, welcome!");
            return "redirect:/";
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/register";
        }
    }

    @PostMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    // ---------- Pages ----------

    @GetMapping("/")
    public String catalog(HttpSession session, Model model) {
        User viewer = user(session);
        if (viewer == null) {
            return "redirect:/login";
        }
        model.addAttribute("user", viewer);
        model.addAttribute("courses",
                courseService.catalog().stream()
                        .map(c -> Dto.CourseOut.of(c, reviewService.averageRating(c.getId())))
                        .toList());
        return "catalog";
    }

    @GetMapping("/courses/{id}")
    public String course(@PathVariable Long id, HttpSession session, Model model) {
        User viewer = user(session);
        if (viewer == null) {
            return "redirect:/login";
        }
        Course course = courseService.getPublishedFor(id, viewer);
        boolean canSubscribe = !userService.isAdmin(viewer)
                && !course.getAuthor().getId().equals(viewer.getId());
        Subscription mySubscription = canSubscribe
                ? subscriptionService.latestFor(viewer.getId(), id)
                        .map(subscriptionService::expireIfOverdue)
                        .orElse(null)
                : null;
        model.addAttribute("user", viewer);
        model.addAttribute("course", course);
        model.addAttribute("materials", materialService.listFor(id, viewer));
        model.addAttribute("avgRating", reviewService.averageRating(id));
        model.addAttribute("reviews", reviewService.byCourse(id));
        model.addAttribute("canSubscribe", canSubscribe);
        model.addAttribute("canReview", canSubscribe);
        model.addAttribute("mySubscription", mySubscription);
        return "course";
    }

    @GetMapping("/my")
    public String my(HttpSession session, Model model) {
        User user = requireLogin(session, model);
        if (user == null) {
            return "login";
        }
        List<Subscription> mine = subscriptionService.mine(user.getId()).stream()
                .map(subscriptionService::expireIfOverdue)
                .toList();
        model.addAttribute("user", user);
        model.addAttribute("subscriptions", mine);
        return "my";
    }

    @GetMapping("/admin")
    public String admin(HttpSession session, Model model) {
        User user = user(session);
        if (user == null || !userService.isAdmin(user)) {
            return "redirect:/";
        }
        model.addAttribute("user", user);
        model.addAttribute("users", userService.findAll());
        model.addAttribute("courses", courseService.all());
        model.addAttribute("requests",
                subscriptionService.byStatus(SubscriptionStatus.REQUESTED));
        model.addAttribute("journal", eventLogRepository.findTop50ByOrderByEventDateDesc());
        model.addAttribute("defaultStart", LocalDate.now());
        model.addAttribute("defaultEnd", LocalDate.now().plusDays(30));
        return "admin";
    }

    @GetMapping("/author")
    public String author(HttpSession session, Model model, RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        model.addAttribute("user", user);
        model.addAttribute("courses", courseService.byAuthor(user.getId()));
        return "author";
    }

    @GetMapping("/author/courses/{id}")
    public String authorCourse(@PathVariable Long id, HttpSession session,
                               Model model, RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        Course course = courseService.getForEdit(user, id);
        model.addAttribute("user", user);
        model.addAttribute("course", course);
        model.addAttribute("materials", materialService.listFor(id, user));
        return "author-course";
    }

    @GetMapping("/materials/{id}")
    public String material(@PathVariable Long id, HttpSession session, Model model) {
        User user = requireLogin(session, model);
        if (user == null) {
            return "login";
        }
        model.addAttribute("user", user);
        Material material = null;
        String content = null;
        String error = null;
        try {
            material = materialService.get(id);
            content = accessService.open(user, id);
        } catch (NotFoundException e) {
            error = "Material not found";
        } catch (ForbiddenException e) {
            error = e.getMessage();
        } catch (Exception e) {
            error = e.getMessage();
        }
        model.addAttribute("material", material);
        model.addAttribute("content", content);
        model.addAttribute("error", error);
        return "material";
    }

    // ---------- Actions ----------

    @PostMapping("/courses/{id}/subscribe")
    public String subscribe(@PathVariable Long id, HttpSession session,
                            RedirectAttributes ra) {
        User user = requireLogin(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            subscriptionService.request(user, id);
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/courses/" + id;
    }

    @PostMapping("/courses/{id}/reviews")
    public String addReview(@PathVariable Long id, @RequestParam Integer rating,
                            @RequestParam(required = false) String comment,
                            HttpSession session, RedirectAttributes ra) {
        User user = requireLogin(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            reviewService.add(user, id, rating, comment == null ? "" : comment.trim());
            ra.addFlashAttribute("ok", "Review added");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/courses/" + id;
    }

    @PostMapping("/subscriptions/{id}/cancel")
    public String cancel(@PathVariable Long id, HttpSession session,
                         RedirectAttributes ra) {
        User user = requireLogin(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            subscriptionService.cancel(user.getId(), id);
            ra.addFlashAttribute("ok", "Subscription cancelled");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/my";
    }

    @PostMapping("/admin/subscriptions/{id}/approve")
    public String approve(@PathVariable Long id, @RequestParam LocalDate dateStart,
                          @RequestParam LocalDate dateEnd, HttpSession session,
                          RedirectAttributes ra) {
        User admin = user(session);
        if (admin == null || !userService.isAdmin(admin)) {
            return "redirect:/";
        }
        try {
            subscriptionService.approve(admin.getId(), id, dateStart, dateEnd);
            ra.addFlashAttribute("ok", "Access request approved");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/subscriptions/{id}/reject")
    public String reject(@PathVariable Long id, HttpSession session,
                         RedirectAttributes ra) {
        User admin = user(session);
        if (admin == null || !userService.isAdmin(admin)) {
            return "redirect:/";
        }
        try {
            subscriptionService.reject(admin.getId(), id);
            ra.addFlashAttribute("ok", "Access request rejected");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/users/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam String role,
                             HttpSession session, RedirectAttributes ra) {
        User admin = user(session);
        if (admin == null || !userService.isAdmin(admin)) {
            return "redirect:/";
        }
        try {
            boolean demoteAuthor = UserService.ROLE_AUTHOR.equals(
                    userService.get(id).getRole().getName())
                    && UserService.ROLE_USER.equals(role);
            userService.changeRole(admin.getId(), id, role);
            ra.addFlashAttribute("ok", demoteAuthor
                    ? "Role updated — author courses deleted"
                    : "Role updated");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/users/{id}/status")
    public String setStatus(@PathVariable Long id, @RequestParam String status,
                            HttpSession session, RedirectAttributes ra) {
        User admin = user(session);
        if (admin == null || !userService.isAdmin(admin)) {
            return "redirect:/";
        }
        try {
            userService.setStatus(admin.getId(), id,
                    UserStatus.valueOf(status.toUpperCase()));
            ra.addFlashAttribute("ok", "Status updated");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/courses/{id}/delete")
    public String deleteCourseAdmin(@PathVariable Long id, HttpSession session,
                                    RedirectAttributes ra) {
        User admin = user(session);
        if (admin == null || !userService.isAdmin(admin)) {
            return "redirect:/";
        }
        try {
            courseService.delete(admin, id);
            ra.addFlashAttribute("ok", "Course " + id + " deleted");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/author/courses")
    public String createCourse(@RequestParam String title,
                               @RequestParam(required = false) String description,
                               HttpSession session, RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            Course c = courseService.create(user, title.trim(),
                    description == null ? "" : description.trim());
            ra.addFlashAttribute("ok", "Course created");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/author";
    }

    @PostMapping("/author/courses/{id}/publish")
    public String publishCourse(@PathVariable Long id, HttpSession session,
                                RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            courseService.publish(user, id);
            ra.addFlashAttribute("ok", "Course published");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/author";
    }

    @PostMapping("/author/courses/{id}/materials")
    public String createMaterial(@PathVariable Long id, @RequestParam String title,
                                 @RequestParam String access,
                                 @RequestParam String content,
                                 @RequestParam(required = false) String label,
                                 @RequestParam(required = false) Integer sortOrder,
                                 HttpSession session, RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            int order = sortOrder != null
                    ? sortOrder
                    : materialService.listFor(id, user).size() + 1;
            materialService.create(user, id, title.trim(),
                    MaterialType.TEXT,
                    MaterialAccess.valueOf(access.toUpperCase()),
                    content, order, label);
            ra.addFlashAttribute("ok", "Material created");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/author/courses/" + id;
    }

    @PostMapping("/author/courses/{id}/delete")
    public String deleteCourse(@PathVariable Long id, HttpSession session,
                               RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            courseService.delete(user, id);
            ra.addFlashAttribute("ok", "Course deleted");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/author";
    }

    @PostMapping("/author/materials/{id}/publish")
    public String publishMaterial(@PathVariable Long id, HttpSession session,
                                  RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            Material m = materialService.publish(user, id);
            ra.addFlashAttribute("ok", "Material published");
            return "redirect:/author/courses/" + m.getCourse().getId();
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/author";
        }
    }

    @PostMapping("/author/materials/{id}/archive")
    public String archiveMaterial(@PathVariable Long id, HttpSession session,
                                  RedirectAttributes ra) {
        User user = requireAuthor(session, ra);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            Material m = materialService.archive(user, id);
            ra.addFlashAttribute("ok", "Material archived");
            return "redirect:/author/courses/" + m.getCourse().getId();
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/author";
        }
    }

    // ---------- Helpers ----------

    private User user(HttpSession session) {
        if (session == null || session.getAttribute("userId") == null) {
            return null;
        }
        try {
            return userService.getActive((Long) session.getAttribute("userId"));
        } catch (Exception e) {
            session.removeAttribute("userId");
            return null;
        }
    }

    /**
     * For controllers that cannot pass the user directly in the model:
     * returns null and leaves a message for the login page.
     */
    private User requireLogin(HttpSession session, Model model) {
        User user = user(session);
        if (user == null) {
            model.addAttribute("error", "Login to continue");
        }
        return user;
    }

    private User requireLogin(HttpSession session, RedirectAttributes ra) {
        User user = user(session);
        if (user == null) {
            ra.addFlashAttribute("error", "Login to continue");
        }
        return user;
    }

    /** Only the Author role (not the administrator) may use the author tools. */
    private User requireAuthor(HttpSession session, Model model) {
        User user = user(session);
        if (user == null) {
            model.addAttribute("error", "Login to continue");
            return null;
        }
        if (!UserService.ROLE_AUTHOR.equals(user.getRole().getName())) {
            model.addAttribute("error", "Author role is required");
            return null;
        }
        return user;
    }

    private User requireAuthor(HttpSession session, RedirectAttributes ra) {
        User user = user(session);
        if (user == null) {
            ra.addFlashAttribute("error", "Login to continue");
            return null;
        }
        if (!UserService.ROLE_AUTHOR.equals(user.getRole().getName())) {
            ra.addFlashAttribute("error", "Author role is required");
            return null;
        }
        return user;
    }
}