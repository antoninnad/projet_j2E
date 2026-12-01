# Inversion des niveaux d'accès

## Convention

- `0` est réservé exclusivement à l'administrateur de l'entreprise.
- Les membres approuvés doivent recevoir un niveau entier `>= 1`.
- Plus le niveau `L` est petit, plus les droits du membre sont élevés.
- Un élément accessible est limité par le seuil `M` : le membre est autorisé lorsque `L <= M`.

Exemples :

| Niveau membre `L` | Seuil élément `M` | Résultat |
|---|---|---|
| 1 | 1 | Consultation |
| 1 | 3 | Consultation avec droits étendus |
| 2 | 1 | Accès refusé |
| 3 | 2 | Accès refusé |

Le propriétaire et les contributeurs conservent leurs droits spécifiques uniquement si le seuil est atteint.

## Règles applicatives

- `DepartmentService` et `PlatformAdministrationService` refusent désormais l'affectation du niveau `0` à un membre.
- `PermissionService` applique `L <= M`.
- Le niveau inférieur au seuil permet les opérations de modification, suppression ou gestion selon le rôle sur l'élément.
- `SharingService` refuse à un membre de définir un seuil inférieur à son propre niveau.
- Les contributeurs peuvent être ajoutés avec `VIEW` ou `EDIT`, indépendamment de `L <= M`.
- Les enfants d'un dossier ne peuvent pas avoir un seuil supérieur à celui du parent.

## Persistance

La migration `V6__invert_access_level_hierarchy.sql` inverse les anciennes valeurs pour chaque département :

- ancien niveau le plus élevé → nouveau niveau `1`
- anciens niveaux intermédiaires → valeurs décroissantes selon le rang
- ancien niveau le plus faible → nouveau niveau maximal du département

Les seuils `M` des nœuds sont inversés de la même manière dans leur département.

La migration utilise des sous-requêtes agrégées par département afin de rester compatible avec H2 et PostgreSQL.

## Interface et données de démonstration

- Les formulaires React exigent maintenant `>= 1`.
- Le sélecteur de déplacement utilise la nouvelle cohérence parent/enfant.
- Les données de démonstration utilisent les niveaux `1`, `2` et `3`, avec `1` comme niveau membre le plus élevé.
- La documentation, OpenAPI, les tests ciblés et les vues Thymeleaf doivent afficher cette convention.
