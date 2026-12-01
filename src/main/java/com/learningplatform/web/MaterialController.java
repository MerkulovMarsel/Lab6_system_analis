package com.learningplatform.web;

import com.learningplatform.domain.MaterialAccess;
import com.learningplatform.domain.MaterialType;
import com.learningplatform.domain.User;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.service.CurrentUser;
import com.learningplatform.service.MaterialService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Course materials: table of contents, create, edit, publish, archive (spec, items 3, 7, 8). */
@RestController
@RequiredArgsConstructor
public class MaterialController {

    private final MaterialService materialService;
    private final CurrentUser currentUser;

    @GetMapping("/api/courses/{courseId}/materials")
    public List<Dto.MaterialOut> list(@PathVariable Long courseId, HttpServletRequest request) {
        User viewer = optionalUser(request);
        return materialService.listFor(courseId, viewer).stream()
                .map(Dto.MaterialOut::of)
                .toList();
    }

    @PostMapping("/api/courses/{courseId}/materials")
    public Dto.MaterialOut create(@PathVariable Long courseId,
                                  @RequestBody Dto.MaterialIn in,
                                  HttpServletRequest request) {
        User author = currentUser.from(request);
        MaterialType type = parseType(in.type());
        MaterialAccess access = parseAccess(in.access());
        return Dto.MaterialOut.of(materialService.create(author, courseId,
                in.title(), type, access, in.content(), in.sortOrder(), in.label()));
    }

    @PatchMapping("/api/materials/{id}")
    public Dto.MaterialOut update(@PathVariable Long id, @RequestBody Dto.MaterialIn in,
                                  HttpServletRequest request) {
        User editor = currentUser.from(request);
        return Dto.MaterialOut.of(materialService.update(editor, id,
                in.title(),
                in.type() == null ? null : parseType(in.type()),
                in.access() == null ? null : parseAccess(in.access()),
                in.content(), in.sortOrder(), in.label()));
    }

    @PostMapping("/api/materials/{id}/publish")
    public Dto.MaterialOut publish(@PathVariable Long id, HttpServletRequest request) {
        return Dto.MaterialOut.of(materialService.publish(currentUser.from(request), id));
    }

    @PostMapping("/api/materials/{id}/archive")
    public Dto.MaterialOut archive(@PathVariable Long id, HttpServletRequest request) {
        return Dto.MaterialOut.of(materialService.archive(currentUser.from(request), id));
    }

    private MaterialType parseType(String s) {
        try {
            return MaterialType.valueOf(s.toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Material type must be TEXT, DOCUMENT or VIDEO");
        }
    }

    private MaterialAccess parseAccess(String s) {
        try {
            return MaterialAccess.valueOf(s.toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Access must be FREE or PAID");
        }
    }

    private User optionalUser(HttpServletRequest request) {
        try {
            return currentUser.from(request);
        } catch (Exception e) {
            return null;
        }
    }
}