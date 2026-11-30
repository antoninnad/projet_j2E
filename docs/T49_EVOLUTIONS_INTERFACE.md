# T49 — Backlog des évolutions d'interface

Évolutions P2 à planifier après la [démonstration T48](T48_DEMONSTRATION.md). Le chiffrage reprend la [contribution de F1 dans T47](T47_RECETTE_ET_LIVRAISON.md#3-contribution-f1-au-backlog-et-chiffrage-des-évolutions-dinterface-pour-t49-avec-f2). Les estimations incluent l'interface, le branchement aux API et les tests frontend. Les services, les migrations et le stockage seront chiffrés avec l'équipe backend.

| Ordre proposé | Évolution | Estimation frontend |
|---|---|---:|
| 1 | Historique des versions | 2,5 j/p |
| 2 | Corbeille documentaire | 2 j/p |
| 3 | Conversations de groupe | 3 j/p |
| 4 | Notifications | 2 j/p |
| 5 | Coédition simultanée | 5 j/p |
| | **Total** | **14,5 j/p** |

L'historique fournit des points de restauration avant la coédition. Les groupes précèdent les notifications de mention. Chaque évolution reprend les états de chargement, d'erreur et de liste vide, avec des actions accessibles sur mobile et au clavier.

## 1. Historique des versions

Ajouter un onglet **Versions** aux détails du fichier. Afficher la date, l'auteur et la comparaison ligne par ligne avec la version courante pour les textes. Pour les fichiers binaires, afficher les métadonnées et proposer le téléchargement de la version sélectionnée.

- **À vérifier.** Après deux sauvegardes, un lecteur autorisé peut consulter l'historique. Un utilisateur autorisé à modifier peut restaurer une version, ce qui crée une nouvelle version. Si le fichier courant a changé, l'interface affiche le conflit et permet de recharger avant de réessayer.
- **Dépendance backend.** Conserver les anciens contenus, exposer les versions paginées et contrôler les droits actuels à chaque lecture ou restauration. Le compteur optimiste de T23 protège l'écriture et doit être complété par un historique persistant.

## 2. Corbeille documentaire

Ajouter une vue **Corbeille** dans Documents. Afficher le nom, l'emplacement d'origine et la date d'expiration. Prévoir une restauration et une confirmation avant purge, selon les droits retournés par le serveur.

- **À vérifier.** Un fichier supprimé disparaît de l'explorateur, de la recherche et des favoris. Le propriétaire encore autorisé ou l'administrateur de l'entreprise peut le restaurer sous 30 jours. Si l'emplacement a disparu ou que le nom est pris, le fichier reste dans la corbeille et le motif s'affiche.
- **Dépendance backend.** Conserver le contenu et l'emplacement à la suppression, contrôler les permissions à la restauration, filtrer les lectures et purger les éléments expirés avec leur contenu.

## 3. Conversations de groupe

Dans Chat, ajouter la création d'un salon nommé avec au moins trois participants actifs de la même entreprise, créateur inclus. Afficher ses membres et son compteur de non-lus dans la liste des conversations.

- **À vérifier.** Trois comptes reçoivent le même message en direct. Après une coupure, un participant récupère les messages manqués une seule fois. Un non-participant de la même entreprise et un compte externe sont exclus de l'historique et des événements.
- **Dépendance backend.** Étendre les conversations à deux de T33 et T34, avec adhésion, état de lecture par participant et contrôle des accès REST et WebSocket.

## 4. Notifications

Ajouter un bouton avec compteur dans la barre supérieure. L'ouvrir affiche les approbations, les partages et les mentions destinés au compte courant, avec un lien vers la ressource et une action de lecture.

- **À vérifier.** Après un partage, le destinataire voit le compteur évoluer, peut ouvrir le document puis retrouver son état lu après rechargement. Si l'accès est retiré, le document et son titre cessent d'être accessibles depuis la notification.
- **Dépendance backend.** Ajouter une réception et un état de lecture par utilisateur. Réutiliser les événements d'activité de T36 pour les approbations et partages lorsque le destinataire est identifiable. Les mentions nécessitent des événements issus des conversations de groupe.

## 5. Coédition simultanée

Étendre l'éditeur de texte et Markdown avec présence, curseurs et état de synchronisation. Évaluer Yjs, proposé dans T47, sur un fichier existant avant d'étendre le parcours à l'ensemble des documents texte.

- **À vérifier.** Avec deux comptes autorisés, les modifications simultanées convergent dans les deux onglets. Après coupure et reconnexion, les changements se resynchronisent sans effacer le brouillon. Une révocation des droits met l'éditeur en lecture seule ou ferme le document selon les droits restants.
- **Dépendance backend.** Autoriser chaque session de coédition par fichier et par entreprise, stocker les mises à jour et créer des versions récupérables via l'historique.
