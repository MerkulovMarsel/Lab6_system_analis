package com.learningplatform.service;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.Role;
import com.learningplatform.domain.User;
import com.learningplatform.domain.UserStatus;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.exception.ForbiddenException;
import com.learningplatform.exception.NotFoundException;
import com.learningplatform.repository.CourseRepository;
import com.learningplatform.repository.RoleRepository;
import com.learningplatform.repository.SubscriptionRepository;
import com.learningplatform.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    public static final String ROLE_USER = "User";
    public static final String ROLE_AUTHOR = "Author";
    public static final String ROLE_ADMIN = "Administrator";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CourseRepository courseRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final EventLogService eventLogService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public User get(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User " + id + " not found"));
    }

    public User getActive(Long id) {
        User user = get(id);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("User is blocked");
        }
        return user;
    }

    public User requireAdmin(Long id) {
        User user = getActive(id);
        if (!ROLE_ADMIN.equals(user.getRole().getName())) {
            throw new ForbiddenException("Administrator role is required");
        }
        return user;
    }

    public User requireAuthor(Long id) {
        User user = getActive(id);
        String role = user.getRole().getName();
        if (!ROLE_AUTHOR.equals(role) && !ROLE_ADMIN.equals(role)) {
            throw new ForbiddenException("Author role is required");
        }
        return user;
    }

    public boolean isAdmin(User user) {
        return ROLE_ADMIN.equals(user.getRole().getName());
    }

    @Transactional
    public User register(String login, String email, String password, String fullName) {
        userRepository.findByLogin(login).ifPresent(u -> {
            throw new BadRequestException("Login \"" + login + "\" is already taken");
        });
        userRepository.findByEmail(email).ifPresent(u -> {
            throw new BadRequestException("Email \"" + email + "\" is already registered");
        });
        Role role = roleRepository.findByName(ROLE_USER)
                .orElseThrow(() -> new IllegalStateException("Role \"User\" not found"));
        User user = new User(role, login, passwordEncoder.encode(password), fullName, email);
        return userRepository.save(user);
    }

    @Transactional
    public User changeRole(Long adminId, Long userId, String roleName) {
        User admin = requireAdmin(adminId);
        User user = get(userId);
        if (admin.getId().equals(user.getId())) {
            throw new BadRequestException("You cannot change your own role");
        }
        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new BadRequestException("Unknown role: " + roleName));
        String details = "user " + user.getId() + " (" + user.getLogin() + ") -> role " + roleName;
        if (ROLE_AUTHOR.equals(user.getRole().getName()) && ROLE_USER.equals(roleName)) {
            details += ", " + deleteAuthorCourses(user) + " course(s) deleted";
        }
        user.setRole(role);
        user.setUpdatedAt(Instant.now());
        eventLogService.record(admin, com.learningplatform.domain.EventType.ROLE_CHANGED, details);
        return userRepository.save(user);
    }

    /**
     * A demoted author cannot manage courses anymore, so their courses are
     * deleted to avoid courses hanging in the air without an owner.
     * Subscriptions are removed explicitly; materials and reviews are
     * removed by the DB cascade.
     */
    private int deleteAuthorCourses(User author) {
        List<Course> courses = courseRepository.findByAuthorIdOrderByCreatedAtDesc(author.getId());
        courses.forEach(c -> subscriptionRepository.deleteAll(
                subscriptionRepository.findByCourseId(c.getId())));
        courseRepository.deleteAll(courses);
        return courses.size();
    }

    @Transactional
    public User setStatus(Long adminId, Long userId, UserStatus status) {
        User admin = requireAdmin(adminId);
        User user = get(userId);
        if (admin.getId().equals(user.getId())) {
            throw new BadRequestException("You cannot block yourself");
        }
        user.setStatus(status);
        user.setUpdatedAt(Instant.now());
        eventLogService.record(admin,
                status == UserStatus.BLOCKED
                        ? com.learningplatform.domain.EventType.USER_BLOCKED
                        : com.learningplatform.domain.EventType.USER_UNBLOCKED,
                "user " + user.getId() + " (" + user.getLogin() + ")");
        return userRepository.save(user);
    }

    public List<User> findAll() {
        return userRepository.findAll();
    }

    public boolean checkPassword(User user, String rawPassword) {
        return passwordEncoder.matches(rawPassword, user.getPasswordHash());
    }

    public User findByLoginOrEmail(String value) {
        return userRepository.findByLogin(value)
                .or(() -> userRepository.findByEmail(value))
                .orElseThrow(() -> new BadRequestException("User not found"));
    }
}