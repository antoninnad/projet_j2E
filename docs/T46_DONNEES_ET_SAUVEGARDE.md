# T46 — Données de démonstration, sauvegarde et restauration

## 1. Données de démonstration

### Chargement

Avec le profil `h2` (celui de la démo et de la recette), les données de démo sont chargées **au démarrage**
si elles sont absentes : `app.demo.enabled=${APP_DEMO_ENABLED:true}` dans `application-h2.properties`.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=h2      # charge la démo si besoin
APP_DEMO_ENABLED=false ./mvnw spring-boot:run              # sans la démo
```

Le journal l'indique :

```
Données de démo : Atelier Nova créée, Horizon Logistique créée, 0 contenu(s) restauré(s).
Stockage vérifié : 11 fichier(s), aucun contenu manquant, aucun contenu orphelin.
```

- **Idempotent** : une entreprise de démo déjà présente (par son code) n'est jamais recréée ni modifiée.
- **Réparation** : `storage/` n'est pas versionné. Si la base contient la démo mais que les contenus manquent
  (dépôt cloné, base restaurée sans le stockage), ils sont réécrits au démarrage. `data/projetdb` peut donc être
  commitée avec la démo : sur une autre machine, les fichiers sont recréés au premier démarrage.
- **Vrais services** : tout passe par les services de l'application. Droits, versions, journal d'activité et
  chat sont donc exactement ceux d'un usage réel. Chaque entreprise est créée en une transaction (tout ou rien).
- **Jamais en production** : les comptes partagent un mot de passe connu. Le profil `postgres` (déploiement)
  ne l'active pas ; ne pas y définir `APP_DEMO_ENABLED=true`, sauf pour une démo publique jetable.

Pour **repartir d'une démo neuve** : arrêter l'application, supprimer `data/projetdb.mv.db` et `storage/`, puis
redémarrer (les migrations Flyway recréent le schéma, puis la démo est chargée). `git restore data/projetdb.mv.db`
remet la base du dépôt.

### Comptes (mot de passe commun : `Demo2026!`)

**Atelier Nova** (code `NOVA`, agence fictive)

| Compte | Rôle | Finance | Communication | Ressources humaines |
|---|---|---|---|---|
| `camille.laurent@nova.example` | Administratrice | tout | tout | tout |
| `lea.martin@nova.example` | Membre | niveau 2 | niveau 1 | niveau 1 |
| `hugo.bernard@nova.example` | Membre | niveau 1 | — | — |
| `ines.petit@nova.example` | Membre | niveau 0 | niveau 0 | — |
| `tom.garcia@nova.example` | **En attente** d'approbation | — | — | — |

**Horizon Logistique** (code `HORIZON`)

| Compte | Rôle | Exploitation |
|---|---|---|
| `nadia.roux@horizon.example` | Administratrice | tout |
| `paul.moreau@horizon.example` | Membre | niveau 1 |
| `sarah.lambert@horizon.example` | Membre | niveau 0 |

L'administrateur de plateforme reste `admin` / `admin123` (`/adminLogin`), et l'entreprise `DEMO` reste disponible
pour une inscription en direct.

### Documents (seuil M entre parenthèses)

```
Atelier Nova
├─ Finance (0)
│  ├─ Budget 2026 (1)
│  │  ├─ budget-previsionnel.csv (1)   Hugo contributeur, version 2 (enregistrée par Hugo)
│  │  └─ hypotheses.md (1)             enregistré par Léa
│  ├─ Confidentiel (2)
│  │  └─ salaires-2026.csv (2)
│  ├─ Factures (0)
│  │  └─ facture-2026-001.pdf (0)      aperçu PDF
│  └─ lisez-moi.txt (0)
├─ Communication (0)
│  ├─ Charte graphique (0)            créé par Léa
│  │  ├─ logo-nova.png (0)             aperçu image
│  │  └─ palette.svg (0)               téléchargement seul (format actif)
│  └─ plan-communication.md (0)
└─ Ressources humaines (0)
   └─ reglement-interieur.txt (1)
Horizon Logistique
└─ Exploitation (0)
   ├─ planning-livraisons.csv (0)
   └─ Procédures (1)
      └─ securite-entrepot.md (1)
```

Favoris : Léa (budget prévisionnel), Hugo (facture), Inès (lisez-moi).
Conversations : Léa ↔ Hugo (3 messages, **1 non lu** pour Hugo), Camille ↔ Inès, Nadia ↔ Paul.

### Scénario de démonstration conseillé (T48)

| Étape | Compte | À montrer |
|---|---|---|
| Niveaux d'accès | Inès, puis Hugo, puis Léa | Finance : Inès voit Factures et lisez-moi ; Hugo voit aussi Budget 2026 ; Léa voit aussi Confidentiel |
| Contributeur | Hugo | Il modifie `budget-previsionnel.csv`, mais ne peut pas le supprimer |
| Conflit de version | Léa dans deux onglets | Le second enregistrement est refusé et le brouillon est conservé |
| Aperçus | Léa | Texte, image PNG, PDF ; SVG proposé en téléchargement |
| Recherche et favoris | Inès | « budget » ne renvoie rien de Budget 2026 ; ses favoris |
| Chat temps réel | Léa et Hugo dans deux navigateurs | Message non lu, puis échange en direct |
| Activité | Camille, puis Inès | Tout pour l'administratrice ; seulement ce qui est accessible pour Inès |
| Administration | Camille | Approuver Tom ; changer le niveau d'Inès. **À vérifier avant la démo** : depuis React, ces actions dépendent des routes d'administration de B1 (T14, T17), encore incomplètes au 28 novembre |
| Isolation | Nadia | Aucune trace de l'Atelier Nova (recherche, activité, chat) |

## 2. Sauvegarde et restauration

La **base** et le **stockage** (`storage/`, ou le volume `projetj2e_storage`) se sauvegardent et se restaurent
**ensemble**, application arrêtée : un fichier enregistré en base sans son contenu est illisible, et un contenu
sans fichier est inaccessible.

### Local (H2 fichier)

```bash
# arrêter l'application, puis :
scripts/sauvegarde.sh local                         # → sauvegardes/sauvegarde-AAAAMMJJ-HHMMSS.tar.gz
scripts/restauration.sh local sauvegardes/sauvegarde-AAAAMMJJ-HHMMSS.tar.gz
```

- Les deux scripts refusent de travailler si la base est ouverte par une application en cours.
- L'archive contient `base/projetdb.mv.db`, `storage/` et un `MANIFESTE.txt` (date, nombre de fichiers,
  empreinte SHA-256 de la base, vérifiée avant de restaurer).
- La restauration met d'abord de côté la base et le stockage actuels (suffixe `.avant-restauration-…`), puis
  vérifie que chaque fichier enregistré a son contenu. Elle échoue si un contenu manque.
- Chemins par défaut `data/projetdb.mv.db` et `storage/`, modifiables avec `DB_FILE` et `STORAGE_DIR`.
- `sauvegardes/` et `*.avant-restauration-*` sont ignorés par Git.

### Déploiement docker-compose (PostgreSQL, T44)

```bash
scripts/sauvegarde.sh docker                        # pg_dump + contenu du volume de stockage
scripts/restauration.sh docker sauvegardes/sauvegarde-….tar.gz
```

- La sauvegarde arrête le service `app` le temps de `pg_dump` et de la copie du volume, puis le redémarre.
- La restauration utilise `pg_restore --clean --if-exists` et remplace le contenu du volume de stockage.
- **Non exécuté sur la machine de développement** (pas d'image PostgreSQL locale) : à vérifier une fois sur le
  serveur de démo, avec la procédure ci-dessous.

### Vérifier une restauration

1. Le script affiche `Vérification : N fichier(s) en base, 0 contenu(s) manquant(s).` (mode local).
2. Au démarrage, le journal affiche `Stockage vérifié : N fichier(s), aucun contenu manquant, aucun contenu orphelin.`
   En cas de problème : `Stockage incohérent : …` avec les identifiants des fichiers concernés.
3. Se connecter, ouvrir un document et vérifier qu'une conversation garde ses messages.

Vérifié le 28 novembre 2026 en mode local : démo chargée (11 fichiers), sauvegarde refusée application démarrée,
sauvegarde application arrêtée, suppression de la base et d'un contenu, restauration (11 fichiers, 0 manquant),
redémarrage (« Stockage vérifié »), puis stockage supprimé et réparé au démarrage (11 contenus restaurés).
