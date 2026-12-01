package fr.cytech.projetj2e.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.cytech.projetj2e.dto.NodeSharingResponse;
import fr.cytech.projetj2e.model.ContributorPermission;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.service.SessionIdentityService;
import fr.cytech.projetj2e.service.SharingService;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/nodes/{nodeId}")
public class SharingRestController {

    private final SharingService sharing;
    private final SessionIdentityService identity;

    public SharingRestController(SharingService sharing, SessionIdentityService identity) {
        this.sharing = sharing;
        this.identity = identity;
    }

    @GetMapping("/sharing")
    public NodeSharingResponse getSharing(@PathVariable Long nodeId, HttpSession session) {
        return sharing.getInfo(identity.requireActiveMember(session), nodeId);
    }

    @PatchMapping("/threshold")
    public NodeSharingResponse setThreshold(@PathVariable Long nodeId, @RequestBody ThresholdRequest request,
                                            HttpSession session) {
        User actor = identity.requireActiveMember(session);
        if (request.minAccessLevel() == null) {
            throw new IllegalArgumentException("Indiquez le seuil minimum.");
        }
        sharing.setThreshold(actor, nodeId, request.minAccessLevel());
        return sharing.getInfo(actor, nodeId);
    }

    @PostMapping("/contributors")
    public NodeSharingResponse addContributor(@PathVariable Long nodeId, @RequestBody ContributorRequest request,
                                              HttpSession session) {
        User actor = identity.requireActiveMember(session);
        if (request.userId() == null || request.userId() <= 0) {
            throw new IllegalArgumentException("Sélectionnez un contributeur.");
        }
        sharing.addContributor(actor, nodeId, request.userId(), request.permission());
        return sharing.getInfo(actor, nodeId);
    }

    @DeleteMapping("/contributors/{userId}")
    public NodeSharingResponse removeContributor(@PathVariable Long nodeId, @PathVariable Long userId,
                                                 HttpSession session) {
        User actor = identity.requireActiveMember(session);
        sharing.removeContributor(actor, nodeId, userId);
        return sharing.getInfo(actor, nodeId);
    }

    public record ThresholdRequest(Integer minAccessLevel) {}
    public record ContributorRequest(Long userId, ContributorPermission permission) {}
}
