package com.learningplatform.service;

import com.learningplatform.domain.Course;
import com.learningplatform.domain.EventType;
import com.learningplatform.domain.Material;
import com.learningplatform.domain.MaterialAccess;
import com.learningplatform.domain.MaterialStatus;
import com.learningplatform.domain.MaterialType;
import com.learningplatform.domain.User;
import com.learningplatform.exception.BadRequestException;
import com.learningplatform.exception.NotFoundException;
import com.learningplatform.repository.MaterialRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MaterialService {

    private final MaterialRepository materialRepository;
    private final CourseService courseService;
    private final EventLogService eventLogService;
    private final UserService userService;

    public Material get(Long id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Material " + id + " not found"));
    }

    /** Course table of contents: users see only published, author/admin see all. */
    public List<Material> listFor(Long courseId, User viewer) {
        Course course = courseService.get(courseId);
        if (viewer != null
                && (course.getAuthor().getId().equals(viewer.getId())
                        || userService.isAdmin(viewer))) {
            return materialRepository.findByCourseIdOrderBySortOrderAsc(courseId);
        }
        return materialRepository.findByCourseIdAndStatusOrderBySortOrderAsc(
                courseId, MaterialStatus.PUBLISHED);
    }

    @Transactional
    public Material create(User author, Long courseId, String title, MaterialType type,
                           MaterialAccess access, String content, Integer sortOrder,
                           String label) {
        Course course = courseService.getForEdit(author, courseId);
        Material material = new Material(course, title, type, access, content,
                sortOrder != null ? sortOrder : (int) materialRepository.countByCourseId(courseId) + 1);
        material.setLabel(normalizeLabel(label));
        material = materialRepository.save(material);
        eventLogService.record(author, EventType.MATERIAL_CREATED,
                "material " + material.getId() + " of course " + courseId);
        return material;
    }

    @Transactional
    public Material update(User editor, Long materialId, String title, MaterialType type,
                           MaterialAccess access, String content, Integer sortOrder,
                           String label) {
        Material material = getForEdit(editor, materialId);
        if (title != null) {
            material.setTitle(title);
        }
        if (type != null) {
            material.setType(type);
        }
        if (access != null) {
            material.setAccess(access);
        }
        if (content != null) {
            material.setContent(content);
        }
        if (sortOrder != null) {
            material.setSortOrder(sortOrder);
        }
        if (label != null) {
            material.setLabel(normalizeLabel(label));
        }
        material.setUpdatedAt(Instant.now());
        eventLogService.record(editor, EventType.MATERIAL_UPDATED,
                "material " + materialId);
        return materialRepository.save(material);
    }

    @Transactional
    public Material publish(User editor, Long materialId) {
        Material material = getForEdit(editor, materialId);
        if (material.getStatus() == MaterialStatus.PUBLISHED) {
            throw new BadRequestException("Material is already published");
        }
        material.setStatus(MaterialStatus.PUBLISHED);
        material.setUpdatedAt(Instant.now());
        eventLogService.record(editor, EventType.MATERIAL_PUBLISHED,
                "material " + materialId);
        return materialRepository.save(material);
    }

    @Transactional
    public Material archive(User editor, Long materialId) {
        Material material = getForEdit(editor, materialId);
        if (material.getStatus() == MaterialStatus.ARCHIVED) {
            throw new BadRequestException("Material is already archived");
        }
        material.setStatus(MaterialStatus.ARCHIVED);
        material.setUpdatedAt(Instant.now());
        eventLogService.record(editor, EventType.MATERIAL_ARCHIVED,
                "material " + materialId);
        return materialRepository.save(material);
    }

    public Material getForEdit(User editor, Long materialId) {
        Material material = get(materialId);
        courseService.getForEdit(editor, material.getCourse().getId());
        return material;
    }

    private static String normalizeLabel(String label) {
        return label == null || label.isBlank() ? null : label.trim();
    }
}