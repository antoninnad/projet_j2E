# Permissions individuelles des contributeurs

## Modifications réalisées

- Nouveau rôle documentaire `ContributorPermission` : `VIEW` ou `EDIT`.
- La relation `@ManyToMany` `Node ↔ User` est conservée.
- Une table `node_contributor_permissions` porte la permission exacte pour chaque paire nœud/utilisateur.
- Migration `V7__node_contributor_permissions.sql` :
  - crée la table ;
  - initialise les anciens contributeurs en `EDIT`.
- `PermissionService` applique maintenant les exceptions individuelles :
  - `VIEW` donne la consultation/téléchargement même si `L > M` ;
  - `EDIT` donne aussi la modification ;
  - le niveau `L` du membre n'est pas modifié ;
  - suppression et gestion du partage restent réservées au propriétaire ou aux droits hiérarchiques existants.
- Exploration, recherche, favoris, activité et récupération récente incluent les nœuds explicitement partagés.
- L'API `POST /api/nodes/{nodeId}/contributors` accepte `{ "userId": ..., "permission": "VIEW|EDIT" }`.
- Le panneau React permet de choisir « Vue uniquement » ou « Vue + modification » et affiche la permission.

## Comportement

Une permission documentaire est une exception locale à un document. Elle ne révèle aucun autre document ni ne change l'adhésion ou le niveau du membre dans le département.

Exemple :

- membre niveau `L = 3` ;
- document seuil `M = 1` ;
- ajout `VIEW` : le membre peut voir ce document uniquement ;
- ajout `EDIT` : le membre peut voir et modifier ce document uniquement ;
- retrait du contributeur : les droits individuels disparaissent immédiatement.

## Vérification

- Tests ciblés backend : `PermissionServiceTest`, `SharingServiceTest`.
- Type-check TypeScript réussi.
- Tests frontend ciblés du panneau de partage réussis.

## Correctif affichage des enfants

- Les requêtes `findVisibleChildren` distinguent maintenant explicitement l'administrateur d'entreprise du membre.
- L'administrateur reçoit tous les enfants du dossier, quel que soit leur seuil `M`.
- Les membres restent filtrés par `L <= M` ou par une permission documentaire directe.
- Test ciblé ajouté : `ExplorationServiceTest#companyAdminSeesEveryChildRegardlessOfThreshold`.

## Correctif réel des fichiers importés

La liste des enfants ne doit pas utiliser une requête paginée polymorphique sur `Node` avec les sous-types `Folder`/`File` dans Hibernate 7 : elle provoquait une erreur interne lors du chargement des dossiers.

`ExplorationService.listChildren` charge maintenant séparément :

- les dossiers via `FolderRepository.findByParent(...)` ;
- les fichiers via `FileRepository.findByParent(...)`.

Les deux listes sont ensuite filtrées, triées (dossiers avant fichiers), puis paginées en mémoire.

Validation live avec H2 :

- `GET /api/folders/39/children?page=0&size=100` retourne HTTP 200 ;
- les dossiers Budget, Confidentiel et Factures sont présents ;
- les fichiers importés sous Finance sont présents ;
- les migrations restent à la version 7.
