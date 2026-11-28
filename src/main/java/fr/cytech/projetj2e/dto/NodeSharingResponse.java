package fr.cytech.projetj2e.dto;

import java.util.List;

import fr.cytech.projetj2e.model.User;

public record NodeSharingResponse(
        String nodeId, String nodeName, String departmentName, Person owner,
        int minAccessLevel, int parentMinAccessLevel, int actorAccessLevel,
        boolean isCompanyAdmin, boolean canManageSharing,
        List<Person> contributors, List<Person> eligibleContributors) {

    public record Person(Long id, String username, String firstName, String lastName) {
        public static Person from(User user) {
            return new Person(user.getId(), user.getUsername(), user.getFirstName(), user.getLastName());
        }
    }
}
