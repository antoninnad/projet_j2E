package fr.cytech.projetj2e.service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.cytech.projetj2e.dto.NodeSharingResponse;
import fr.cytech.projetj2e.dto.NodeSharingResponse.Person;
import fr.cytech.projetj2e.exception.ForbiddenException;
import fr.cytech.projetj2e.exception.ResourceNotFoundException;
import fr.cytech.projetj2e.model.ActivityAction;
import fr.cytech.projetj2e.model.Membership;
import fr.cytech.projetj2e.model.Node;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.model.UserRole;
import fr.cytech.projetj2e.model.ContributorPermission;
import fr.cytech.projetj2e.repository.MembershipRepository;
import fr.cytech.projetj2e.repository.NodeRepository;
import fr.cytech.projetj2e.repository.UserRepository;

@Service
@Transactional
public class SharingService {

    private final NodeRepository nodes;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final CompanyIsolationService isolation;
    private final PermissionService permissions;
    private final ActivityRecorder activity;

    public SharingService(NodeRepository nodes,
                          UserRepository users,
                          MembershipRepository memberships,
                          CompanyIsolationService isolation,
                          PermissionService permissions,
                          ActivityRecorder activity) {
        this.nodes = nodes;
        this.users = users;
        this.memberships = memberships;
        this.isolation = isolation;
        this.permissions = permissions;
        this.activity = activity;
    }

    @Transactional(readOnly = true)
    public NodeSharingResponse getInfo(User actor, Long nodeId) {
        Node node = isolation.requireNode(actor, nodeId);
        var rights = permissions.permissions(actor, node);
        if (!rights.view()) {
            throw new ResourceNotFoundException("Élément introuvable.");
        }

        var byUsername = Comparator.comparing(Person::username, String.CASE_INSENSITIVE_ORDER);
        var contributors = node.getContributors().stream()
                .map(user -> NodeSharingResponse.Contributor.from(user, node.getContributorPermission(user)))
                .sorted(Comparator.comparing(NodeSharingResponse.Contributor::username, String.CASE_INSENSITIVE_ORDER))
                .toList();
        var excluded = contributors.stream().map(NodeSharingResponse.Contributor::id).collect(Collectors.toSet());
        excluded.add(node.getOwner().getId());
        List<Person> eligible = rights.manage() ? memberships.findByDepartment(node.getDepartment()).stream()
                .map(Membership::getUser)
                .filter(user -> user.isActive() && !excluded.contains(user.getId()))
                .map(Person::from).sorted(byUsername).toList() : List.of();
        int parentLevel = node.getParent() == null ? 0 : node.getParent().getMinAccessLevel();
        return new NodeSharingResponse(node.getId().toString(), node.getName(), node.getDepartment().getName(),
                Person.from(node.getOwner()), node.getMinAccessLevel(), parentLevel,
                accessLevel(actor, node), isCompanyAdmin(actor), rights.manage(), contributors, eligible);
    }

    public Node setThreshold(User actor, Long nodeId, int threshold) {
        Node node = isolation.requireNode(actor, nodeId);
        permissions.requireManage(actor, node);
        if (threshold < 0) {
            throw new IllegalArgumentException("Le seuil ne peut pas être négatif.");
        }
        if (!isCompanyAdmin(actor)) {
            if (threshold < accessLevel(actor, node)) {
                throw new ForbiddenException(
                        "Vous ne pouvez pas définir un seuil inférieur à votre niveau d'accès.");
            }
        }
        int previous = node.getMinAccessLevel();
        node.setMinAccessLevel(threshold);
        Node saved = nodes.save(node);
        if (previous != threshold) {
            activity.node(actor, ActivityAction.THRESHOLD_CHANGED, saved, ActivityRecorder.change(previous, threshold));
        }
        return saved;
    }

    public Node addContributor(User actor, Long nodeId, Long contributorId,
                               ContributorPermission permission) {
        Node node = isolation.requireNode(actor, nodeId);
        permissions.requireManage(actor, node);
        User contributor = users.findByIdAndCompany(requireId(contributorId), actor.getCompany())
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Contributeur introuvable."));
        if (permission == null) {
            throw new IllegalArgumentException("Indiquez la permission du contributeur.");
        }
        node.addContributor(contributor, permission);
        Node saved = nodes.save(node);
        activity.node(actor, ActivityAction.CONTRIBUTOR_ADDED, saved, contributor, null);
        return saved;
    }

    public Node addContributor(User actor, Long nodeId, Long contributorId) {
        return addContributor(actor, nodeId, contributorId, ContributorPermission.EDIT);
    }

    public Node removeContributor(User actor, Long nodeId, Long contributorId) {
        Node node = isolation.requireNode(actor, nodeId);
        permissions.requireManage(actor, node);
        User contributor = users.findByIdAndCompany(requireId(contributorId), actor.getCompany())
                .orElseThrow(() -> new ResourceNotFoundException("Contributeur introuvable."));
        node.removeContributor(contributor);
        Node saved = nodes.save(node);
        activity.node(actor, ActivityAction.CONTRIBUTOR_REMOVED, saved, contributor, null);
        return saved;
    }

    private static boolean isCompanyAdmin(User actor) {
        return actor != null && actor.getRole() == UserRole.COMPANY_ADMIN;
    }

    private int accessLevel(User user, Node node) {
        return memberships.findByUserAndDepartment(user, node.getDepartment())
                .map(Membership::getAccessLevel)
                .orElse(-1);
    }

    private static Long requireId(Long id) {
        if (id == null) {
            throw new ResourceNotFoundException("Contributeur introuvable.");
        }
        return id;
    }
}
