# T48 — Démonstration Lagui

## Préparation

Utiliser une instance réservée à la recette avec les [données et comptes de T46](T46_DONNEES_ET_SAUVEGARDE.md). Prévoir deux sessions de navigateur pour Léa et Hugo, puis une session distincte pour Inès et Nadia. Le scénario prend environ huit minutes.

## Scénario de présentation

| Durée | Compte | Action | Résultat attendu |
|---|---|---|---|
| 1 min | Visiteur puis Inès | Ouvrir l'accueil, accéder au tableau de bord et se connecter. Dans **Documents**, ouvrir Finance puis rechercher `budget-previsionnel.csv`. | Le visiteur est redirigé vers la connexion. Inès voit Factures et `lisez-moi.txt`. Budget 2026 et Confidentiel restent masqués et la recherche du budget est vide. |
| 1 min | Hugo | Ouvrir Finance, Budget 2026 et `budget-previsionnel.csv`. | Hugo peut modifier le fichier grâce à une permission contributeur `EDIT`, sans changer son niveau d'accès. Les actions de suppression et de partage restent masquées. |
| 2 min | Léa | Importer un fichier texte de recette dans Finance. Le retrouver par son nom, l'ouvrir, l'ajouter aux favoris, recharger puis retirer le favori. | Le contenu apparaît dans l'aperçu. Le favori persiste après rechargement et disparaît de la liste au retrait. |
| 2 min | Léa | Ouvrir le fichier texte de recette dans deux onglets avant de le modifier. Enregistrer dans le premier, puis dans le second. Recharger la version récente, comparer et reprendre le brouillon. | Le second enregistrement est refusé avec un conflit. Le brouillon reste disponible et peut être enregistré après comparaison. |
| 1 min | Léa et Hugo | Depuis l'annuaire de Léa, ouvrir la conversation avec Hugo et lui écrire. Chez Hugo, ouvrir le chat puis répondre. | Le badge de non-lus d'Hugo augmente, puis se remet à zéro après lecture. La réponse apparaît chez Léa en direct. |
| 1 min | Léa puis Nadia | Chez Léa, afficher l'activité et ouvrir le dossier Confidentiel. Chez Nadia, ouvrir Documents et rechercher un fichier Nova. | Léa voit les opérations autorisées et le dossier de seuil 2. Nadia ne voit que les ressources de son entreprise. |

Si le jury le demande, montrer le retour à la liste dans le chat sur mobile et la différence entre les aperçus PNG et PDF et le téléchargement d'un SVG. Les fichiers d'exemple figurent dans [l'arborescence T46](T46_DONNEES_ET_SAUVEGARDE.md).

## Recette sur le déploiement

Pour répéter localement sur PostgreSQL et Caddy, lancer depuis la racine du dépôt avec Docker Compose 2.24.4 ou supérieur. La valeur de `POSTGRES_PASSWORD` est à conserver si la même instance est redémarrée.

```bash
export POSTGRES_PASSWORD="$(openssl rand -hex 24)"
docker compose -p lagui-t48-recette \
  -f docker-compose.postgres.yml -f docker-compose.demo.yml \
  up -d --build --wait
```

Cette configuration publie le proxy uniquement sur la boucle locale et charge les données de démo sur des volumes dédiés au projet Compose. L'application est accessible sur [https://localhost:8443](https://localhost:8443). Caddy signe ce certificat avec son autorité locale.
Si le port 8443 est déjà utilisé, exécuter `export DEMO_HTTPS_PORT=8444` avant de lancer Compose et adapter l'URL de recette.

Pour lancer la recette navigateur, installer Chromium une fois puis indiquer l'origine de l'instance.

```bash
cd frontend
npm ci
npx playwright install --only-shell chromium
T48_DEMO_URL=https://localhost:8443 npx playwright test
```

Sur l'hébergement de l'équipe, utiliser une instance de recette qui contient les comptes et documents T46. Remplacer l'origine locale par l'URL HTTPS de cette instance. La recette crée des fichiers de test, modifie des seuils et envoie des messages avec les comptes fictifs.

Pour arrêter la répétition locale, revenir à la racine dans le shell où `POSTGRES_PASSWORD` a été exporté et lancer cette commande.

```bash
docker compose -p lagui-t48-recette \
  -f docker-compose.postgres.yml -f docker-compose.demo.yml down
```

## Bilan et suivi

| Environnement | Résultat |
|---|---|
| Docker Compose local, PostgreSQL 16 et Caddy HTTPS | 7 scénarios Chromium réussis le 30 novembre 2026, puis confirmés après fusion sur `dev` (`a737c4f`) sur une instance neuve. Certificat vérifié avec l'autorité locale de Caddy et 11 contenus de démo présents au contrôle du stockage initial. |
| Suite locale H2 | 11 scénarios Chromium réussis le 30 novembre 2026. |
| Hébergement public de l'équipe | URL indisponible. Recette à rejouer sur cette instance dès qu'elle est accessible. |

Après la recette hébergée, relever la date, l'origine HTTPS, le commit déployé et le résultat des sept scénarios. En cas d'échec, conserver les traces et captures de `frontend/test-results/deployed/`, consigner la correction, puis relancer la suite. Passer T48 à **Terminé** dans `work.md` après validation sur cet hébergement.
