package fr.cytech.projetj2e.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import fr.cytech.projetj2e.dto.NodeResponse;
import fr.cytech.projetj2e.exception.ForbiddenException;
import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.repository.CompanyRepository;
import fr.cytech.projetj2e.repository.FileRepository;
import fr.cytech.projetj2e.repository.UserRepository;
import fr.cytech.projetj2e.service.ChatService;
import fr.cytech.projetj2e.service.CompanyStorage;
import fr.cytech.projetj2e.service.ExplorationService;
import fr.cytech.projetj2e.service.FavoriteService;
import fr.cytech.projetj2e.service.FileContentService;
import fr.cytech.projetj2e.service.FileManagementService;
import fr.cytech.projetj2e.service.SearchService;
import fr.cytech.projetj2e.service.StorageIntegrityService;
import fr.cytech.projetj2e.service.UserService;

/**
 * Données de démonstration (T46) chargées par les vrais services, sur la base du profil actif.
 * Le générateur est appelé explicitement (app.demo.enabled reste désactivé dans les tests).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.storage.root=target/test-storage-demo")
class DemoDataSeederTest {

    @Autowired
    private DemoDataSeeder seeder;

    @Autowired
    private UserRepository users;

    @Autowired
    private UserService userService;

    @Autowired
    private ExplorationService exploration;

    @Autowired
    private SearchService search;

    @Autowired
    private FileContentService contents;

    @Autowired
    private FileManagementService fileManagement;

    @Autowired
    private FavoriteService favorites;

    @Autowired
    private ChatService chat;

    @Autowired
    private StorageIntegrityService integrity;

    @Autowired
    private CompanyStorage storage;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private FileRepository files;

    @BeforeEach
    void seed() {
        seeder.seed();
    }

    @Test
    void demoAccountsLogInWithTheDocumentedPasswordExceptThePendingOne() {
        assertTrue(userService.findUser("camille.laurent@nova.example", DemoDataSeeder.PASSWORD).isPresent());
        assertTrue(userService.findUser("nadia.roux@horizon.example", DemoDataSeeder.PASSWORD).isPresent());
        assertEquals(AccountStatus.PENDING, user("tom.garcia@nova.example").getStatus());
        assertNotNull(user("lea.martin@nova.example").getProfile().getBio());
    }

    @Test
    void eachLevelSeesOnlyWhatItShould() {
        Long financeRoot = financeRootOf(user("camille.laurent@nova.example"));

        assertEquals(List.of("Factures", "lisez-moi.txt"), children(user("ines.petit@nova.example"), financeRoot));
        assertEquals(List.of("Budget 2026", "Factures", "lisez-moi.txt"), children(user("hugo.bernard@nova.example"), financeRoot));
        assertEquals(List.of("Budget 2026", "Confidentiel", "Factures", "lisez-moi.txt"),
                children(user("lea.martin@nova.example"), financeRoot));
        // Horizon ne voit rien de Nova, et inversement.
        assertEquals(0, search.search(user("nadia.roux@horizon.example"), "budget", null, null, 0, 20).page().totalElements());
        assertEquals(0, search.search(user("lea.martin@nova.example"), "planning", null, null, 0, 20).page().totalElements());
    }

    @Test
    void contributorEditedTheBudgetButCannotDeleteIt() {
        User hugo = user("hugo.bernard@nova.example");
        NodeResponse forecast = search.search(hugo, "budget-previsionnel", null, null, 0, 20).items().get(0).node();

        assertEquals(2L, forecast.version()); // ajout du contributeur, puis enregistrement de Hugo
        assertTrue(forecast.permissions().modify());
        assertFalse(forecast.permissions().delete());
        assertThrows(ForbiddenException.class, () -> fileManagement.delete(hugo, forecast.id(), null));
    }

    @Test
    void favoritesConversationsAndUnreadMessagesArePrepared() {
        User hugo = user("hugo.bernard@nova.example");
        assertEquals(List.of("facture-2026-001.pdf"),
                favorites.list(hugo, 0, 20).items().stream().map(favorite -> favorite.node().name()).toList());
        assertEquals(1, chat.unreadTotal(hugo));
        assertEquals(1, chat.list(user("nadia.roux@horizon.example"), 0, 20).page().totalElements());
    }

    @Test
    void generatedDocumentsAreValidAndReadable() throws Exception {
        User lea = user("lea.martin@nova.example");
        Path png = contents.read(lea, fileId(lea, "logo-nova.png")).path();
        assertNotNull(ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(png))));

        String pdf = Files.readString(contents.read(lea, fileId(lea, "facture-2026-001.pdf")).path(), StandardCharsets.ISO_8859_1);
        assertTrue(pdf.startsWith("%PDF-1.4"));
        int xref = Integer.parseInt(pdf.substring(pdf.lastIndexOf("startxref") + 10, pdf.lastIndexOf("%%EOF")).strip());
        assertTrue(pdf.startsWith("xref", xref), "décalage startxref exact");

        assertTrue(Files.readString(contents.read(lea, fileId(lea, "budget-previsionnel.csv")).path()).contains("Déplacements"));
    }

    @Test
    void seedingIsIdempotentAndRestoresMissingContents() throws Exception {
        DemoDataSeeder.Result again = seeder.seed();
        assertFalse(again.novaCreated());
        assertFalse(again.horizonCreated());
        assertEquals(0, again.restoredContents());

        // Base présente, contenu absent (dépôt cloné sans storage/, restauration partielle) : il est réécrit.
        User lea = user("lea.martin@nova.example");
        Path readme = contents.read(lea, fileId(lea, "lisez-moi.txt")).path();
        Files.delete(readme);
        assertEquals(1, seeder.seed().restoredContents());
        assertTrue(Files.readString(readme).startsWith("Bienvenue dans l'espace Finance"));
        assertTrue(missingDemoContents().isEmpty());
    }

    @Test
    void integrityCheckReportsOrphanContents() throws Exception {
        assertTrue(missingDemoContents().isEmpty());
        Path orphan = storage.getRoot().resolve("companies/999999/contenu-orphelin");
        Files.createDirectories(orphan.getParent());
        Files.writeString(orphan, "x");
        try {
            assertTrue(integrity.check().orphans().contains("companies/999999/contenu-orphelin"));
        } finally {
            Files.delete(orphan);
        }
        assertFalse(integrity.check().orphans().contains("companies/999999/contenu-orphelin"));
    }

    // ---------------------------------------------------------------- Outils

    /**
     * Contenus manquants parmi les fichiers de démo. Le bilan complet n'est pas utilisable ici : les tests
     * d'intégration partagent la base de test, chacun avec son propre dossier de stockage.
     */
    private List<Long> missingDemoContents() {
        List<Long> demoFiles = companies.findAll().stream()
                .filter(company -> List.of(DemoDataSeeder.NOVA, DemoDataSeeder.HORIZON).contains(company.getCode()))
                .flatMap(company -> files.findByCompany_Id(company.getId()).stream())
                .map(fr.cytech.projetj2e.model.File::getId)
                .toList();
        assertEquals(11, demoFiles.size());
        return integrity.check().missing().stream().filter(demoFiles::contains).toList();
    }

    private User user(String email) {
        return users.findByEmail(email).orElseThrow();
    }

    private Long financeRootOf(User admin) {
        return exploration.listRoots(admin).stream().filter(root -> root.name().equals("Finance")).findFirst().orElseThrow().id();
    }

    private List<String> children(User actor, Long folderId) {
        return exploration.listChildren(actor, folderId, 0, 50).items().stream().map(NodeResponse::name).toList();
    }

    private Long fileId(User actor, String name) {
        return search.search(actor, name, "file", null, 0, 20).items().get(0).node().id();
    }
}
