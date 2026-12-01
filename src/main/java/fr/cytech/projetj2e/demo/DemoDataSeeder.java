package fr.cytech.projetj2e.demo;

import java.awt.Color;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import fr.cytech.projetj2e.model.AccountStatus;
import fr.cytech.projetj2e.model.Company;
import fr.cytech.projetj2e.model.ContributorPermission;
import fr.cytech.projetj2e.model.Department;
import fr.cytech.projetj2e.model.File;
import fr.cytech.projetj2e.model.User;
import fr.cytech.projetj2e.model.UserProfile;
import fr.cytech.projetj2e.model.UserRole;
import fr.cytech.projetj2e.repository.CompanyRepository;
import fr.cytech.projetj2e.repository.FileRepository;
import fr.cytech.projetj2e.repository.UserRepository;
import fr.cytech.projetj2e.service.ChatService;
import fr.cytech.projetj2e.service.CompanyStorage;
import fr.cytech.projetj2e.service.DepartmentService;
import fr.cytech.projetj2e.service.FavoriteService;
import fr.cytech.projetj2e.service.FileManagementService;
import fr.cytech.projetj2e.service.FileUploadService;
import fr.cytech.projetj2e.service.FolderManagementService;
import fr.cytech.projetj2e.service.FolderService;
import fr.cytech.projetj2e.service.SharingService;

/**
 * Données de démonstration (T46) : deux entreprises fictives, des comptes à plusieurs niveaux d'accès, des documents
 * de chaque type, des contributeurs, des favoris et des conversations. Tout passe par les vrais services : droits,
 * versions, journal d'activité et chat sont produits comme en usage réel.
 *
 * Idempotent : une entreprise de démo déjà présente (par son code) n'est pas recréée. Si sa base est là mais que des
 * contenus manquent sur le disque (base restaurée sans le stockage, ou dépôt cloné : storage/ n'est pas versionné),
 * ces contenus sont réécrits. Chaque entreprise est créée dans une seule transaction : tout ou rien.
 *
 * Comptes (mot de passe commun {@link #PASSWORD}) : voir docs/T46_DONNEES_ET_SAUVEGARDE.md.
 */
@Component
public class DemoDataSeeder {

    public static final String PASSWORD = "Demo2026!";
    public static final String NOVA = "NOVA";
    public static final String HORIZON = "HORIZON";

    /** Ce que le dernier passage a fait. */
    public record Result(boolean novaCreated, boolean horizonCreated, int restoredContents) {}

    private record Document(String type, byte[] content) {}

    /** Contenu final de chaque document de démo (après les enregistrements de la démo), par nom de fichier. */
    private static final Map<String, Document> DOCUMENTS = documents();

    private final CompanyRepository companies;
    private final UserRepository users;
    private final FileRepository files;
    private final PasswordEncoder passwordEncoder;
    private final DepartmentService departments;
    private final FolderService folderService;
    private final FolderManagementService folders;
    private final FileUploadService uploads;
    private final FileManagementService fileManagement;
    private final SharingService sharing;
    private final ChatService chat;
    private final FavoriteService favorites;
    private final CompanyStorage storage;
    private final TransactionTemplate transaction;
    private final EntityManager entityManager;

    public DemoDataSeeder(CompanyRepository companies, UserRepository users, FileRepository files,
                          PasswordEncoder passwordEncoder, DepartmentService departments, FolderService folderService,
                          FolderManagementService folders, FileUploadService uploads,
                          FileManagementService fileManagement, SharingService sharing, ChatService chat,
                          FavoriteService favorites, CompanyStorage storage, PlatformTransactionManager transactions,
                          EntityManager entityManager) {
        this.companies = companies;
        this.users = users;
        this.files = files;
        this.passwordEncoder = passwordEncoder;
        this.departments = departments;
        this.folderService = folderService;
        this.folders = folders;
        this.uploads = uploads;
        this.fileManagement = fileManagement;
        this.sharing = sharing;
        this.chat = chat;
        this.favorites = favorites;
        this.storage = storage;
        this.transaction = new TransactionTemplate(transactions);
        this.entityManager = entityManager;
    }

    /** Crée ce qui manque et réécrit les contenus de démo absents du disque. */
    public Result seed() {
        boolean nova = !companies.existsByCode(NOVA) && Boolean.TRUE.equals(transaction.execute(status -> seedNova()));
        boolean horizon = !companies.existsByCode(HORIZON) && Boolean.TRUE.equals(transaction.execute(status -> seedHorizon()));
        Integer restored = transaction.execute(status -> restoreMissingContents());
        return new Result(nova, horizon, restored == null ? 0 : restored);
    }

    // ---------------------------------------------------------------- Atelier Nova

    private boolean seedNova() {
        Company nova = companies.save(new Company("Atelier Nova", NOVA));
        User camille = user(nova, "camille.laurent", "Camille", "Laurent", UserRole.COMPANY_ADMIN, AccountStatus.ACTIVE,
                "Directrice de l'atelier, administratrice de l'espace.");
        User lea = user(nova, "lea.martin", "Léa", "Martin", UserRole.MEMBER, AccountStatus.ACTIVE,
                "Responsable financière et communication.");
        User hugo = user(nova, "hugo.bernard", "Hugo", "Bernard", UserRole.MEMBER, AccountStatus.ACTIVE,
                "Contrôleur de gestion.");
        User ines = user(nova, "ines.petit", "Inès", "Petit", UserRole.MEMBER, AccountStatus.ACTIVE,
                "Assistante, nouvelle arrivée.");
        user(nova, "tom.garcia", "Tom", "Garcia", UserRole.MEMBER, AccountStatus.PENDING,
                "Inscription en attente d'approbation.");

        Department finance = departments.create(camille, "Finance");
        Department communication = departments.create(camille, "Communication");
        Department rh = departments.create(camille, "Ressources humaines");
        departments.setMember(camille, finance.getId(), lea, 1);
        departments.setMember(camille, finance.getId(), hugo, 2);
        departments.setMember(camille, finance.getId(), ines, 3);
        departments.setMember(camille, communication.getId(), lea, 1);
        departments.setMember(camille, communication.getId(), ines, 3);
        departments.setMember(camille, rh.getId(), lea, 1);

        Long financeRoot = root(finance);
        Long communicationRoot = root(communication);
        Long rhRoot = root(rh);
        sharing.setThreshold(camille, financeRoot, 3);
        sharing.setThreshold(camille, communicationRoot, 3);
        sharing.setThreshold(camille, rhRoot, 3);

        // Finance : seuils 0, 1 et 2 pour montrer ce que chacun voit.
        Long budget = folders.createFolder(camille, financeRoot, "Budget 2026").id();
        sharing.setThreshold(camille, budget, 2);
        Long confidential = folders.createFolder(camille, financeRoot, "Confidentiel").id();
        sharing.setThreshold(camille, confidential, 1);
        Long invoices = folders.createFolder(camille, financeRoot, "Factures").id();
        Long readme = upload(camille, financeRoot, "lisez-moi.txt");
        Long forecast = upload(camille, budget, "budget-previsionnel.csv");
        Long assumptions = upload(camille, budget, "hypotheses.md");
        upload(camille, confidential, "salaires-2026.csv");
        Long invoice = upload(camille, invoices, "facture-2026-001.pdf");

        // Communication : dossier créé par Léa (niveau 1 > seuil 0), image, SVG (téléchargement seul) et texte.
        Long brand = folders.createFolder(lea, communicationRoot, "Charte graphique").id();
        upload(lea, brand, "logo-nova.png");
        upload(lea, brand, "palette.svg");
        upload(lea, communicationRoot, "plan-communication.md");

        // Ressources humaines : document au seuil 1, réservé à Léa et à l'administratrice.
        Long rules = upload(camille, rhRoot, "reglement-interieur.txt");
        sharing.setThreshold(camille, rules, 1);

        // Hugo reçoit une permission documentaire EDIT : il peut modifier le budget, pas le supprimer.
        sharing.addContributor(camille, forecast, hugo.getId(), ContributorPermission.EDIT);
        fileManagement.saveText(hugo, forecast, contentOf("budget-previsionnel.csv"), currentVersion(forecast));
        fileManagement.saveText(lea, assumptions, contentOf("hypotheses.md"), currentVersion(assumptions));

        favorites.add(lea, forecast);
        favorites.add(hugo, invoice);
        favorites.add(ines, readme);

        Long budgetTalk = chat.open(lea, hugo.getId()).id();
        chat.send(lea, budgetTalk, "Bonjour Hugo, peux-tu relire le budget prévisionnel ?", "demo-nova-1");
        chat.send(hugo, budgetTalk, "C'est fait : j'ai ajouté la ligne déplacements.", "demo-nova-2");
        chat.send(lea, budgetTalk, "Merci ! Je le valide demain matin.", "demo-nova-3"); // non lu par Hugo
        Long welcome = chat.open(camille, ines.getId()).id();
        chat.send(camille, welcome, "Bienvenue dans l'équipe, Inès ! Le fichier « lisez-moi » t'attend dans Finance.", "demo-nova-4");
        return true;
    }

    // ---------------------------------------------------------------- Horizon Logistique

    private boolean seedHorizon() {
        Company horizon = companies.save(new Company("Horizon Logistique", HORIZON));
        User nadia = user(horizon, "nadia.roux", "Nadia", "Roux", UserRole.COMPANY_ADMIN, AccountStatus.ACTIVE,
                "Directrice des opérations.");
        User paul = user(horizon, "paul.moreau", "Paul", "Moreau", UserRole.MEMBER, AccountStatus.ACTIVE,
                "Chef d'équipe entrepôt.");
        User sarah = user(horizon, "sarah.lambert", "Sarah", "Lambert", UserRole.MEMBER, AccountStatus.ACTIVE,
                "Préparatrice de commandes.");

        Department operations = departments.create(nadia, "Exploitation");
        departments.setMember(nadia, operations.getId(), paul, 1);
        departments.setMember(nadia, operations.getId(), sarah, 3);
        Long root = root(operations);
        sharing.setThreshold(nadia, root, 3);
        upload(nadia, root, "planning-livraisons.csv");
        Long procedures = folders.createFolder(nadia, root, "Procédures").id();
        sharing.setThreshold(nadia, procedures, 1);
        upload(nadia, procedures, "securite-entrepot.md");

        Long talk = chat.open(nadia, paul.getId()).id();
        chat.send(nadia, talk, "Paul, la tournée de jeudi est avancée à 7 h.", "demo-horizon-1");
        chat.send(paul, talk, "Bien noté, je préviens l'équipe.", "demo-horizon-2");
        return true;
    }

    // ---------------------------------------------------------------- Réparation des contenus

    /** Réécrit les contenus de démo absents du disque ; ne touche à aucun autre fichier. */
    private int restoreMissingContents() {
        int restored = 0;
        for (String code : List.of(NOVA, HORIZON)) {
            Company company = companies.findByCode(code).orElse(null);
            if (company == null) {
                continue;
            }
            for (File file : files.findByCompany_Id(company.getId())) {
                Document document = DOCUMENTS.get(file.getName());
                if (document != null && !Files.isRegularFile(storage.resolve(file))) {
                    storage.writeExisting(file, document.content());
                    restored++;
                }
            }
        }
        return restored;
    }

    // ---------------------------------------------------------------- Outils

    private User user(Company company, String login, String firstName, String lastName, UserRole role,
                      AccountStatus status, String bio) {
        User user = new User();
        user.setUsername(login);
        user.setEmail(login + "@" + company.getCode().toLowerCase() + ".example");
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setStatus(status);
        user.setCompany(company);
        UserProfile profile = new UserProfile();
        profile.setBio(bio);
        user.setProfile(profile);
        return users.save(user);
    }

    /** Version actuelle, comme l'interface la relirait avant d'enregistrer (l'ajout d'un contributeur l'incrémente). */
    private Long currentVersion(Long fileId) {
        entityManager.flush();
        return files.findById(fileId).orElseThrow().getVersion();
    }

    private Long root(Department department) {
        return folderService.findDepartmentRoot(department).orElseThrow().getId();
    }

    /** Importe un document de démo par le vrai service d'import ; le contenu initial est celui de la démo. */
    private Long upload(User actor, Long folderId, String name) {
        Document document = DOCUMENTS.get(name);
        byte[] initial = INITIAL_VERSIONS.getOrDefault(name, document.content());
        return uploads.upload(actor, folderId, new InMemoryMultipartFile(name, document.type(), initial)).id();
    }

    private static String contentOf(String name) {
        return new String(DOCUMENTS.get(name).content(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Versions importées avant un enregistrement de la démo (le contenu final est dans DOCUMENTS). */
    private static final Map<String, byte[]> INITIAL_VERSIONS = Map.of(
            "budget-previsionnel.csv", DemoDocuments.text("""
                    poste;montant
                    Salaires;182000
                    Locaux;36000
                    Logiciels;9400
                    """),
            "hypotheses.md", DemoDocuments.text("""
                    # Hypothèses budgétaires 2026

                    - Croissance du chiffre d'affaires : 8 %
                    """));

    private static Map<String, Document> documents() {
        Map<String, Document> documents = new LinkedHashMap<>();
        documents.put("lisez-moi.txt", new Document("text/plain", DemoDocuments.text("""
                Bienvenue dans l'espace Finance de l'Atelier Nova.

                - Confidentiel : salaires (réservé au niveau 1).
                - Budget 2026 : prévisions (niveaux 1 et 2).
                - Factures : pièces comptables, consultables par toute l'équipe Finance (jusqu'au niveau 3).
                """)));
        documents.put("budget-previsionnel.csv", new Document("text/csv", DemoDocuments.text("""
                poste;montant
                Salaires;182000
                Locaux;36000
                Logiciels;9400
                Déplacements;6800
                """)));
        documents.put("hypotheses.md", new Document("text/markdown", DemoDocuments.text("""
                # Hypothèses budgétaires 2026

                - Croissance du chiffre d'affaires : 8 %
                - Deux recrutements au second semestre
                - Loyer indexé de 3,5 %
                """)));
        documents.put("salaires-2026.csv", new Document("text/csv", DemoDocuments.text("""
                poste;effectif;masse salariale annuelle
                Design;4;168000
                Développement;3;141000
                Administration;2;74000
                """)));
        documents.put("facture-2026-001.pdf", new Document("application/pdf", DemoDocuments.pdf(
                "Atelier Nova - Facture 2026-001",
                "Client : Horizon Logistique (fictif)",
                "Prestation : identite visuelle",
                "Montant HT : 4 200 EUR",
                "Echeance : 30 jours")));
        documents.put("logo-nova.png", new Document("image/png", DemoDocuments.logo("NOVA", new Color(0x1f3a5f))));
        documents.put("palette.svg", new Document("image/svg+xml", DemoDocuments.palette()));
        documents.put("plan-communication.md", new Document("text/markdown", DemoDocuments.text("""
                # Plan de communication 2026

                1. Refonte du site (mars)
                2. Salon du design (juin)
                3. Lettre d'information trimestrielle
                """)));
        documents.put("reglement-interieur.txt", new Document("text/plain", DemoDocuments.text("""
                Règlement intérieur de l'Atelier Nova (extrait fictif).
                Horaires : 9 h - 17 h 30, télétravail deux jours par semaine.
                """)));
        documents.put("planning-livraisons.csv", new Document("text/csv", DemoDocuments.text("""
                jour;tournée;chauffeur
                lundi;Nord;Équipe A
                jeudi;Sud (départ 7 h);Équipe B
                """)));
        documents.put("securite-entrepot.md", new Document("text/markdown", DemoDocuments.text("""
                # Sécurité de l'entrepôt

                - Chaussures de sécurité obligatoires
                - Allées dégagées en permanence
                """)));
        return Map.copyOf(documents);
    }
}
