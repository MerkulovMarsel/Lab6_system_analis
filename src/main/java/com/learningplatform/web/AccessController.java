package com.learningplatform.web;

import com.learningplatform.domain.User;
import com.learningplatform.service.AccessService;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.MaterialService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Opening a material (spec, items 6, 7): free materials are open to everyone,
 * paid ones require an active subscription; grants/denials go to the journal.
 */
@RestController
@RequiredArgsConstructor
public class AccessController {

    private final AccessService accessService;
    private final MaterialService materialService;
    private final CurrentUser currentUser;

    @GetMapping("/api/materials/{id}/open")
    public Dto.MaterialContent open(@PathVariable Long id, HttpServletRequest request) {
        User user = currentUser.from(request);
        String content = accessService.open(user, id);
        var material = materialService.get(id);
        return new Dto.MaterialContent(material.getId(), material.getTitle(), content);
    }
}