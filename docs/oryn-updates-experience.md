# Oryn — expérience de mise à jour

La feuille fournie fixe la structure : la version dans le titre, jusqu’à trois nouveautés avec une icône par ligne, une action principale, puis l’historique. Dans Oryn, cette feuille est un petit chapitre : titre sérif, encre neutre, surfaces du thème et accent réservé à la décision. Les archives restent dans la même feuille ; seul ce changement de page reçoit un fondu court, désactivé selon le réglage de mouvement Android. Le cahier des charges cite Dive Chat pour la compacité et la discrétion. [Recent](https://recent.design/) et [la publication de Dive Chat sur sa démarche produit](https://www.youtube.com/watch?v=3ol4-0a7ifk) ont été retrouvés ; le clip exact cité sur Recent n’a pas pu être identifié avec certitude. Aucune animation, image ni dépendance tierce n’est reprise.

## Source et parcours

- Oryn n’a ici qu’un canal de test. L’application interroge les [releases GitHub publiées](https://github.com/ja3kies/Oryn/releases), pas les artefacts CI. Elle trie par numéro de build, ne suit pas les URL de pagination reçues et s’arrête en erreur si elle ne peut pas vérifier l’index borné. Aucun téléchargement à partir d’une ancienne release si le fichier de la plus récente est indisponible.
- Une version disponible présente son chapitre avant de lancer le téléchargement. Un pourcentage et les octets reçus (en Mo) sont affichés, puis une étape non chiffrée vérifie le paquet et sa signature. Progression et reprise ne prétendent pas dépasser ce que le téléchargement sait : une annulation ou un redémarrage de processus nécessite un nouveau transfert, jamais un fragment présenté comme vérifié.
- Le retour de l’installateur sans relance du nouveau paquet n’est pas un succès. L’installation Android normale reste explicite. L’écran distingue un refus de permission, une interruption réseau, un fichier rejeté et l’indisponibilité de l’installateur.
- Après une vraie mise à jour, les nouveautés apparaissent une fois à l’accueil, jamais au premier lancement d’une installation fraîche, pendant l’onboarding ou par-dessus un livre. L’entrée est liée aux horodatages du paquet installé et à la correspondance exacte avec le numéro de build. Une note mise en cache peut s’afficher hors ligne ; sinon Oryn attend de retrouver une release correspondante. Un téléchargement seul ne valide jamais l’installation.
- L’historique affiche au plus 30 versions de test publiées, avec la date si connue. Le cache local, clairement signalé lorsqu’il est utilisé hors ligne, ne sert jamais à décider qu’Oryn est à jour ou à autoriser un téléchargement. Une ancienne version peut être consultée et non installée depuis l’historique.

## Format de notes publiques

Publier une ligne facultative `Version: 1.2.15` et les rubriques suivantes dans le corps de la release. Les titres et descriptions sont affichés en texte simple ; les liens, images et détails techniques ne deviennent pas des contrôles dans la feuille. Chaque rubrique est limitée à trois changements distincts. Les catégories facultatives `[reading]`, `[library]` et `[reliability]` sélectionnent une icône interne. En l’absence de traduction, la rubrique officielle dans l’autre langue est utilisée si elle existe.

```markdown
Version: 1.2.15

## Nouveautés
- [library] **Catalogue multisite** : Comparez les éditions sans quitter Oryn.
- [reliability] **Mises à jour signées** : Installez les nouveaux builds depuis Oryn.

## What's new
- [library] **Search across catalogues**: Compare editions without leaving Oryn.
- [reliability] **Signed updates**: Install new preview builds from Oryn.
```

La Preview 179 n’a pas ce format, mais ses trois notes éditoriales et son nom de version sont prévus uniquement pour son tag public et son SHA exact. Toute autre release sans rubrique affiche « Aucune note n’a été publiée pour cette version ».

## Recette

- JVM : choisir le plus haut build public, refuser le repli si son APK est invalide, tester le format de notes FR/EN, le cas sans notes, le paquet neuf et l’état déjà vu, la taille et l’empreinte.
- Android : ouvrir Mises à jour ; vérifier le premier état puis le chapitre, l’historique et l’absence d’action d’installation dans les archives. Exercer transfert en cours, annulation, retour installateur et reprise ; vérifier clair/sombre et grossissement.
- Vérification manuelle séparée : installer le précédent build signé, conserver des données de test, mettre à jour, ouvrir un livre puis revenir à l’accueil ; constater une seule feuille et l’accès manuel à l’historique. Vérifier également l’installation neuve, la permission d’installation et un retour de l’installateur sans accepter.
