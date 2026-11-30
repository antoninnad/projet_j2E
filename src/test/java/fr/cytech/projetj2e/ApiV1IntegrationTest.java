package fr.cytech.projetj2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;

import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.Company;
import fr.cytech.projetj2e.model.Department;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.model.UserRole;
import fr.cytech.projetj2e.repository.CompanyRepository;
import fr.cytech.projetj2e.repository.UserRepository;
import fr.cytech.projetj2e.service.DepartmentService;
import fr.cytech.projetj2e.service.FolderService;
import fr.cytech.projetj2e.support.TestBrowser;
import fr.cytech.projetj2e.support.TestBrowser.Response;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * CRUD REST en /api/v1 (sujet : utilisable depuis Bruno, collection dans bruno/), de bout en bout :
 * mêmes réponses qu'en /api, même contrôle de session et de jeton CSRF.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.storage.root=target/test-storage-v1")
class ApiV1IntegrationTest {

    private static final String PASSWORD = "Secret123!";

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository users;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DepartmentService departments;

    @Autowired
    private FolderService folderService;

    @Autowired
    private JsonMapper json;

    private User admin;
    private Long rootId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Company company = companies.save(new Company("V1 " + suffix, "V1" + suffix));
        User user = new User();
        user.setUsername("v1-" + suffix);
        user.setEmail("v1-" + suffix + "@example.test");
        user.setFirstName("Ada");
        user.setLastName("Test");
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setStatus(AccountStatus.ACTIVE);
        user.setRole(UserRole.COMPANY_ADMIN);
        user.setCompany(company);
        admin = users.save(user);
        Department finance = departments.create(admin, "Finance");
        rootId = folderService.findDepartmentRoot(finance).orElseThrow().getId();
    }

    @Test
    void foldersAndFilesHaveAFullCrudUnderApiV1() {
        TestBrowser browser = new TestBrowser(port).login(admin.getEmail(), PASSWORD);

        // Dossier : créer, lire, lister, renommer.
        Response created = browser.json("POST", "/api/v1/folders", "{\"parentId\":" + rootId + ",\"name\":\"Projets\"}");
        assertEquals(201, created.status(), created.body());
        long folderId = node(created).get("id").asLong();
        assertEquals("Projets", node(browser.get("/api/v1/nodes/" + folderId)).get("node").get("name").asString());
        assertTrue(browser.get("/api/v1/folders/" + rootId + "/children").body().contains("Projets"));
        Response renamed = browser.json("PATCH", "/api/v1/folders/" + folderId, "{\"name\":\"Projets 2026\",\"version\":0}");
        assertEquals(200, renamed.status(), renamed.body());

        // Fichier : importer, lire, modifier, renommer, supprimer.
        Response uploaded = browser.upload("/api/v1/folders/" + folderId + "/files", "note.txt", "text/plain",
                "Bonjour".getBytes(StandardCharsets.UTF_8));
        assertEquals(201, uploaded.status(), uploaded.body());
        long fileId = node(uploaded).get("id").asLong();
        assertEquals("Bonjour", browser.get("/api/v1/files/" + fileId + "/content").body());
        assertEquals(200, browser.json("PUT", "/api/v1/files/" + fileId + "/content", "{\"content\":\"v2\",\"version\":0}").status());
        assertEquals(409, browser.json("PUT", "/api/v1/files/" + fileId + "/content", "{\"content\":\"v3\",\"version\":0}").status());
        assertEquals(200, browser.json("PATCH", "/api/v1/files/" + fileId, "{\"name\":\"note-v2.txt\"}").status());
        assertEquals(204, browser.json("DELETE", "/api/v1/files/" + fileId, null).status());
        assertEquals(404, browser.get("/api/v1/files/" + fileId + "/content").status());

        // Dossier : supprimer.
        long version = node(renamed).get("version").asLong();
        assertEquals(204, browser.json("DELETE", "/api/v1/folders/" + folderId + "?version=" + version, null).status());
        assertEquals(404, browser.get("/api/v1/nodes/" + folderId).status());
    }

    @Test
    void apiV1KeepsTheSameSecurityAndErrorsAsApi() {
        assertEquals(403, new TestBrowser(port).get("/api/v1/folders/roots").status());

        TestBrowser browser = new TestBrowser(port).login(admin.getEmail(), PASSWORD);
        String body = "{\"parentId\":" + rootId + ",\"name\":\"Sans jeton\"}";
        assertEquals(403, browser.jsonWithoutCsrf("POST", "/api/v1/folders", body).status());

        Response missing = browser.get("/api/v1/nodes/999999999");
        assertEquals(404, missing.status());
        assertEquals("NOT_FOUND", node(missing).get("code").asString());
        assertEquals(browser.get("/api/folders/roots").body(), browser.get("/api/v1/folders/roots").body());
    }

    private JsonNode node(Response response) {
        return json.readTree(response.body());
    }
}
