package com.learningplatform.service;

import com.learningplatform.domain.User;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Simplified user identification: the id is passed in the X-User-Id header.
 * Full authentication (tokens/sessions) is out of scope for the lab.
 */
@Component
@RequiredArgsConstructor
public class CurrentUser {

    private final UserService userService;

    public User from(HttpServletRequest request) {
        String header = request.getHeader("X-User-Id");
        if (header == null || header.isBlank()) {
            throw new com.learningplatform.exception.BadRequestException(
                    "X-User-Id header is required: log in and pass your id");
        }
        Long id;
        try {
            id = Long.parseLong(header);
        } catch (NumberFormatException e) {
            throw new com.learningplatform.exception.BadRequestException(
                    "Invalid X-User-Id: " + header);
        }
        return userService.getActive(id);
    }
}