# T47 — Guide de recette, checklist de livraison et évolutions interface (F1/F2)

## 1. Commandes de validation reproductibles pour les 4 membres

```bash
# Prérequis : Java 17+ (OpenJDK 17 ou 21), Node.js >= 22.12 (via nvm : nvm use), npm >= 10

# 1. Suite complète Backend (migrations Flyway V1–V5, JPA, services, contrôleurs MVC/REST, WebSocket)
./mvnw test

# 2. Suite CI Frontend (Node check, ESLint strict, TypeScript, Vitest + couverture, build Vite, verify-bundle)
cd frontend && npm run ci

# 3. Suite navigateur de bout en bout Playwright sur vrai serveur Spring Boot + H2 + données de démo
cd frontend && npx playwright test
```

---

## 2. Traçabilité de la checklist de livraison (`work.md` section 6)

| Critère de la checklist | Statut | Preuve automatisée / fichier de référence |
|---|---|---|
| Lancement reproductible avec versions d'outils documentées | Vérifié | `README.md`, `frontend/.nvmrc`, `frontend/scripts/check-node.mjs`, `Dockerfile` |
| `GET /`, `/register`, `/login` rendent Thymeleaf avec fragments communs | Vérifié | `HomeControllerTest.java`, `frontend/e2e/f1-parcours.spec.ts` |
| `GET /dashboard` protège l'accès, affiche les ressources autorisées et préserve les routes MVC | Vérifié | `PageController.java`, `HomeControllerTest.java`, `frontend/e2e/f1-parcours.spec.ts` |
| Profils `h2` (fichier) et `postgres` fonctionnels + persistance après redémarrage | Vérifié | `PersistenceAcrossRestartTest.java`, `.github/workflows/backend-ci.yml` |
| `RegisterDTO` / `LoginDTO`, `findByEmail`, `UserService.findUser`, BCrypt | Vérifié | `UserServiceTest.java`, `UserRepositoryTest.java` |
| `POST /register`, `POST /login`, `POST /logout` avec CSRF et `PublicUser` sans secrets | Vérifié | `PublicUserTest.java`, `HomeControllerTest.java`, `f1-parcours.spec.ts` |
| Relations `@OneToOne` (`User`/`UserProfile`), `@OneToMany` (`Folder`), `@ManyToMany` (`Node`) | Vérifié | `CompanyRelationsTest.java`, `FolderTreeTest.java` |
| Création d'une entreprise isolée et de son premier administrateur | Vérifié | `CompanyCreationServiceTest.java`, `f1-parcours.spec.ts` |
| Inscription complète et obligation d'approbation avant connexion | Vérifié | `UserAdministrationRestControllerTest.java`, `f1-parcours.spec.ts` |
| Connexion, restauration, déconnexion, expiration et révocation par désactivation | Vérifié | `SessionIdentityServiceTest.java`, `session.test.ts`, `f1-parcours.spec.ts` |
| Profils, avatars, mot de passe persistés et annuaire limité à l'entreprise | Vérifié | `ProfileServiceTest.java`, `directory-profile-panel.test.tsx`, `f1-parcours.spec.ts` |
| Création de département + dossier racine, membres et niveaux `L` modifiables | Vérifié | `DepartmentServiceTest.java`, `DepartmentRestControllerTest.java`, `f1-parcours.spec.ts` |
| Matrice complète des permissions `L` / `M` (dont propriétaire/contributeur sous le seuil) | Vérifié | `PermissionServiceTest.java`, `SharingServiceTest.java`, `documents.spec.ts` |
| Isolation stricte URL / API / WebSocket entre entreprises | Vérifié | `DocumentsApiIntegrationTest.java`, `ChatWebSocketIntegrationTest.java`, `f1-parcours.spec.ts` |
| Création, import, consultation, édition, déplacement et suppression selon droits | Vérifié | `FolderManagementServiceTest.java`, `FileManagementServiceTest.java`, `documents.spec.ts` |
| Refus des cycles, seuils incohérents, sous-arbres protégés et limite d'import 20 Mo (`413`) | Vérifié | `DocumentsApiIntegrationTest.java`, `documents.spec.ts` |
| Conflit d'édition concurrente (`409`) avec préservation du brouillon local | Vérifié | `file-workspace.test.tsx`, `documents.spec.ts` |
| Recherche, favoris et activité filtrés dynamiquement selon les droits | Vérifié | `SearchAndFavoriteServiceTest.java`, `ActivityServiceTest.java`, `activity-feed-panel.test.tsx` |
| Chat temps réel entre deux comptes actifs, non-lus et rattrapage sans doublon | Vérifié | `ChatWebSocketIntegrationTest.java`, `chat.spec.ts` |
| Confidentialité des conversations privées vis-à-vis des tiers et de l'administrateur | Vérifié | `ChatServiceTest.java`, `DocumentsApiIntegrationTest.java` |
| Persistance au redémarrage + sauvegarde/restauration base et stockage | Vérifié | `PersistenceAcrossRestartTest.java`, `scripts/sauvegarde.sh`, `scripts/restauration.sh`, `docs/T46_DONNEES_ET_SAUVEGARDE.md` |
| Accessibilité mobile (320–390 px) et clavier, états vides/chargement/erreur en français | Vérifié | `mobile.spec.ts`, `f1-parcours.spec.ts`, suites Vitest |
| CI verte et point d'entrée commun (Thymeleaf + `/ui` + `/api` + `/ws/chat`) | Vérifié | `.github/workflows/{backend-ci,frontend-ci}.yml`, `docs/T45_DEPLOIEMENT_FRONTEND.md` |
| Deux entreprises de démo et plusieurs niveaux de droits réels sans données simulées | Vérifié | `DemoDataSeeder.java`, `DemoDataSeederTest.java`, `docs/T46_DONNEES_ET_SAUVEGARDE.md` |

---

## 3. Contribution F1 au backlog et chiffrage des évolutions d'interface (pour `T49` avec F2)

Ces évolutions post-livraison (priorité **P2**) sont volontairement exclues du périmètre de la démonstration actuelle :

| Évolution interface | Conception UI / UX (F1 + F2) | Estimation frontend |
|---|---|---|
| **Conversations de groupe** | Création de salons nommés entre ≥ 3 collègues actifs de l'entreprise, liste des participants en tiroir latéral (`Sheet`) et badges non-lus groupés dans `AppSidebar`. | **3 j/h** |
| **Historique complet des versions** | Onglet « Versions » dans `DocumentDetails` avec diff visuel ligne à ligne par rapport à la version courante et bouton de restauration protégé par `@Version`. | **2,5 j/h** |
| **Corbeille documentaire** | Vue « Corbeille » dans `FileWorkspace` permettant à l'auteur ou à l'administrateur de restaurer ou purger définitivement un élément sous 30 jours. | **2 j/h** |
| **Notifications générales** | Centre de notifications (`Popover` dans `TopCommandBar`) agrégeant approbations, partages et mentions en s'appuyant sur le flux d'activité `T36`/`T37`. | **2 j/h** |
| **Coédition simultanée** | Curseurs de présence temps réel (`PresenceAvatar`) et synchronisation CRDT (Yjs) sur l'éditeur Markdown/texte existant. | **5 j/h** |
