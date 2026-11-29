# Qwix

Jeu de dés **Qwixx** multijoueur en ligne pour Android : chacun joue sur son téléphone, la partie est synchronisée en temps réel.

## Installer l'app

1. Sur ton téléphone Android, ouvre la page **[Releases](https://github.com/Alum1n1um1/Qwix/releases/latest)** et télécharge le fichier `Qwix-vX.Y.apk`.
2. Ouvre le fichier téléchargé. Android demande d'autoriser l'installation d'applications depuis cette source (navigateur ou gestionnaire de fichiers) : accepte.
3. Lance Qwix, crée un compte (pseudo, email, mot de passe) : tu resteras connecté aux lancements suivants.

**Mises à jour** : au lancement, l'app vérifie s'il existe une version plus récente sur GitHub et propose de la télécharger. Il suffit d'installer le nouvel APK par-dessus l'ancien, sans perdre ton compte.

> Si l'installation échoue avec « application non installée » ou « conflit de package », c'est que la version déjà présente a été signée autrement (par exemple installée depuis Android Studio). Désinstalle-la une fois, puis installe l'APK.

## Jouer

- **Créer un salon** : bouton « Créer une partie ». Tu choisis le nom, le mode de jeu, le chrono et (selon le mode) les doublons. Les autres joueurs le rejoignent depuis la liste « Parties disponibles ». Pas de limite de joueurs.
- **Lancer la partie** : l'hôte appuie sur « Lancer la partie » depuis la salle d'attente.

### Déroulement d'un tour

1. Le joueur dont c'est le tour **lance les dés** (2 blancs + 4 de couleur).
2. **Phase 1** : chaque joueur peut cocher la **somme des deux dés blancs** dans n'importe quelle ligne, ou passer.
3. **Phase 2** : le joueur du tour peut ensuite cocher **un dé blanc + un dé de couleur** dans une case de cette couleur, ou passer. Il peut aussi sauter la phase 1 et ne jouer que la phase 2.
4. Le joueur du tour prend une **pénalité** (−5) seulement s'il n'a rien coché aux deux phases.

Sur la feuille, les cases jouables sont mises en évidence :

| Case | Signification |
| --- | --- |
| Blanche | jouable en phase 1 (dés blancs) |
| Noire | jouable en phase 2 (blanc + couleur) |
| Grise | jouable dans les deux phases |

### Règles de la feuille

- Dans chaque ligne, on coche **de gauche à droite**, sans revenir en arrière : les cases sautées disparaissent.
- La dernière case d'une ligne ne peut être cochée qu'avec **au moins 5 croix** dans la ligne. Elle **ferme la ligne** et donne le cadenas (+1 croix).
- **Règle maison** : quand une ligne se ferme, **tous** les joueurs ayant au moins 5 croix dans cette ligne reçoivent aussi le cadenas.
- Une ligne fermée est barrée et son dé de couleur est retiré.
- **Fin de partie** : dès que 2 lignes sont fermées (même pendant la phase 1 : la phase 2 n'est alors pas jouée), ou qu'un joueur a 4 pénalités.
- **Score** d'une ligne : 1 croix = 1 pt, 2 = 3, 3 = 6, 4 = 10… (n croix = n(n+1)/2), moins 5 par pénalité.

### Modes de jeu

| Mode | Feuille |
| --- | --- |
| Normal | Feuille classique (rouge et jaune de 2 à 12, vert et bleu de 12 à 2). |
| Couleurs aléatoires | Les cases de chaque ligne ont des couleurs mélangées, les nombres restent dans l'ordre. |
| Ordre aléatoire | Chaque ligne garde sa couleur, mais ses nombres sont mélangés. |
| Complètement aléatoire | Couleurs et nombres mélangés. |

Dans les modes à couleurs mélangées, une combinaison blanc + couleur ne coche qu'une case **de la couleur du dé**. L'option « Doublons autorisés » décide si une même case (ex. 3 rouge) peut apparaître plusieurs fois sur la feuille. Tous les joueurs d'une partie ont la même feuille.

**Chrono** (optionnel) : 10 s pour lancer les dés, 30 s par phase. Temps écoulé = le joueur ne joue pas (les dés sont lancés automatiquement).

## Développement

Kotlin, Jetpack Compose, Firebase Auth + Firestore. L'architecture et les règles de code sont décrites dans [`CLAUDE.md`](CLAUDE.md).

### Builder le projet

1. Ouvrir le dossier dans Android Studio.
2. Récupérer `google-services.json` dans la console Firebase (application Android `com.example.qwix`) et le placer dans `app/`. Il n'est pas versionné.
3. Coller le contenu de [`firestore.rules`](firestore.rules) dans Firebase Console > Firestore > Règles.

```bash
./gradlew assembleDebug        # APK de debug
./gradlew installDebug         # installer sur l'appareil connecté
./gradlew testDebugUnitTest    # tests des règles du jeu
```

### Publier une nouvelle version

Les APK sont signés avec une clé de release : `keystore.properties` à la racine (non versionné) pointe vers le fichier `.jks`. **Garde une sauvegarde de ces deux fichiers** : sans la même clé, les joueurs devraient désinstaller l'app pour la mettre à jour.

1. Dans `app/build.gradle.kts`, augmenter `versionCode` (+1) et `versionName` (ex. `"1.1"`).
2. Committer.
3. Lancer `./release.sh` (ou `./release.sh "Notes de version"`).

Le script lance les tests, construit l'APK signé, pousse la branche et crée la release GitHub `vX.Y` avec `Qwix-vX.Y.apk` attaché (il faut le CLI `gh` connecté). Les joueurs se voient proposer la mise à jour au lancement suivant.
