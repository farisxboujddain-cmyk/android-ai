# Orga — Jarvis : assistant IA personnel Android (AXIOMTECH)

Application Android d'assistant IA personnel développée par **AXIOMTECH** :
discutez (texte ou voix, FR/EN/AR) avec un modèle IA, lancez des **recherches web
avec sources**, déléguez des tâches à un **mode Agent** (outils intégrés, calcul,
notes, images, fichiers projet et — si tu le configures — ton **PC Linux**),
avec une **mémoire** que tu contrôles. Historique et données restent sur
l'appareil (Room) ; aucune clé n'est intégrée au code.

- **Package :** `com.orga.app` · **Version :** 2.1.0 · **Min SDK :** 24 · **Target SDK :** 34
- **Stack :** Kotlin, Jetpack Compose + Material 3, Room, Retrofit/OkHttp, Android Speech (STT/TTS)

## Fournisseurs IA (coûts affichés honnêtement)

| Fournisseur | Coût | Notes |
|---|---|---|
| **Groq** | Plan gratuit limité | `llama-3.1-8b-instant` par défaut — https://console.groq.com/keys |
| **OpenRouter** | Modèles `:free` gratuits, le reste payant | Modèle par défaut gratuit |
| **Ollama (ton PC)** | Gratuit / local | Serveur sur ton PC : `http://10.0.2.2:11434/v1` (émulateur) ou IP locale du PC (téléphone réel), aucune clé |
| **OpenAI-compatible (custom)** | **Payant** chez OpenAI | Tout serveur compatible OpenAI via l'URL de base avancée |

Les réponses sont **streamées** (SSE) dans tous les modes. La clé API est
**chiffrée (Android Keystore AES-GCM)** — migrée automatiquement depuis l'ancien
stockage en clair — et n'est envoyée qu'au fournisseur choisi. Le backup Android
est désactivé (`allowBackup=false`).

## Fonctionnalités

- **Chat** : conversations multiples (sidebar), historique Room, streaming,
  modèle/provider par discussion réglables, bouton Arrêter, partage/export.
- **Voix** : entrée 🎤 (`SpeechRecognizer`), lecture des réponses (`TextToSpeech`),
  langues **Français / English / العربية** selon les voix installées, mode
  **mains-libres** (l'écoute redémarre après la réponse). Permission micro demandée
  à l'usage, jamais au lancement.
- **Recherche web** (🤖 sans clé) : DuckDuckGo HTML, repli Wikipédia ; les sources
  sont injectées comme contexte et citées `[1]`, `[2]`… dans les réponses.
- **Mode Agent** : l'assistant décompose la tâche et appelle des outils intégrés
  (recherche web, lecture de page/GitHub, calculatrice sûre, infos appareil,
  notes, génération d'image, fichiers projet, commande Linux). **Toute action
  sensible** (supprimer, partager, écrire un fichier, commander le PC) demande
  ta **confirmation explicite** dans l'app. Maximum 6 étapes.
- **Images** : génération gratuite via Pollinations (sans clé), affichée dans la discussion.
- **Mémoire** : « souviens-toi que… » / « je m'appelle… » est retenu (les secrets
  — mots de passe, clés — sont **toujours rejetés**), bouton 🧠 pour résumer et
  mémoriser une discussion ; écran Notes & mémoire pour **revoir et oublier**.
- **Fichiers projet** : accès **SAF** à un dossier de ton choix (aucune permission
  globale) ; parcours, lecture de fichiers texte/code, édition avec confirmation,
  création de fichiers, ouverture de fichiers GitHub (liens `…/blob/…`).
- **Notes** : création/édition/suppression/recherche, discuter d'une note avec l'IA.
- **Modèles d'applications** (🧩) : bibliothèque **locale** téléchargeable, organisée en
  sections (Applications Android, Sites web, Python & scripts, Documentation, Projets & CI,
  Assistant IA) — recherche, aperçu des fichiers, copie, téléchargement **ZIP dans
  Téléchargements/OrgaTemplates**, ou création directe dans ton dossier projet. 100 % hors-ligne.
- **Thèmes** : système (couleurs dynamiques Android 12+), clair ou sombre.
- **Pont Linux** : connecte Orga à ton PC (voir ci-dessous).

### Limites connues (honnêtes)

- **PDF** : pas d'extraction de texte PDF dans cette version (l'API Android ne
  l'offre pas sans OCR externe) — les fichiers texte/code sont lus et analysés.
- **Tests de code du projet** : Orga lit/édite des fichiers sur le téléphone ;
  exécuter les tests de ton projet se fait via le **pont Linux** (`linux_run`
  confirmé), ou directement sur ton PC.
- **Voix** : dépend des moteurs vocaux installés sur l'appareil (fr/en/ar
  disponibles selon le téléphone).

## Pont Linux (ton PC → automatisation)

Sur ton PC Linux, lance le compagnon (Python 3, bibliothèque standard uniquement) :

```bash
ORGA_BRIDGE_TOKEN='un-jeton-long-et-secret' python3 companion/orga_bridge.py
# écoute sur 0.0.0.0:8765 — configure l'URL (IP locale du PC ou nom Tailscale)
# et le même jeton dans Orga → Réglages → Pont Linux
```

Chaque commande envoyée (`POST /run`) est **confirmée sur le téléphone** avant
exécution, le jeton est comparé en temps constant, et une denylist bloque les
destructions évidentes (`rm -rf /`, `mkfs`, `shutdown`…). Ce n'est **pas** une
sandbox : expose le pont uniquement sur ton réseau local ou Tailscale, jamais
directement sur Internet. Le téléphone peut alors, en mode Agent, lancer des
commandes approuvées : lancer les tests d'un projet, compiler, résumer un PDF
avec `pdftotext`, etc.

## Utilisation

1. Installez l'APK (artefact `orga-apk` du workflow **Build APK**, ou la release GitHub).
2. ⚙ **Réglages** : choisis le fournisseur, colle ta clé (Groq/OpenRouter), le modèle.
3. Écris ou parle (🎤). Active 🌐 **Web** pour des infos actuelles avec sources,
   🤖 **Agent** pour déléguer des tâches avec outils.

## Compilation locale

Prérequis : JDK 17+ (un JDK complet, avec `javac`/`jlink`), Android SDK 34.

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64   # adaptez à votre JDK

./gradlew assembleDebug        # APK : app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # tests unitaires JVM (27 tests)
./gradlew assembleRelease      # APK release (non signé tant qu'aucune signingKey n'est configurée)
```

Le wrapper Gradle 8.9 est inclus. En CI, le workflow [Build APK](.github/workflows/build.yml)
exécute les tests puis produit l'APK debug en artefact.

## Architecture (Clean-ish, modulaire par package)

```
app/src/main/java/com/orga/app/
├── MainActivity.kt          # racine : thème, drawer/sidebar, navigation, confirmation globale
├── ui/                      # ChatScreen, DashboardScreen, VoiceScreen, NotesScreen, FilesScreen, SettingsScreen
├── viewmodel/               # ChatViewModel : orchestration (streaming, agent, voix, mémoire, fichiers)
├── data/                    # Room v2 : Message(+kind), Conversation, Note, MemoryFact, DAOs, migration 1→2
├── network/                 # Providers (Groq/OpenRouter/Ollama/custom), ChatApi SSE, WebSearch (DDG/Wikipédia), parsing
├── agent/                   # protocole d'outils, calculatrice sûre
├── voice/                   # VoiceInput (SpeechRecognizer), TextSpeaker (TTS)
├── files/                   # accès projet SAF (DocumentsContract)
├── templates/              # bibliothèque de modèles locale (sections, ZIP, export)
├── security/                # SecureKeyStore (Keystore AES-GCM)
└── memory/                  # extracteur de faits (secrets rejetés)
companion/orga_bridge.py     # pont Linux (PC) — jeton requis, confirmation côté téléphone
```

## AXIOMTECH

Orga fait partie de l'écosystème AXIOMTECH (AI Hub, Prompt Studio, Kraken, Android AI, …),
suivi dans le [AXIOMTECH Company Hub](https://github.com/farisxboujddain-cmyk/axiomtech-hub).
Chaque produit garde son propre dépôt et son propre code.
