package com.learningplatform.web;

import com.learningplatform.domain.User;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Registration and login (spec, item 2). Password is stored only as a hash. */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PostMapping("/register")
    public Dto.UserOut register(@RequestBody Dto.RegisterRequest req) {
        validate(req);
        User user = userService.register(req.login().trim(), req.email().trim().toLowerCase(),
                req.password(), req.fullName().trim());
        return Dto.UserOut.of(user);
    }

    @PostMapping("/login")
    public Dto.UserOut login(@RequestBody Dto.LoginRequest req) {
        User user = userService.findByLoginOrEmail(req.login());
        userService.getActive(user.getId());
        if (!userService.checkPassword(user, req.password())) {
            throw new BadRequestException("Invalid login or password");
        }
        return Dto.UserOut.of(user);
    }

    private void validate(Dto.RegisterRequest req) {
        if (req.login() == null || req.login().isBlank()) {
            throw new BadRequestException("Login is required");
        }
        if (req.password() == null || req.password().length() < 6) {
            throw new BadRequestException("Password must be at least 6 characters");
        }
        if (req.fullName() == null || req.fullName().isBlank()) {
            throw new BadRequestException("Full name is required");
        }
        if (req.email() == null || !req.email().contains("@")) {
            throw new BadRequestException("Invalid email");
        }
    }
}