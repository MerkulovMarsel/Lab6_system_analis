package com.learningplatform.config;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.CourseStatus;
import com.learningplatform.domain.Material;
import com.learningplatform.domain.MaterialAccess;
import com.learningplatform.domain.MaterialStatus;
import com.learningplatform.domain.MaterialType;
import com.learningplatform.domain.Role;
import com.learningplatform.domain.User;
import com.learningplatform.repository.CourseRepository;
import com.learningplatform.repository.MaterialRepository;
import com.learningplatform.repository.RoleRepository;
import com.learningplatform.repository.UserRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seed data for the demo: roles, accounts and demo content —
 * one author "Test Autor" with two published courses: a paid one
 * (the lesson "test paid" requires a subscription) and a free one
 * (the lesson "test free" is open to everyone).
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(2)
public class DataSeeder implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final MaterialRepository materialRepository;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Override
    @Transactional
    public void run(String... args) {
        Role userRole = role("User", "Subscriptions, access to materials, reviews");
        Role authorRole = role("Author", "Creating/editing courses and materials");
        Role adminRole = role("Administrator",
                "User management, request approval, journal");

        User admin = user("admin", "admin@example.com",
                "System Administrator", adminRole);
        User author = user("author", "author@example.com",
                "Test Autor", authorRole);
        User student = user("student", "student@example.com",
                "Course Student", userRole);

        if (courseRepository.count() == 0) {
            Course paidCourse = courseRepository.save(new Course(author,
                    "Test Paid Course",
                    "A course with the paid lesson \"test paid\"."));
            material(paidCourse, "test paid", MaterialType.TEXT,
                    MaterialAccess.PAID, "test paid", 1, "text");
            publish(paidCourse);

            Course freeCourse = courseRepository.save(new Course(author,
                    "Test Free Course",
                    "A course with the free lesson \"test free\"."));
            material(freeCourse, "test free", MaterialType.TEXT,
                    MaterialAccess.FREE, "test free", 1, "text");
            publish(freeCourse);

            log.info("Demo data loaded: admin/admin123, author/author123, student/student123");
        }
    }

    private Role role(String name, String rights) {
        return roleRepository.findByName(name)
                .orElseGet(() -> roleRepository.save(new Role(name, rights)));
    }

    private User user(String login, String email, String fullName, Role role) {
        if (userRepository.findByLogin(login).isPresent()) {
            return userRepository.findByLogin(login).orElseThrow();
        }
        User u = new User(role, login, encoder.encode(login + "123"), fullName, email);
        return userRepository.save(u);
    }

    private void material(Course course, String title, MaterialType type,
                          MaterialAccess access, String content, int sortOrder,
                          String label) {
        Material m = new Material(course, title, type, access, content, sortOrder);
        m.setLabel(label);
        m.setStatus(MaterialStatus.PUBLISHED);
        materialRepository.save(m);
    }

    private void publish(Course course) {
        course.setStatus(CourseStatus.PUBLISHED);
        course.setUpdatedAt(Instant.now());
        courseRepository.save(course);
    }
}