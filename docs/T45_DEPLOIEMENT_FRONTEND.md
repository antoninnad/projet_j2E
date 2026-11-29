# T45 — Déploiement frontend et point d'entrée unifié

## 1. Architecture de service en production / démonstration

L'application Lagui est servie sur **une seule origine publique** (`http://localhost:8080` en direct ou `https://$PUBLIC_DOMAIN` derrière le reverse-proxy Caddy de `docker-compose.postgres.yml`), sans serveur Node séparé à l'exécution et sans routage SPA catch-all susceptible de masquer Spring MVC :

```text
Navigateur ──► Caddy (:80 / :443, TLS automatique + zstd/gzip)
                 └─► reverse_proxy app:8080 (Spring Boot + Tomcat embarqué)
                       ├─ GET /, /login, /register, /dashboard   ──► @Controller Thymeleaf (HTML serveur + fragments + CSRF)
                       ├─ GET /adminLogin, /admin/**             ──► @Controller Thymeleaf administration plateforme
                       ├─ GET /ui/app.js, /ui/app.css, /ui/*.svg ──► Assets statiques Vite compilés dans le JAR
                       ├─ /api/**                                ──► @RestController JSON (même session JSESSIONID + X-XSRF-TOKEN)
                       └─ /ws/chat                               ──► WebSocket natif authentifié (même origine + en-têtes Forwarded)
```

## 2. Chaîne de compilation multi-étapes (`Dockerfile`)

Le `Dockerfile` assemble le frontend et le backend de façon reproductible :

1. **Étape `frontend` (`node:22.19.0-alpine`)** :
   - Vérifie la version de Node (`npm run check:node` via `.nvmrc`).
   - Installe les dépendances exactes avec `npm ci`.
   - Copie `src/main/resources/templates` **avant** `npm run build` afin que la directive `@source "../../src/main/resources/templates";` de `frontend/src/styles.css` génère dans `/ui/app.css` toutes les classes Tailwind v4 utilisées aussi bien par les templates Thymeleaf que par les îlots React.
   - Exécute `npm run check:bundle` (`frontend/scripts/verify-bundle.mjs`) pour échouer immédiatement si `app.js`, `app.css`, `favicon.svg` ou les utilitaires CSS Thymeleaf manquent.
2. **Étape `backend` (`maven:3.9.11-eclipse-temurin-17`)** :
   - Injecte `/app/src/main/resources/static/ui` dans `src/main/resources/static/ui` avant `./mvnw -B -DskipTests package`.
   - Produit un JAR autonome embarquant les templates Thymeleaf et le bundle React compilé (`app.frontend.dev-server-url=` vide par défaut dans `application.properties`).
3. **Étape d'exécution (`eclipse-temurin:17-jre` + `Caddyfile`)** :
   - Exécute l'application sous l'utilisateur non-privilégié `appuser` avec stockage isolé sur le volume `projetj2e_storage`.
   - `server.forward-headers-strategy=framework` permet à Spring Boot (sessions sécurisées, redirections MVC et vérification d'origine WebSocket `/ws/chat`) de reconnaître le schéma HTTPS et le domaine public transmis par Caddy.

## 3. Lancement et vérification du déploiement

```bash
# 1. Préparer la configuration d'environnement
cp .env.example .env
# Adapter POSTGRES_PASSWORD et PUBLIC_DOMAIN (ex. localhost en recette locale, demo.exemple.fr sur serveur)

# 2. Construire l'image complète (frontend Vite + backend Spring) et démarrer PostgreSQL + App + Caddy
docker compose -f docker-compose.postgres.yml up -d --build

# 3. Contrôles rapides du point d'entrée commun
curl -ksI https://localhost/               # 200 text/html (index.html Thymeleaf)
curl -ksI https://localhost/login          # 200 text/html (login.html Thymeleaf)
curl -ksI https://localhost/register       # 200 text/html (register.html Thymeleaf)
curl -ksI https://localhost/dashboard      # 302 Location: .../login?required=true
curl -ksI https://localhost/ui/app.css     # 200 text/css
curl -ksI https://localhost/ui/app.js      # 200 text/javascript
curl -ksI https://localhost/api/activity   # 403 application/json (sans session)
```

Ces garanties de routage et de service des assets sont également vérifiées automatiquement à chaque exécution de `npm run test:e2e` dans `frontend/e2e/f1-parcours.spec.ts` et dans `.github/workflows/frontend-ci.yml`.
