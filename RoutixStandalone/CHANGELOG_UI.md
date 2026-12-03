# CHANGELOG UI — Refonte Routix

## État de livraison
Branche de travail indépendante, créée depuis `master` (8e0dd42990c4f281294d84d45b16ce618a01e2ee).
**Livraison partielle, non validée sur Android. Ne pas fusionner avant les tests.**

## Décisions
- Direction « Glacier / Graphite » : bleu froid, ardoise, surfaces claires et noir AMOLED ; accent configurable.
- Conserver les interfaces Java/AppCompat pour cette première étape : l'application n'utilise actuellement ni Compose ni Kotlin comme langage d'UI. Migrer entièrement sans build de référence risquerait de casser la liaison au service de localisation et les moteurs cartographiques.
- Garder le service TrackingService, les fichiers GPX, les dossiers, les algorithmes de guidage et les fournisseurs existants. Pas de migration destructrice des préférences.
- Utiliser des animations finies et respecter la désactivation système ; éviter les animations de caméra lorsque la vue n'est pas reprise.
- Aucun changement sur master, ni publication.

## Réalisé
- Autorisations : écran restructuré, nouveau symbole dessiné, vrai bouton accessible, retour tactile, transition initiale, protection contre un double lancement.
- Thème : palette centralisée, mode système / clair / sombre / AMOLED, accent personnalisé et coins arrondis ; les réglages existants restent dans SharedPreferences.
- Carte et guidage : commande CAP/NORD explicite, suivi par défaut configurable, maintien du cap GPS en mode nord, instructions multilignes, distance multilignes, caméra sans animation lorsque les animations sont désactivées, barre supérieure masquée hors carte. Le choix explicite de fond sombre est indépendant du thème d'interface.
- Tournées : tri alphabétique ou récent, filtre favoris, suppression d'un bouton de départ redondant, état de recherche vide.
- Paramètres : catégories, recherche textuelle, accent hexadécimal et palette, réinitialisation de l'apparence, densité compacte, vibrations, accès cartes hors ligne.
- Fin de tournée : calcul et affichage de la vitesse moyenne à partir de la distance parcourue et du temps écoulé.
- Composants communs : retour visuel ripple, police medium, suppression des sous-titres vides, ajustements de tailles tactiles.

## Vérification de la mission (relecture statique)
| Exigence | État |
| --- | --- |
| Refonte intégrale sans réutilisation de la navigation/composants | Partiel : plusieurs écrans et composants ont changé, le socle historique reste |
| Design centralisé, clair/sombre/AMOLED/auto | Partiel : palette et rayons centralisés ; dimensions et styles historiques encore présents |
| Verre, flou, dégradés, packs d'icônes, typographie configurable | Non réalisé |
| Animations écran, listes, micro-interactions et réduction des animations | Partiel : transitions et animations existantes conservées, caméra conditionnée ; aucun benchmark FPS |
| Carte plein écran, suivi, guidage lisible | Partiel : commandes et instructions améliorées ; suivi à vérifier en mouvement et hors ligne |
| Dossiers, tri et filtres | Partiel : fonctions de dossiers existantes conservées, tri et favoris ajoutés ; glisser-déposer, icône et couleur par dossier non réalisés |
| Détail et fin de tournée | Partiel : récapitulatif enrichi, détail historique conservé ; arrêts et animation statistique non réalisés |
| Recherche et aperçu des réglages, reset par section | Partiel : recherche et reset apparence ; autres resets et aperçu dédié non réalisés |
| Personnalisation exhaustive carte/guidage/voix/batterie/données | Partiel : options préexistantes conservées ; options restantes non réalisées |
| DataStore et profils complets | Non réalisé : SharedPreferences conservées |
| Compose et MVVM | Non réalisé |
| Corrections des bugs longue durée et approche OSRM | Non vérifié : changements limités au rendu, au mode de suivi et à la caméra |
| Permissions refusées, rotation, veille, perte GPS, TalkBack | Non vérifié sur appareil ; améliorations ponctuelles seulement |
| Nettoyage exhaustif UI/README | Non réalisé ; texte superflu supprimé localement |
| Commits par étape | Réalisé |
| Build, tests et APK | Non vérifiés à la rédaction ; ouvrir une PR de travail pour CI |

## Validation requise
Le terminal de cette session ne peut pas résoudre github.com et ne possède pas le SDK Android. Aucun build local n'a été exécuté. Le dépôt documente JDK 17, SDK 36 et Gradle 8.13 ; le workflow de PR existant exécute :
```sh
cd RoutixStandalone
gradle :app:testDebugUnitTest :app:assembleDebug --stacktrace
```
Vérifier sur téléphone : taille de texte élevée, paysage, refus et révocation GPS, mode système et changement en direct, cap/nord à l'arrêt et en déplacement, perte et retour réseau, carte hors ligne, reprise d'une tournée après rotation/veille, session de guidage de plus de 30 minutes, batterie et TalkBack.
