package com.spot.service;

import com.spot.dto.ProjectDtos;
import com.spot.exception.ResourceNotFoundException;
import com.spot.model.Project;
import com.spot.model.Scan;
import com.spot.model.User;
import com.spot.repository.ProjectRepository;
import com.spot.repository.ScanRepository;
import com.spot.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ScanRepository scanRepository;
    private final UserRepository userRepository;
    private final UrlSafetyGuard urlSafetyGuard;

    @Transactional(readOnly = true)
    public List<ProjectDtos.ProjectResponse> listAll() {
        return projectRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectDtos.ProjectResponse getById(UUID id) {
        return toResponse(findOrThrow(id));
    }

    @Transactional
    public ProjectDtos.ProjectResponse create(ProjectDtos.ProjectRequest req) {
        boolean allowLocal = req.allowLocalUrl() == null || req.allowLocalUrl();
        String validatedUrl = urlSafetyGuard.validateAndResolve(req.targetUrl(), allowLocal, null).toString();

        Project project = Project.builder()
                .name(req.name().trim())
                .targetUrl(validatedUrl)
                .description(req.description() != null ? req.description().trim() : null)
                .allowLocalUrl(allowLocal)
                .owner(resolveCurrentUser().orElse(null))
                .build();

        return toResponse(projectRepository.save(project));
    }

    @Transactional
    public ProjectDtos.ProjectResponse update(UUID id, ProjectDtos.ProjectRequest req) {
        Project project = findOrThrow(id);
        boolean allowLocal = req.allowLocalUrl() != null ? req.allowLocalUrl() : project.isAllowLocalUrl();
        String validatedUrl = urlSafetyGuard.validateAndResolve(req.targetUrl(), allowLocal, null).toString();

        project.setName(req.name().trim());
        project.setTargetUrl(validatedUrl);
        project.setDescription(req.description() != null ? req.description().trim() : null);
        project.setAllowLocalUrl(allowLocal);

        return toResponse(projectRepository.save(project));
    }

    @Transactional
    public void delete(UUID id) {
        Project project = findOrThrow(id);
        projectRepository.delete(project);
    }

    public Project findOrThrow(UUID id) {
        return projectRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + id));
    }

    private Optional<User> resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof User u) {
            return Optional.of(u);
        }
        return userRepository.findFirstByLocalDefaultTrue();
    }

    private ProjectDtos.ProjectResponse toResponse(Project p) {
        long count = scanRepository.countByProjectId(p.getId());
        Optional<Scan> lastScan = scanRepository.findFirstByProjectIdOrderByCreatedAtDesc(p.getId());
        return new ProjectDtos.ProjectResponse(
                p.getId(),
                p.getName(),
                p.getTargetUrl(),
                p.getDescription(),
                p.isAllowLocalUrl(),
                count,
                lastScan.map(Scan::getHealthScore).orElse(null),
                lastScan.map(s -> s.getStatus().name()).orElse(null),
                lastScan.map(Scan::getCreatedAt).orElse(null),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
