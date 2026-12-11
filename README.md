# Orga — Android AI (AXIOMTECH)

Application Android d'assistant IA développée par **AXIOMTECH** : discutez avec
un modèle Groq depuis votre téléphone, avec historique conservé localement
(Room), clé API stockée uniquement sur l'appareil.

- **Package :** `com.orga.app` · **Version :** 1.2.0 · **Min SDK :** 24 · **Target SDK :** 34
- **Stack :** Kotlin, Jetpack Compose + Material 3, Room, Retrofit/OkHttp (API Groq)

## Nouveautés 1.2.0

- Bouton **Arrêter** pendant la génération (annule la requête en cours, sans bulle d'erreur)
- **Instruction système** éditable dans ⚙ (défaut : répondre en français, clair et concis ; vide = désactivée)
- **Partager** la discussion (export texte via le menu système)
- Touche **Envoyer** du clavier adaptée (IME Send)
- Clé API masquée dans les réglages (Afficher/Masquer), sauvegarde automatique désactivée
  (`allowBackup=false` : la clé et l'historique ne partent pas dans le backup Android)
- Corrections : double-envoi impossible, effacer la discussion pendant une réponse ne la
  ressuscite plus, détail des erreurs Groq affiché (401/404/429), réponse vide gérée

## Utilisation

1. Téléchargez l'APK depuis l'artefact `orga-apk` du workflow **Build APK**
   (onglet Actions → run terminé → Artifacts) et installez `app-debug.apk`.
2. Dans l'application : bouton **⚙** → collez votre clé API Groq
   (<https://console.groq.com/keys>), réglez éventuellement le modèle
   (défaut : `llama-3.1-8b-instant`), puis **Enregistrer**.
3. Écrivez un message : Orga répond via l'API Groq. Les 10 derniers messages
   servent de contexte. L'historique peut être effacé depuis ⚙.

> La clé API reste sur l'appareil (SharedPreferences) et n'est jamais intégrée
> au code ni envoyée ailleurs qu'à `api.groq.com`. Le backup Android est
> désactivé (`allowBackup=false`) pour ne pas l'y inclure.

## Compilation locale

Prérequis : JDK 17+, Android SDK 34 (`platforms;android-34`, `build-tools;34.0.0`).

```bash
export ANDROID_HOME=$HOME/Android/Sdk   # ou définissez sdk.dir dans local.properties
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64   # adaptez à votre JDK

./gradlew assembleDebug        # APK : app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # tests unitaires JVM
./gradlew assembleRelease      # APK release (non signé tant qu'aucune signingKey n'est configurée)
```

Le wrapper Gradle 8.9 est inclus (`./gradlew`) — aucune installation de Gradle
n'est requise. En CI, le workflow [Build APK](.github/workflows/build.yml)
exécute les tests puis produit l'APK debug en artefact.

## Structure

```
app/src/main/java/com/orga/app/
├── MainActivity.kt          # UI Compose (chat, réglages, bulles, états)
├── data/                    # Room : Message, MessageDao, AppDatabase
├── network/                 # Retrofit : ChatApi (Groq), modèles de requête/réponse
└── viewmodel/               # ChatViewModel : envoi, historique, clé/modèle
app/src/test/java/com/orga/app/  # tests unitaires (mapping d'historique)
```

## AXIOMTECH

Orga fait partie de l'écosystème AXIOMTECH (AI Hub, Prompt Studio, Kraken,
Android AI, …), suivi dans le [AXIOMTECH Company Hub](https://github.com/farisxboujddain-cmyk/axiomtech-hub).
Chaque produit garde son propre dépôt et son propre code.
