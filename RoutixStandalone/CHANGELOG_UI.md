# CHANGELOG UI — Refonte Routix

## État de livraison
Branche de travail indépendante, créée depuis `master` (8e0dd42990c4f281294d84d45b16ce618a01e2ee).
**Livraison partielle. Deux builds intermédiaires validés par CI ; les derniers commits nécessitent une nouvelle validation. Pas de test sur téléphone.**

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
| Dossiers, tri et filtres | Implémentés : tri, favoris, glisser-déposer local, couleur et icône ; interaction physique à valider |
| Détail et fin de tournée | Partiel : récapitulatif enrichi, détail historique conservé ; arrêts et animation statistique non réalisés |
| Recherche et aperçu des réglages, reset par section | Partiel : recherche et resets par section, aperçu via application en direct ; pas de panneau d'aperçu dédié |
| Personnalisation exhaustive carte/guidage/voix/batterie/données | Partiel : options préexistantes conservées ; options restantes non réalisées |
| DataStore et profils complets | Partiel : profils nommés, duplication, renommage, application et suppression ; liste de préférences autorisées ; SharedPreferences conservées, pas de DataStore |
| Compose et MVVM | Non réalisé |
| Corrections des bugs longue durée et approche OSRM | Non vérifié : changements limités au rendu, au mode de suivi et à la caméra |
| Permissions refusées, rotation, veille, perte GPS, TalkBack | Non vérifié sur appareil ; améliorations ponctuelles seulement |
| Nettoyage exhaustif UI/README | Non réalisé ; texte superflu supprimé localement |
| Commits par étape | Réalisé |
| Build, tests et APK | Deux builds intermédiaires réussis ; derniers changements à valider. Vérifications de dépendances GitHub bloquées par HTTP 403. |

## Validation requise
Le terminal de cette session ne peut pas résoudre github.com et ne possède pas le SDK Android. Aucun build local n'a été exécuté. Le dépôt documente JDK 17, SDK 36 et Gradle 8.13 ; le workflow de PR existant exécute :
```sh
cd RoutixStandalone
gradle :app:testDebugUnitTest :app:assembleDebug --stacktrace
```
Vérifier sur téléphone : taille de texte élevée, paysage, refus et révocation GPS, mode système et changement en direct, cap/nord à l'arrêt et en déplacement, perte et retour réseau, carte hors ligne, reprise d'une tournée après rotation/veille, session de guidage de plus de 30 minutes, batterie et TalkBack.

## Deuxième étape — 3 décembre 2026

### Corrections de la CI et couverture des tests
- Le premier échec provenait de deux tests sur 93 : `ChromeLayoutTest` et `ThemeAccessibilityTest`. Les assertions de l'ancienne interface ont été remplacées par les invariants actuels (barre GPS sur la carte seulement, marges du système et du dock, quatre modes de thème, accent personnalisé et contraste). Les tests n'ont pas été désactivés.
- Correction du contraste de l'accent noir sur fond sombre.
- Deux builds intermédiaires ont réussi : [47138905776](https://github.com/1337Detailing/Routix/actions/runs/47138905776) (dossiers et tests) et [47139075852](https://github.com/1337Detailing/Routix/actions/runs/47139075852) (typographie et arrondi).
- D'autres exécutions ont été interrompues par Maven Central HTTP 429 et par le téléchargement des artefacts Android de Robolectric. Le workflow annule les builds de PR remplacés, met en cache les artefacts Robolectric et réessaie uniquement les erreurs réseau identifiées. Les véritables assertions et erreurs Java restent bloquantes. Les rapports de tests sont également conservés.
- Le contrôle indépendant Dependency Review échoue avec HTTP 403. Il n'a pas été désactivé ; les paramètres/permissions GitHub du dépôt restent à vérifier.

### Développement
- Dossiers : choix de six couleurs et cinq symboles, drag-and-drop local d'une tournée vers un dossier ou la racine, conservation du style et de l'état ouvert après renommage. Test de persistance ajouté.
- Apparence : trois niveaux d'arrondi, quatre tailles de texte, quatre familles de polices, espacement compact ; mise à jour sans redémarrage du processus pour les écrans reconstruits. Contraste renforcé sur la navigation active.
- Carte : largeur de trace en ligne et hors ligne, taille du marqueur en ligne, zoom fixe ou adaptatif, perspective pendant le guidage en ligne, cadence de rafraîchissement. Les callbacks de changement de style obsolètes sont ignorés et la transition caméra est annulée en pause.
- Guidage : réglage de la taille des instructions et visibilité du compteur de vitesse. Recentrage hors ligne tenant compte de la désactivation des animations.
- Réinitialisation par section (apparence, carte, guidage, voix/sons, batterie et animations/GPS) ; aucune suppression des tournées, dossiers ou historiques.
- Profils : créer, appliquer, mettre à jour, dupliquer, renommer, supprimer. Seules les préférences autorisées sont copiées ; les permissions, données GPS, fichiers GPX et métadonnées de dossiers ne font pas partie des profils. Deux nouveaux tests vérifient l'isolation des données et la restauration des valeurs.
- Les profils utilisent encore SharedPreferences, et non DataStore. La langue n'est pas incluse dans les profils pour ne pas imposer de recréation de l'activité. Certaines préférences du service GPS ne prennent effet qu'au prochain cycle prévu par le service.
- Pas de fusion sur master.

### Limites restantes
Compose/MVVM, DataStore, nouvelle architecture de navigation, Material You dynamique, packs d'icônes, flou/verre, fournisseurs de cartes supplémentaires, widgets déplaçables, unités, voix avancée, export/import complet, fréquence GPS et mesures en conduite restent à développer ou à vérifier. Les bugs de guidage après 20 minutes et de tracé d'approche ne sont pas déclarés résolus. Tester la rotation, les grands caractères, les interactions drag-and-drop et le guidage physique avant publication.

## Signal 2.3 — refonte visuelle de troisième étape
Le build de phase 2 (bb2cf07) a effectivement réussi, mais il réutilisait trop de dispositions et la mise à jour intégrée ne suit que master. Signal est une nouvelle direction visuelle : papier chaud, carbone, vert citron, typographie forte, pictogrammes géométriques. Le nom de version debug est 2.3.0-signal-debug pour permettre de distinguer clairement cette version.
- Nouvelle barre de carte avec marque Routix, indicateur GPS et compteur vertical ; commandes de carte et panneau de départ ; guidage et menu d'actions de terrain.
- Navigation basse pleine largeur, sélection contrastée et nouveaux pictogrammes.
- Session : grande mesure de distance, données en direct, actions et pause. Références de vues libérées hors écran.
- Bibliothèque compacte à vignettes latérales, recherche, filtres, dossiers et accès aux détails ; détail du parcours et historique entièrement recomposés.
- Réglages : index de catégories, navigation interne, recherche globale, interrupteurs natifs, aperçu actif et option Material You sur Android 12 et supérieur ; profils préexistants conservés.
- Aperçus GPX : projection calculée à la taille du widget, grille, segments non reliés lors de coupures GPS, points échantillonnés et trajet dessiné sans rebalayer tout le fichier à chaque frame.
- Écran autorisations : illustration originale de trajet, identité Signal, contrôle du retour tactile.
- Tests visuels étendus à quatre thèmes et test d'interaction des catégories.
Les données, les identifiants de paquet debug et stable, la signature de debug, le moteur GPS et le stockage sont conservés. Toujours Java/AppCompat : une migration Compose/DataStore complète reste un chantier distinct ; le problème longue durée et la route d'approche doivent encore être reproduits sur téléphone. Aucun push master ni déploiement Play.

Contrôle visuel : premier build Signal réussi ([47183106518](https://github.com/1337Detailing/Routix/actions/runs/47183106518)). Les captures ont révélé un décalage d'alignement des boutons et des pictogrammes dans les rangées horizontales. Correction de l'alignement sur ligne de base et centrage explicite des pictogrammes. Captures de thème en locale française.

Identité installée : nouvel emblème de parcours vectoriel, couleurs de démarrage et notification cohérentes. Le paquet debug (com.routix.app.debug) s'affiche désormais comme « Routix Signal », pour éviter de confondre la préversion et l'application stable. La mise à jour intégrée continue à cibler master ; installer manuellement l'APK de cette PR. L'application stable n'est pas remplacée par cet APK.

Dernières finitions : panneau de guidage horizontal en paysage, progression toujours visible, écran de fin Signal avec mesure principale et séparation entre repères existants et ajoutés. Le guidage refuse de démarrer sur une session déjà active ; en cas d'échec OSRM, la distance à vol d'oiseau est explicitement distinguée et aucune ligne droite n'est présentée comme une route praticable. Capture des autorisations sans animation en test. Ces modifications doivent encore être validées sur appareil.
