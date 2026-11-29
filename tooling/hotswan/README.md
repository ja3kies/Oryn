# Développer Oryn avec Compose HotSwan

Ouvrir ce dossier comme projet dans Android Studio compatible avec AGP 9.2.1. Installer Compose HotSwan 2.3.0 depuis le Marketplace et redémarrer Android Studio. Le module app utilise directement les sources du lecteur.

Synchroniser Gradle puis lancer app en debug sur un appareil ou émulateur Android 9 ou plus récent. Dans View → Tool Windows → HotSwan, sélectionner cet appareil et cliquer sur Start HotSwan. Pour vérifier la boucle, importer un livre de test, ouvrir le lecteur, modifier un libellé Compose et enregistrer. Vérifier que le libellé change et que le lecteur conserve le passage affiché.

Cette installation de développement dispose de sa propre bibliothèque de livres. Pour compiler depuis ce dossier, lancer `./gradlew :app:assembleDebug`. Le projet Android à la racine reste celui de distribution.
