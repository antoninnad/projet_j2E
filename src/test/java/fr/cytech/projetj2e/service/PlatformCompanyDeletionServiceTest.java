package fr.cytech.projetj2e.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.ActivityAction;
import fr.cytech.projetj2e.model.ChatMessage;
import fr.cytech.projetj2e.model.Company;
import fr.cytech.projetj2e.model.Conversation;
import fr.cytech.projetj2e.model.Department;
import fr.cytech.projetj2e.model.Favorite;
import fr.cytech.projetj2e.model.File;
import fr.cytech.projetj2e.model.Folder;
import fr.cytech.projetj2e.model.Log;
import fr.cytech.projetj2e.model.Membership;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.model.UserProfile;
import fr.cytech.projetj2e.model.UserRole;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.storage.root=target/test-storage-company-delete"
})
@Import({ PlatformCompanyDeletionService.class, CompanyStorage.class, BCryptPasswordEncoder.class })
class PlatformCompanyDeletionServiceTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private PlatformCompanyDeletionService deletion;

    @Autowired
    private CompanyStorage storage;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void deletesCompanyDataAndStorageButPreservesOtherCompanies() throws IOException {
        Fixture fixture = new TransactionTemplate(transactionManager).execute(status -> {
            Company company = em.persist(new Company("À supprimer", "DEL" + System.nanoTime()));
            Company other = em.persist(new Company("À conserver", "KEEP" + System.nanoTime()));
            User admin = em.persist(user("admin-delete", company, UserRole.COMPANY_ADMIN));
            User member = em.persist(user("member-delete", company, UserRole.MEMBER));
            User otherAdmin = em.persist(user("admin-keep", other, UserRole.COMPANY_ADMIN));
            Department department = em.persist(new Department("Finance", company));
            em.persist(new Membership(member, department, 1));
            Folder root = em.persist(Folder.createRoot(admin, department));
            File file = em.persist(new File(admin, "document", root, "document.txt",
                    "text/plain", "companies/" + company.getId() + "/document", 4));
            root.addContributor(member);
            em.persist(new Favorite(member, file, Instant.EPOCH));
            Conversation conversation = em.persist(new Conversation(admin, member, Instant.EPOCH));
            em.persist(new ChatMessage(conversation, admin, "Privé", "message-1", Instant.EPOCH));
            em.persist(new Log(ActivityAction.FILE_UPLOADED, Instant.EPOCH, company, admin));
            em.flush();

            var storedFile = storage.companyDirectory(company).resolve("document");
            return new Fixture(company.getId(), other.getId(), storedFile, otherAdmin.getId());
        });
        Files.createDirectories(fixture.storedFile().getParent());
        Files.writeString(fixture.storedFile(), "data");

        deletion.delete(fixture.companyId());

        assertEquals(0, jdbc.queryForObject("select count(*) from companies where id = ?",
                Integer.class, fixture.companyId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from companies where id = ?",
                Integer.class, fixture.otherCompanyId()));
        assertEquals(1, jdbc.queryForObject("select count(*) from users where id = ?",
                Integer.class, fixture.otherAdminId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from nodes where company_id = ?",
                Integer.class, fixture.companyId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from conversations where company_id = ?",
                Integer.class, fixture.companyId()));
        assertEquals(0, jdbc.queryForObject("select count(*) from logs where company_id = ?",
                Integer.class, fixture.companyId()));
        assertFalse(Files.exists(fixture.storedFile()));
    }

    private static User user(String username, Company company, UserRole role) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setFirstName(username);
        user.setLastName("Test");
        user.setPasswordHash("hash");
        user.setStatus(AccountStatus.ACTIVE);
        user.setRole(role);
        user.setCompany(company);
        user.setProfile(new UserProfile());
        return user;
    }

    private record Fixture(Long companyId, Long otherCompanyId,
                           Path storedFile, Long otherAdminId) {}
}
