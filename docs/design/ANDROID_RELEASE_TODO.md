# NOOP Android - acceptation après livraison v8.2.19

Cette liste suit les validations encore ouvertes après la publication Android. Elle sert de suivi partagé pour l'installation et l'acceptation sur appareil. La référence fonctionnelle est [`ANDROID_REDESIGN_BOARD.md`](ANDROID_REDESIGN_BOARD.md); la direction approuvée est un fond presque noir, un accent jaune chaud, des anneaux de scores bien visibles et les quatre onglets Android existants : Accueil, Tendances, Sommeil et Plus.

Les écrans doivent rester natifs en Jetpack Compose. Le but est de reprendre la hiérarchie et la lisibilité des références WHOOP tout en gardant le nom NOOP, ses données, ses calculs et ses fonctions. Les anciennes maquettes HTML sont des explorations, pas la définition finale du rendu.

## État connu

### Patch candidat après v8.2.19, non publié

Branche de travail : `fix/android-redesign-quality`, commit `328c82c` poussé sur la PR brouillon #25. Les changements ci-dessous ne sont pas encore validés par CI et ne sont pas dans une APK publiée.

La PR #25 est ouverte en brouillon et inclut aussi les corrections Santé et Alarmes listées ci-dessous. Aucun check Android n'est apparu pour son commit; `workflow_dispatch` sur Android CI renvoie HTTP 422 « Actions has been disabled », alors que l'API du dépôt indique les Actions activées et que le workflow est actif. Le dépôt implicite de gh résout ParthJadhav/noop; le dispatch a aussi été tenté explicitement sur MatB57/noop et renvoie la même erreur. Vérifier [les réglages Actions du dépôt](https://github.com/MatB57/noop/settings/actions), puis relancer les checks avant de valider la candidate.

- [x] Effort : anneau et tuile Today utilisent la même valeur résolue; `0` reste distinct d'une absence. Tests JVM ciblés ajoutés.
- [x] Sommeil : le score du héros suit la nuit sélectionnée; une durée absente reste « — »; les nuits historiques sont nommées correctement; la date de repli ne dépend plus du fuseau; les tuiles utilisent le composite Rest commun et la couleur Rest.
- [x] Tendances : les valeurs absentes s'affichent avec un tiret; les moyennes portent le nom de leur plage; chaque graphe indique sa fenêtre réellement affichée, y compris quand elle est élargie; une série Sleep Performance sur sept nuits garde les nuits manquantes vides.
- [x] Santé : retrait de la pastille SOLID/CALIBRATING non justifiée et sous-titre qui ne présume plus une source bracelet unique.
- [x] Alarmes : textes du réveil sur bracelet précisent que l'heure est enregistrée, l'envoi est tenté quand la connexion le permet et l'armement n'est pas confirmé.
- [x] Navigation : libellés des quatre onglets en 12 sp; le deep link Tendances utilise un X sur sa route enfant; sélectionner un onglet revient à sa racine au lieu de restaurer un ancien écran enfant.
- [x] Sommeil : barres de répartition des stades sur deux lignes avec piste hachurée, petites proportions fidèles et ordre stable Réveil, Léger, Profond, REM.
- [x] Charge : le badge CALIBRATING exige au moins une nuit avec HRV valide; l'absence de données seule ne suffit pas. Le badge SOLID exige un score du jour affiché.
- [x] Réglages : liens Notifications et Sources de données ajoutés; la catégorie ouverte survit à la recréation; le recalibrage Charge est dans Avancé.
- [x] Thème clair : `textTertiary` corrigé pour atteindre 4,54:1 minimum sur les surfaces neutres claires.
- [ ] Faire passer les tests unitaires et instrumentés Android, puis le build signé via GitHub Actions. La PR ne rapporte aucun check; le dispatch renvoie HTTP 422 « Actions has been disabled » malgré `enabled: true` et le workflow `active` dans l'API GitHub.
- [ ] Si la CI réussit, préparer `versionName 8.2.20` et `versionCode 279`, vérifier le certificat, puis publier l'APK.
- [ ] Installer et relire les écrans sur téléphone. Aucun téléphone ni SDK Android n'est actuellement exposé dans cet environnement; cette validation reste ouverte.

- **v8.2.17 / versionCode 276 publiée :** PR #17 est fusionnée dans `main` par `462f2237586aed0feaa2c963cfb1581ba8e0d1c2`. L'APK signée est publiée et marquée latest : [release](https://github.com/MatB57/noop/releases/tag/v8.2.17) · [télécharger l'APK](https://github.com/MatB57/noop/releases/download/v8.2.17/NOOP-v8.2.17.apk).

- **v8.2.18 / versionCode 277 publiée :** PR #19 est fusionnée par `88d7ab84e867e6a488381878f5fcde007fd8c738`. Le workflow [46772563796](https://github.com/MatB57/noop/actions/runs/46772563796) a passé tests unitaires, instrumentation API 35, build signé, contrôle de version et continuité du certificat. APK : [télécharger v8.2.18](https://github.com/MatB57/noop/releases/download/v8.2.18/NOOP-v8.2.18.apk). L'installation sur téléphone et la validation visuelle restent à faire.

- **v8.2.19 / versionCode 278 publiée :** PR #22 est fusionnée dans `main` par `fe110e5eccda6910370e87add7085af0dff38c22`. La CI PR [46776571566](https://github.com/MatB57/noop/actions/runs/46776571566) a passé le build, les tests unitaires et l'instrumentation API 35. Le job Android du run de release [46777439819](https://github.com/MatB57/noop/actions/runs/46777439819) a aussi passé tests, build signé, contrôle de version et continuité du certificat; le job de publication est resté en attente. Une tentative `workflow_dispatch` a renvoyé HTTP 422 « Actions has been disabled », alors que l'API du dépôt indique les Actions activées et le workflow actif; cette incohérence reste à diagnostiquer. L'APK de cet artefact vérifié a été publiée manuellement et marquée latest : [télécharger v8.2.19](https://github.com/MatB57/noop/releases/download/v8.2.19/NOOP-v8.2.19.apk). Installation sur téléphone et rendu réel restent à vérifier.

- [x] La structure principale conserve les quatre onglets Android.
- [x] L'accueil a été réorganisé autour de la date, du statut des données, des scores et des accès quotidiens.
- [x] Les détails de sommeil apparaissent avant les cartes de synthèse de l'onglet Sommeil.
- [x] Les tuiles de mesures utilisent une hiérarchie plus compacte et différencient les états vides des valeurs numériques.
- [x] Le graphe de fréquence cardiaque utilise une fenêtre temporelle, une sélection datée et des coupures pour les trous de données.
- [x] Un premier hub de catégories a été ajouté aux Réglages; deux erreurs de compilation ont été corrigées.
- [x] Les cartes Santé, Tendances, Séances et Stress ont reçu des retouches ciblées; leurs nouvelles chaînes ont été traduites.
- [x] Le repository expose le dernier échantillon stocké et la fin du sommeil détecté comme faits séparés de l'heure du transfert.
- [x] La création du snapshot de retour arrière est extraite dans un helper vérifié; le test instrumenté SQLite/WAL passe sur l'émulateur Android API 35.
- [x] La CI Android et la CI de release lancent maintenant les tests unitaires et instrumentés avant toute publication.
- [ ] Aucun rendu UI complet n'a été inspecté sur téléphone ou émulateur; la CI valide la base SQLite, pas les écrans Compose.
- [ ] Le téléphone n'est pas visible dans le panneau T3 Devices et aucun SDK Android n'est installé sur ce poste; la revue des écrans, des gestes de retour et de TalkBack attend un appareil.
- **Release précédente :** [`v8.2.16`](https://github.com/MatB57/noop/releases/tag/v8.2.16) (`versionCode` 275) affiche le fuseau courant du téléphone et les offsets UTC du coucher/réveil dans Sommeil.
- **Release v8.2.15 :** corrige la résolution des séries après réappairage en privilégiant la sangle active, avec l'historique canonique en repli.
- **Correction incluse en v8.2.14 :** l'accueil traduit « Aujourd'hui / Hier » et formate la date selon la langue du téléphone.
- **Rest vide après réappairage :** la résolution suit la sangle active avec l'historique canonique en repli; le correctif est inclus dans `v8.2.16`, et les tests Android JVM/instrumentés passent dans les checks PR #14. La validation avec les vraies données de la sangle reste à faire.
- **Dernière vérification CI :** pour `v8.2.17`, `testFullDebugUnitTest`, `connectedFullDebugAndroidTest`, les tests de release, l'APK signée, le `versionCode` et la continuité du certificat passent sur GitHub Actions.
- **Revue visuelle statique finale :** halo FC recalé sur le dernier timestamp, marqueur Stress visible même à zéro, barre de navigation centrée et accessible, état Plus réservé à sa page, scores annoncés par TalkBack, teinte de sommeil harmonisée, statut de connexion neutre et libellés de période traduits. Les corrections compilent; le rendu réel reste à confirmer sur appareil.

## P0 - Vérifications restantes après publication

### P0.1 Compiler et valider les changements en cours

- [x] Corriger les erreurs Kotlin/Compose rencontrées dans la navigation par catégories de `SettingsScreen.kt`.
- [x] Relancer la suite complète de tests unitaires après les changements intégrés : 2 397 réussis, 0 échec, 0 ignoré.
- [x] Construire l'APK debug et compiler les sources des tests Android instrumentés. Le build signé de production et les tests sur émulateur API 35 ont été vérifiés par GitHub Actions pour v8.2.17.
- [x] Construire et publier l'APK de production v8.2.17; le workflow a vérifié les tests, la version, la progression du `versionCode`, le certificat et l'asset publié.
- [x] Relire le diff complet pour confirmer qu'aucune modification locale préexistante n'a été perdue et qu'aucun fichier temporaire ou secret n'est embarqué.
- **Contrôle effectué :** la CI construit l'APK de production et valide sa version, son `versionCode` et son certificat avant publication.
- **Acceptation :** build de production et tests terminés sans erreur; diff limité aux changements prévus.
- **Propriétaire :** intégration Android.

### P0.2 Voir et corriger le vrai rendu Android

- [ ] Ouvrir la version compilée sur un émulateur Android ou sur le téléphone de l'utilisateur.
- [ ] Capturer Accueil, Tendances, Sommeil, Plus, Réglages, détails d'un signe vital, Stress, Santé et une séance.
- [ ] Vérifier les tailles 360 dp et 430 dp, le mode sombre, le mode clair, une grande taille de texte et la rotation si l'écran la prend en charge.
- [ ] Corriger débordements, libellés tronqués, contrastes faibles, zones tactiles trop petites et navigation retour incohérente.
- [ ] Vérifier au doigt et avec TalkBack les quatre onglets, les boutons de retour, les dialogues, les graphes sélectionnables et les actions principales.
- **Acceptation :** captures relues après correction; aucun contenu essentiel coupé à 360 dp; actions principales utilisables au toucher et au lecteur d'écran.
- **Propriétaire :** revue visuelle Android.
- **Dépendance :** un émulateur ou un appareil doit être disponible. La compilation seule ne valide pas l'interface.

### P0.3 Prouver la sauvegarde et la restauration

- [ ] Confirmer le flux sûr de restauration avec le WAL actif : checkpoint réussi, writers arrêtés ou transaction exclusive, snapshot cohérent, remplacement et reprise après erreur.
- [x] Exécuter `RollbackWalSnapshotTest` sur l'émulateur Android API 35 dans les checks de la PR #17 et de la release `v8.2.17`; il valide le snapshot d'une vraie base SQLite/WAL.
- [ ] Vérifier qu'une erreur ne supprime ni la base active ni le seul snapshot de retour arrière.
- [ ] Faire un essai sur une copie de base contenant des écritures récentes encore présentes dans le WAL.
- [ ] Faire un essai de restauration réussie et un essai interrompu; contrôler ensuite l'ouverture de la base et la présence des données attendues.
- **Acceptation :** la base avant et après l'essai est cohérente, et l'échec restaure ou conserve la copie de retour arrière.
- **Propriétaire :** backend stockage.

### P0.4 Vérifier le parcours quotidien sur appareil

- [ ] Connecter le bracelet et lancer une synchronisation, puis vérifier l'heure de fin, l'heure du dernier échantillon et la nuit détectée comme trois informations distinctes.
- [ ] Vérifier les états jamais synchronisé, synchronisation en cours, échec, bracelet hors ligne, données périmées et historique vide.
- [ ] Vérifier Sommeil, Récupération/Charge et Effort avec une valeur réelle, un vrai zéro et une donnée absente.
- [ ] Vérifier qu'un état « calibration » n'est utilisé que lorsqu'une calibration est réellement en cours.
- **Acceptation :** NOOP ne dit pas qu'une nuit ou des données sont à jour sur la seule base de la fin d'un transfert; les données réelles sont visibles après synchronisation.
- **Propriétaires :** backend synchronisation et revue produit sur appareil.

## P1 - Implémentation livrée, revue runtime restante

### P1.1 Finir l'accueil et les graphes

- [x] Le graphe FC de l'accueil utilise les timestamps, les fenêtres temporelles, les étiquettes locales, les coupures aux trous et une sélection datée avec BPM.
- [x] Le statut compact sépare liaison BLE, fin du transfert et dernière donnée; la connexion seule ne prouve pas la fraîcheur.
- [x] Le code distingue l'Effort réel égal à 0 d'une valeur indisponible.
- [x] Les actions existantes restent accessibles : démarrer/terminer une séance, ouvrir le sommeil, synchroniser et atteindre les détails.
- [ ] Parcourir ces états et actions sur téléphone avec les données réelles du bracelet.
- **Fichiers principaux :** `TodayScreen.kt`, `Charts.kt`, `WhoopDao.kt`, `WhoopRepository.kt`, `AppViewModel.kt`.

### P1.2 Finir Tendances et Sommeil

- [x] Tendances expose Rest à partir de `sleep_performance`; les jours absents ne sont pas remplacés par zéro.
- [ ] Comparer Today, Tendances et détail de nuit sur les données réelles, notamment Rest reporté et Effort live contre persistant.
- [x] Les heures utilisent le fuseau de l'appareil et l'offset de chaque borne; aucun décalage fixe Dubai n'est appliqué.
- [x] Le détail sépare temps au lit et temps dormi, n'affiche que les stades disponibles et garde leur provenance.
- [x] Les horaires de sommeil peuvent être corrigés depuis le détail; vérifier sur téléphone le parcours d'une fenêtre anormale.
- **Fichiers principaux :** `TrendsScreen.kt`, `SleepScreen.kt`, moteurs sommeil et résolution des sources.

### P1.3 Réglages et navigation

- [x] Le hub de Réglages route vers ses catégories et le bouton de fermeture revient à la liste; le retour système est branché sur la pile de navigation.
- [x] Les destinations de profil/unités, apparence, bracelet, santé, données/sauvegardes, outils avancés et informations restent présentes.
- [ ] Vérifier sur téléphone la restauration de pile, la persistance après redémarrage et l'exactitude des résumés de catégorie.
- [ ] Relire le français et le repli anglais à l'exécution, sans clé brute visible.
- **Fichiers principaux :** `SettingsScreen.kt`, `fr_strings.json`, `AppRoot.kt`.

### P1.4 Vérifier les séances et les fonctions santé

- [x] Les parcours de séance, l'état sans FC, le détail et son graphe sont présents; Santé et Stress ont un contrôle de retour visible.
- [x] Les mesures absentes ont un état vide distinct de zéro et les graphes exposent leurs repères disponibles.
- [x] Les surfaces indiquent les provenances fournies par les modèles de séance et de santé.
- [ ] Parcourir ces écrans sur téléphone, avec et sans données, au toucher et avec TalkBack.
- **Fichiers principaux :** `WorkoutsScreen.kt`, `HealthScreen.kt`, `StressScreen.kt`, `AppRoot.kt`.

## P2 - Décision de périmètre, à ne pas présenter comme déjà livré

- [x] Carte « Ce soir » et programme hebdomadaire consultatif : choix « Atteindre mon besoin / Améliorer mon sommeil », +60 min de temps au lit, coucher dérivé des réveils hebdomadaires et exceptions déjà enregistrées, états honnêtes de l'alarme du bracelet. Livré en v8.2.19; aucun coucher n'est programmé comme alarme.
- [ ] Le planificateur reste intégré à Alarmes; un écran dédié `sleep_planner` et un fournisseur de besoin unique ne sont pas livrés.
- [ ] Confirmer que les capacités de réveil sur bracelet sont bien testées sur les modèles pris en charge; ne pas annoncer une alarme confirmée sur 5/MG sans preuve matérielle.
- [ ] Vérifier si la synchronisation automatique hors de l'application est réellement assurée par Android dans les conditions d'économie d'énergie et après redémarrage.
- [ ] Ajouter ou actualiser la documentation utilisateur : connexion, synchronisation, sauvegarde, limites des scores et procédure de mise à jour.
- **Règle de sortie :** si ces éléments ne sont pas terminés, ils restent explicitement signalés comme indisponibles ou expérimentaux; aucune promesse d'interface ne doit les faire passer pour opérationnels.

## Publication et installation

- [x] Publier des pull requests dédiées avec un résumé des changements et des vérifications : PR #10 (fix sangle active) et PR #11 (préparation de release) fusionnées.
- [x] Checks Android passés pour la PR #17 et la release v8.2.17. Les artefacts Apple sont ignorés; la suite instrumentée passe sur émulateur dans les gates Android et release.
- [x] La signature Android de v8.2.17 correspond à celle de la release précédente, vérifiée par GitHub Actions.
- [x] Incrémenter les versions Android à `8.2.17`/`276` et aligner `MARKETING_VERSION`.
- [x] Faire correspondre `v8.2.17` à `versionName` et confirmer que le `versionCode` 276 dépasse celui de l'APK `latest` précédente.
- [x] Publier `v8.2.17` après réussite des tests unitaires et instrumentés, du build et du contrôle de signature.
- [ ] Installer la mise à jour via le mécanisme intégré sur un téléphone Android et contrôler le démarrage, la conservation des données, la synchronisation et les quatre onglets.
- [x] Ajouter un patchnote à la release GitHub `v8.2.17`.

## Ordre de travail et lots sans chevauchement

| Lot | Responsable proposé | Zone réservée | Résultat attendu |
|---|---|---|---|
| A. Modèle de données et fraîcheur de synchronisation | GPT-6 Luna medium | `WhoopDao.kt`, `WhoopRepository.kt`, `AppViewModel.kt` | État pur ou flux de fraîcheur avec tests, sans modifier l'UI. |
| B. Santé et signes vitaux | Claude Sonnet 5.5 medium | `HealthScreen.kt` uniquement | Amélioration visuelle ciblée, états chargement/vide/erreur, retour et provenance; fonctions existantes conservées. |
| C. Tendances et graphe de tendances | Claude Sonnet 5.5 medium | `TrendsScreen.kt` uniquement | Hiérarchie visuelle et lisibilité des périodes, données absentes et écarts; pas de modification aux moteurs. |
| D. Séances et activité | Claude Sonnet 5.5 medium | `WorkoutsScreen.kt` uniquement | Hiérarchie des séances et des efforts, provenance claire; actions métier inchangées. |
| E. Stress et respiration | Claude Sonnet 5.5 medium | `StressScreen.kt` uniquement | Lecture plus claire du score et du graphe; valeurs et parcours existants conservés. |
| F. Test de sauvegarde SQLite/WAL | GPT-6 Luna medium | `DataBackup.kt` et `src/androidTest/java/com/noop/data/` | Helper de snapshot vérifié et test Android sur base WAL réelle. |
| G. Traductions et flux de release | GPT-6 Luna medium | `fr_strings.json` uniquement; `.github/workflows/release.yml` uniquement | Compléter les libellés et rendre tests/version de l'APK bloquants avant publication. |
| H. Intégration et réglages | Agent principal | `SettingsScreen.kt`, ressources, intégration | Compiler, fusionner les lots, corriger la navigation et contrôler le diff global. |
| I. Validation visuelle de bout en bout | Agent principal + appareil | APK, captures et parcours | Vérifier les captures et interactions; consigner les limites matérielles. |

Les agents doivent respecter la zone qui leur est réservée, ne pas réécrire un fichier partagé et décrire précisément les fichiers changés. Tout changement d'architecture ou de données qui dépasse le lot doit être rapporté avant d'être appliqué.

## Définition de « prêt à publier »

La prochaine version est prête quand les sections P0 sont cochées, les tests Android et le build de production réussissent, la signature est correcte, les parcours essentiels ont été essayés sur Android et la release GitHub fournit un APK installable. Si aucun appareil ou émulateur n'est disponible, cette absence reste une validation manuelle clairement ouverte et la version ne doit pas être décrite comme visuellement validée.
