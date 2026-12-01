# Lagui — Espace collaboratif multi-entreprises (Projet J2EE)

Application collaborative **Spring Boot 4 / Java**, **Thymeleaf** et **React 19 / TypeScript / Tailwind CSS v4 (shadcn/ui)** permettant aux salariés d'une entreprise de partager des dossiers et fichiers selon des seuils de permissions par département, de consulter l'annuaire interne, de suivre l'activité et d'échanger par chat privé en temps réel.

Chaque entreprise est strictement isolée : comptes, départements, documents, profils, journal d'activité et conversations d'une entreprise ne sont jamais visibles depuis une autre entreprise.

---

## Sommaire

- [Prérequis](#prérequis)
- [Démarrage rapide (H2 et PostgreSQL)](#démarrage-rapide-h2-et-postgresql)
- [Déploiement conteneurisé (Docker Compose & Caddy)](#déploiement-conteneurisé-docker-compose--caddy)
- [Comptes de démonstration et sauvegarde](#comptes-de-démonstration-et-sauvegarde)
- [API REST v1 et Bruno](#api-rest-v1-et-bruno)
- [Architecture MVC, API REST et WebSocket](#architecture-mvc-api-rest-et-websocket)
- [Modèle de données et matrice des permissions](#modèle-de-données-et-matrice-des-permissions)
- [Guide d'utilisation par module](#guide-dutilisation-par-module)
- [Tests automatisés et intégration continue](#tests-automatisés-et-intégration-continue)

---

## Prérequis

- **Java** : JDK 17 ou supérieur (compatible OpenJDK 17 / 21)
- **Node.js** : `>= 22.12.0` (ex. `v22.19.0` via `.nvmrc`) et **npm** `>= 10`
- **Docker & Docker Compose** *(optionnel en local H2, requis pour PostgreSQL et le déploiement)*

---

## Démarrage rapide (H2 et PostgreSQL)

### 1. Mode local standard (profil `h2` sur fichier — recommandé pour le cours et la démo)

```bash
# Compiler le bundle React/Tailwind dans src/main/resources/static/ui (si modifié)
cd frontend
npm ci
npm run build
cd ..

# Démarrer Spring Boot avec persistance H2 sur fichier (./data/projetdb.mv.db)
./mvnw spring-boot:run -Dspring-boot.run.profiles=h2
```

- L'application écoute sur **http://localhost:8080/** (accueil Thymeleaf `/`, connexion `/login`, inscription `/register`, espace de travail `/dashboard`).
- Au premier démarrage, deux entreprises de démonstration sont chargées automatiquement (**Atelier Nova** et **Horizon Logistique**). Pour démarrer sans données de démo : `APP_DEMO_ENABLED=false ./mvnw spring-boot:run -Dspring-boot.run.profiles=h2`.

### 2. Mode développement frontend avec rechargement à chaud (Vite HMR)

```bash
# Terminal 1 : serveur Vite (:5173)
cd frontend
npm run dev

# Terminal 2 : Spring Boot (:8080) branché sur le serveur Vite pour les îlots React
./mvnw spring-boot:run -Dspring-boot.run.arguments="--app.frontend.dev-server-url=http://localhost:5173"
```

- **http://localhost:8080/dashboard** sert le socle Thymeleaf connecté au backend réel avec HMR React.
- **http://localhost:5173/** ouvre l'aperçu Vite autonome sur données simulées (`frontend/src/data/api-preview.ts`).

### 3. Profil `postgres` local

```bash
docker compose -f docker-compose.postgres.yml up -d postgres
POSTGRES_URL=jdbc:postgresql://localhost:5433/projetj2e \
POSTGRES_USER=projetj2e POSTGRES_PASSWORD=projetj2e \
./mvnw spring-boot:run -Dspring-boot.run.profiles=postgres
```

Les migrations SQL versionnées par Flyway se trouvent dans `src/main/resources/db/migration` (`V1` à `V5`).

---

## Déploiement conteneurisé (Docker Compose & Caddy)

```bash
cp .env.example .env
# Définir un POSTGRES_PASSWORD robuste et, en production, PUBLIC_DOMAIN=demo.exemple.fr
docker compose -f docker-compose.postgres.yml up -d --build
```

- **Point d'entrée commun (`T44` / `T45`)** : Caddy publie l'application en HTTPS (`https://localhost` ou `https://$PUBLIC_DOMAIN`) et relaie vers `app:8080` les pages Thymeleaf (`/`, `/login`, `/register`, `/dashboard`), les assets compilés `/ui/*`, l'API JSON `/api/*` (et `/api/v1/*`) ainsi que le WebSocket `/ws/chat`. Spring Boot accepte les en-têtes `Forwarded` du proxy.
- **Ports configurables** : si les ports hôtes `80` ou `443` sont déjà occupés sur la machine, les redéfinir avec `HTTP_PORT`, `HTTPS_PORT` et `HTTPS_UDP_PORT` dans `.env`.
- **Persistance & sécurité** : le mot de passe PostgreSQL est monté en secret Docker (`/run/secrets/postgres_password`), et les données survivent aux redémarrages via les volumes `projetj2e_postgres` et `projetj2e_storage`.
- Détails complets : [docs/T45_DEPLOIEMENT_FRONTEND.md](docs/T45_DEPLOIEMENT_FRONTEND.md).

---

## Comptes de démonstration et sauvegarde

Avec le profil `h2`, le mot de passe commun des comptes salariés de démonstration est **`Demo2026!`** :

| Entreprise (code) | Compte | Rôle | Accès départements |
|---|---|---|---|
| **Atelier Nova** (`NOVA`) | `camille.laurent@nova.example` | Administratrice | Accès complet (Finance, Communication, RH) |
| **Atelier Nova** (`NOVA`) | `lea.martin@nova.example` | Membre | Finance (`L=2`), Communication (`L=1`), RH (`L=1`) |
| **Atelier Nova** (`NOVA`) | `hugo.bernard@nova.example` | Membre | Finance (`L=1`), contributeur sur `budget-previsionnel.csv` |
| **Atelier Nova** (`NOVA`) | `ines.petit@nova.example` | Membre | Finance (`L=0`), Communication (`L=0`) |
| **Atelier Nova** (`NOVA`) | `tom.garcia@nova.example` | En attente (`PENDING`) | Connexion refusée tant que non approuvé |
| **Horizon Logistique** (`HORIZON`) | `nadia.roux@horizon.example` | Administratrice | Accès complet (Exploitation) |
| **Horizon Logistique** (`HORIZON`) | `paul.moreau@horizon.example` | Membre | Exploitation (`L=1`) |
| **Horizon Logistique** (`HORIZON`) | `sarah.lambert@horizon.example` | Membre | Exploitation (`L=0`) |

- **Console plateforme** (`/adminLogin`) : `admin` / `admin123` (création et suppression d'entreprises, gestion globale).
- **Sauvegarde et restauration conjointes base + stockage** (`scripts/sauvegarde.sh`, `scripts/restauration.sh`) et scénario de démonstration pas à pas : [docs/T46_DONNEES_ET_SAUVEGARDE.md](docs/T46_DONNEES_ET_SAUVEGARDE.md).

---

## API REST v1 et Bruno

Toutes les routes REST répondent aussi en `/api/v1/...` (`ApiVersionAliasFilter`), avec les mêmes règles que `/api/...` (session, jeton CSRF pour les écritures, droits). Le frontend React reste sur `/api`.

La collection [Bruno](https://www.usebruno.com) du dossier `bruno/` démontre le CRUD REST complet des dossiers et des fichiers avec les comptes de démonstration :

1. Démarrer l'application (`./mvnw spring-boot:run -Dspring-boot.run.profiles=h2`) ;
2. Dans Bruno : *Open Collection*, choisir le dossier `bruno/`, puis l'environnement `local` ;
3. Lancer la collection (*Run*) : connexion (session et jeton CSRF récupérés automatiquement), création, lecture, listage, renommage et suppression de dossier ; import, lecture, enregistrement (avec contrôle de version et conflit `409`), renommage et suppression de fichier ; recherche, activité et refus sans jeton CSRF.

En ligne de commande : `npx @usebruno/cli run --env local -r` depuis `bruno/`.

---

## Architecture MVC, API REST et WebSocket

- **Pages et fragments Thymeleaf (`@Controller`)** :
  - `GET /` (`index.html`), `GET/POST /register` (`register.html` avec `RegisterDTO`), `GET/POST /login` (`login.html` avec `LoginDTO`), `POST /logout` et `GET /dashboard` (`dashboard.html`) partagent les fragments `fragments/{head,header,nav,messages,footer,ui}.html`.
  - Formulaires protégés par jeton **CSRF**, mots de passe hachés via **BCrypt** (`PasswordEncoder`), rotation d'identifiant de session à la connexion et stockage d'un `PublicUser` sans secret en session.
- **API JSON (`/api/**`, `@RestController`)** : décrite dans [openapi.yaml](./openapi.yaml), consommée par `frontend/src/lib/api.ts` avec la même session HTTP et le jeton CSRF. Une perte ou révocation de session redirige vers `/login?expired=true`.
- **Temps réel (`/ws/chat`)** : WebSocket natif authentifié par session HTTP (`ChatHandshakeInterceptor`), limité aux deux participants actifs de la même entreprise (protocole détaillé dans [docs/T34_CHAT_TEMPS_REEL.md](docs/T34_CHAT_TEMPS_REEL.md)).

---

## Modèle de données et matrice des permissions

![Diagramme de classes](./graphs/diagramClass.jpg)

### Relations JPA vérifiées
- **`@OneToOne`** : `User` ↔ `UserProfile` (créé automatiquement à l'inscription) ; `Department` ↔ `Folder` racine.
- **`@OneToMany`** : `Folder` → `Node` (`children`, suppression en cascade du sous-arbre) ; `Company` / `Department` → `Membership`.
- **`@ManyToMany`** : `Node` ↔ `User` (`contributors`).

### Matrice des droits (`PermissionService`)
Pour un élément de seuil maximal autorisé **`M`** dans un département où le membre possède le niveau **`L`** :

Le niveau **0 est réservé à l'administrateur de l'entreprise**. Les membres approuvés reçoivent uniquement un niveau entier **>= 1**. Plus le niveau est petit, plus l'utilisateur est privilégié : `L < M` voit davantage que `L = M`, et `L > M` n'a pas accès.

| Situation | Voir / télécharger | Modifier | Supprimer | Gérer seuil & contributeurs |
|---|:---:|:---:|:---:|:---:|
| Compte externe, inactif, non connecté ou sans adhésion | Non | Non | Non | Non |
| Membre avec `L > M` (même propriétaire ou contributeur) | Non (`404`) | Non | Non | Non |
| Membre simple avec `L = M` | Oui | Non | Non | Non |
| Contributeur explicite avec `L = M` | Oui | Oui | Non | Non |
| Propriétaire avec `L = M` | Oui | Oui | Oui | Oui |
| Membre avec `L < M` | Oui | Oui | Oui | Oui |
| Administrateur de l'entreprise (`COMPANY_ADMIN`) | Oui | Oui | Oui | Oui |

Un enfant ne peut jamais avoir un seuil `M` inférieur à celui de son dossier parent, et un déplacement créant un cycle ou violant les seuils est refusé.

---

## Guide d'utilisation par module

Sur `/dashboard`, la barre latérale rétractable donne accès aux 5 modules métier (`?tab=...`) :

1. **Documents (`files`)** : navigation par départements et fil d'Ariane, recherche filtrée par type/département, favoris personnels, import avec progression (limite 20 Mo), aperçu texte/image/PDF, édition texte avec détection de conflit optimiste (`409` conservant le brouillon), remplacement binaire, déplacement, suppression et dialogue de **partage** (seuil `M` et contributeurs éligibles sur fichiers et sous-dossiers).
2. **Annuaire (`directory`)** : modification de son profil (prénom, nom, biographie, avatar) et de son mot de passe, recherche paginée des collègues actifs de l'entreprise, tiroir de profil public et lancement direct d'une conversation privée.
3. **Chat privé (`chat`)** : messagerie instantanée à deux par WebSocket, compteur de non-lus, reprise automatique sans doublon après coupure réseau et renvoi idempotent en cas d'échec.
4. **Activité (`activity`)** : fil paginé des opérations récentes sur les documents, permissions et comptes (filtré selon les droits courants du lecteur, sans contenu de chat ni secret), complété par l'historique par élément dans les détails d'un document.
5. **Administration (`admin`, réservé `COMPANY_ADMIN`)** : approbation ou refus des inscriptions en attente, désactivation/réactivation de comptes, création de départements (avec dossier racine automatique) et gestion des niveaux d'accès `L`.

---

## Tests automatisés et intégration continue

Le [scénario de démonstration T48](docs/T48_DEMONSTRATION.md) décrit les parcours à présenter et la recette derrière Caddy.

```bash
# 1. Tests unitaires et d'intégration Backend (H2 + PostgreSQL en CI)
./mvnw test

# 2. Pipeline qualité Frontend (Node >= 22.12, ESLint, TypeScript, Vitest + couverture, build Vite + check:bundle)
cd frontend
npm run ci

# 3. Tests navigateur de bout en bout Playwright (démarre automatiquement Spring Boot + H2 sur 127.0.0.1:8687)
cd frontend
npx playwright install --only-shell chromium
npm run test:e2e
```

Références complémentaires :
- Charte graphique **Ardoise & Cobalt / Capitalio** : [docs/CHARTE_GRAPHIQUE.md](docs/CHARTE_GRAPHIQUE.md)
- Couverture backend documents & chat (`T41`) : [docs/T41_TESTS_DOCUMENTS_CHAT.md](docs/T41_TESTS_DOCUMENTS_CHAT.md)
- Checklist complète de recette et livraison (`T47`) : [docs/T47_RECETTE_ET_LIVRAISON.md](docs/T47_RECETTE_ET_LIVRAISON.md)
