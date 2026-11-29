package fr.cytech.projetj2e.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fr.cytech.projetj2e.dto.PageResponse;
import fr.cytech.projetj2e.dto.PublicUser;
import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.service.SessionIdentityService;
import fr.cytech.projetj2e.service.UserAdministrationService;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/users")
public class UserAdministrationRestController {

    public record UpdateUserRequest(String firstName, String lastName, AccountStatus status) {}

    private static final int MAX_PAGE_SIZE = 100;

    private final UserAdministrationService administration;
    private final SessionIdentityService identity;

    public UserAdministrationRestController(UserAdministrationService administration,
                                            SessionIdentityService identity) {
        this.administration = administration;
        this.identity = identity;
    }

    @GetMapping
    public PageResponse<PublicUser> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) String search,
            HttpSession session) {
        if (page < 0) {
            throw new IllegalArgumentException("Le numéro de page doit être positif ou nul.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("La taille de page doit être comprise entre 1 et "
                    + MAX_PAGE_SIZE + ".");
        }
        if (search != null && search.length() > 100) {
            throw new IllegalArgumentException("La recherche ne doit pas dépasser 100 caractères.");
        }

        User actor = identity.requireActiveMember(session);
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        Page<User> users = administration.listCompanyUsers(actor, status, search, pageable);
        return PageResponse.from(users, PublicUser::from);
    }

    @GetMapping("/{id}")
    public PublicUser getUser(@PathVariable Long id, HttpSession session) {
        User actor = identity.requireActiveMember(session);
        return PublicUser.from(administration.getVisibleUser(actor, id));
    }

    @PostMapping("/{id}/approve")
    public PublicUser approve(@PathVariable Long id, HttpSession session) {
        User actor = identity.requireActiveMember(session);
        return PublicUser.from(administration.approve(actor, id));
    }

    @PostMapping("/{id}/decline")
    public ResponseEntity<Void> decline(@PathVariable Long id, HttpSession session) {
        User actor = identity.requireActiveMember(session);
        administration.decline(actor, id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}")
    public PublicUser update(@PathVariable Long id,
                             @RequestBody UpdateUserRequest request,
                             HttpSession session) {
        User actor = identity.requireActiveMember(session);
        if (request != null && request.status() != null) {
            User updated = switch (request.status()) {
                case DISABLED -> administration.disable(actor, id);
                case ACTIVE -> administration.reactivate(actor, id);
                case PENDING -> throw new IllegalArgumentException("Un compte actif ne peut pas repasser en attente.");
            };
            return PublicUser.from(updated);
        }
        User updated = administration.updateOwnName(
                actor,
                id,
                request != null ? request.firstName() : null,
                request != null ? request.lastName() : null);
        PublicUser publicUser = PublicUser.from(updated);
        if (session != null && session.getAttribute(FrontendModelAdvice.ATTR_PUBLIC_USER) != null) {
            session.setAttribute(FrontendModelAdvice.ATTR_PUBLIC_USER, publicUser);
        }
        return publicUser;
    }

    private static Sort parseSort(String rawSort) {
        String[] parts = rawSort == null || rawSort.isBlank()
                ? new String[] {"id", "asc"}
                : rawSort.split(",", 2);
        String property = parts[0].strip();
        String direction = parts.length > 1 ? parts[1].strip() : "asc";
        if (!"asc".equalsIgnoreCase(direction) && !"desc".equalsIgnoreCase(direction)) {
            throw new IllegalArgumentException("Le sens du tri doit être asc ou desc.");
        }
        if (!switch (property) {
            case "id", "username", "firstName", "lastName", "email", "status", "role" -> true;
            default -> false;
        }) {
            throw new IllegalArgumentException("Tri de compte non pris en charge.");
        }
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;
        return Sort.by(sortDirection, property);
    }
}
