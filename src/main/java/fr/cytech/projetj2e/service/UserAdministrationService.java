package fr.cytech.projetj2e.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import fr.cytech.projetj2e.exception.ConflictException;
import fr.cytech.projetj2e.exception.ForbiddenException;
import fr.cytech.projetj2e.exception.ResourceNotFoundException;
import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.ActivityAction;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.model.UserRole;
import fr.cytech.projetj2e.repository.UserRepository;

@Service
@Transactional
public class UserAdministrationService {

    private final UserRepository users;
    private final ActivityRecorder activity;

    public UserAdministrationService(UserRepository users, ActivityRecorder activity) {
        this.users = users;
        this.activity = activity;
    }

    public User approve(User actor, Long userId) {
        User target = requireCompanyTarget(actor, userId);
        if (target.getStatus() != AccountStatus.PENDING) {
            throw new IllegalArgumentException("Ce compte n'est pas en attente d'approbation.");
        }
        target.setStatus(AccountStatus.ACTIVE);
        User saved = users.save(target);
        activity.account(actor, ActivityAction.ACCOUNT_APPROVED, saved);
        return saved;
    }

    public void decline(User actor, Long userId) {
        User target = requireCompanyTarget(actor, userId);
        if (target.getStatus() != AccountStatus.PENDING) {
            throw new IllegalArgumentException("Ce compte n'est pas en attente d'approbation.");
        }
        activity.account(actor, ActivityAction.ACCOUNT_DECLINED, target);
        users.delete(target);
    }

    public User disable(User actor, Long userId) {
        User target = requireCompanyTarget(actor, userId);
        if (actor.getId() != null && actor.getId().equals(target.getId())) {
            throw new ConflictException("Vous ne pouvez pas désactiver votre propre compte administrateur.");
        }
        target.setStatus(AccountStatus.DISABLED);
        User saved = users.save(target);
        activity.account(actor, ActivityAction.ACCOUNT_DISABLED, saved);
        return saved;
    }

    public User reactivate(User actor, Long userId) {
        User target = requireCompanyTarget(actor, userId);
        if (target.getStatus() == AccountStatus.PENDING) {
            throw new ConflictException("Utilisez l'approbation pour activer une demande en attente.");
        }
        target.setStatus(AccountStatus.ACTIVE);
        return users.save(target);
    }

    public User updateOwnName(User actor, Long targetId, String firstName, String lastName) {
        if (actor == null || !actor.isActive()) {
            throw new ForbiddenException("Compte actif requis.");
        }
        if (targetId == null || !targetId.equals(actor.getId())) {
            throw new ForbiddenException("La modification d'un profil est réservée à son propriétaire.");
        }
        String normalizedFirst = firstName != null ? firstName.strip() : actor.getFirstName();
        String normalizedLast = lastName != null ? lastName.strip() : actor.getLastName();
        if (normalizedFirst == null || normalizedFirst.isBlank()
                || normalizedLast == null || normalizedLast.isBlank()) {
            throw new IllegalArgumentException("Le prénom et le nom sont obligatoires.");
        }
        if (normalizedFirst.length() > 100 || normalizedLast.length() > 100) {
            throw new IllegalArgumentException("Le prénom et le nom ne doivent pas dépasser 100 caractères.");
        }
        actor.setFirstName(normalizedFirst);
        actor.setLastName(normalizedLast);
        return users.save(actor);
    }

    @Transactional(readOnly = true)
    public User getVisibleUser(User actor, Long userId) {
        if (actor == null || !actor.isActive() || actor.getCompany() == null) {
            throw new ForbiddenException("Compte actif requis.");
        }
        if (userId == null) {
            throw new ResourceNotFoundException("Compte introuvable.");
        }
        if (userId.equals(actor.getId())) {
            return actor;
        }
        requireCompanyAdmin(actor);
        return users.findByIdAndCompany(userId, actor.getCompany())
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable."));
    }

    @Transactional(readOnly = true)
    public Page<User> listCompanyUsers(User actor, AccountStatus status, String search, Pageable pageable) {
        requireCompanyAdmin(actor);
        String normalizedSearch = search == null || search.isBlank() ? null : search.strip();
        return users.searchCompanyUsers(actor.getCompany(), status, normalizedSearch, pageable);
    }

    private User requireCompanyTarget(User actor, Long userId) {
        requireCompanyAdmin(actor);
        if (userId == null) {
            throw new ResourceNotFoundException("Compte introuvable.");
        }
        return users.findByIdAndCompany(userId, actor.getCompany())
                .orElseThrow(() -> new ResourceNotFoundException("Compte introuvable."));
    }

    private static void requireCompanyAdmin(User actor) {
        if (actor == null || !actor.isActive()
                || actor.getRole() != UserRole.COMPANY_ADMIN
                || actor.getCompany() == null) {
            throw new ForbiddenException("Administrateur de l'entreprise requis.");
        }
    }
}
