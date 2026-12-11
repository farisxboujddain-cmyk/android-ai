package com.orga.app.templates

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** One file of a template, path relative to the template root ( '/' separated). */
data class TemplateFile(val path: String, val content: String)

/** A downloadable, fully-local application template. */
data class AppTemplate(
    val id: String,
    val title: String,
    val description: String,
    val sectionId: String,
    val icon: String,
    val tags: List<String>,
    val files: List<TemplateFile>
) {
    val fileCount: Int get() = files.size
    val totalBytes: Int get() = files.sumOf { it.content.toByteArray(Charsets.UTF_8).size }
}

/** A section (category) shown as a titled group in the Templates screen. */
data class TemplateSection(
    val id: String,
    val label: String,
    val icon: String,
    val description: String
)

/**
 * Bundled, offline template library. Templates are plain data: they can be
 * previewed, copied, zipped to Downloads, or created file-by-file in the
 * user's SAF project folder — all locally on the device, no network needed.
 */
object TemplateLibrary {

    val sections: List<TemplateSection> = listOf(
        TemplateSection("android", "Applications Android", "📱", "Démarre un projet Android Kotlin + Compose"),
        TemplateSection("web", "Sites web", "🌐", "HTML/CSS/JS prêts à ouvrir dans un navigateur"),
        TemplateSection("python", "Python & scripts", "🐍", "Outils en ligne de commande, sans dépendance"),
        TemplateSection("docs", "Documentation", "📝", "Structure de projet professionnelle"),
        TemplateSection("devops", "Projets & CI", "🔧", "Automatisation GitHub Actions pour Android"),
        TemplateSection("assistant", "Assistant IA", "🤖", "Prompts prêts à coller dans Orga")
    )

    val templates: List<AppTemplate> = listOf(
        androidComposeTemplate(),
        webVitrineTemplate(),
        webTodoTemplate(),
        pythonCliTemplate(),
        docsTemplate(),
        ciAndroidTemplate(),
        promptsTemplate()
    )

    fun sectionById(id: String): TemplateSection? = sections.firstOrNull { it.id == id }

    fun templateById(id: String): AppTemplate? = templates.firstOrNull { it.id == id }

    /** Filters by section (null = all) and free-text query over title/description/tags/paths. Pure — unit-tested. */
    fun search(query: String, sectionId: String?): List<AppTemplate> {
        val q = query.trim().lowercase()
        return templates.filter { template ->
            (sectionId == null || template.sectionId == sectionId) &&
                (q.isEmpty() || template.title.lowercase().contains(q) ||
                    template.description.lowercase().contains(q) ||
                    template.tags.any { it.lowercase().contains(q) } ||
                    template.files.any { it.path.lowercase().contains(q) })
        }
    }

    /** Builds the .zip bytes for a template (pure JVM — unit-tested). */
    fun createZipBytes(template: AppTemplate): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer, Charsets.UTF_8).use { zip ->
            template.files.forEach { file ->
                val entry = ZipEntry(file.path)
                zip.putNextEntry(entry)
                zip.write(file.content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }

    // ------------------------------------------------------------------ Android

    private fun androidComposeTemplate() = AppTemplate(
        id = "android-compose",
        title = "Application Android (Kotlin + Compose)",
        description = "Projet Android minimal complet : Compose Material 3, um écran compteur, prêt pour Android Studio.",
        sectionId = "android",
        icon = "📱",
        tags = listOf("Kotlin", "Compose", "Android Studio", "Material 3"),
        files = listOf(
            TemplateFile("README.md", """
                # Mon application Android

                ## Démarrage rapide
                1. Dézippe cette archive dans un dossier, ou ouvre le dossier dans Android Studio (Open).
                2. Laisse Gradle se synchroniser (wrapper Gradle 8.9 inclus dans un vrai projet ; sinon crée le projet via File > New Project puis remplace les fichiers).
                3. Lance l'émulateur ou branche ton téléphone, puis Run.

                ## Structure
                - `app/src/main/java/com/example/monapp/MainActivity.kt` : l'écran principal
                - `app/build.gradle.kts` : dépendances Compose / Material 3

                ## Personnalisation
                - Change le package `com.example.monapp` partout (build.gradle.kts + dossier java).
                - Ajoute des écrans dans MainActivity.kt avec Compose.
            """.trimIndent()),
            TemplateFile("settings.gradle.kts", """
                pluginManagement {
                    repositories {
                        google()
                        mavenCentral()
                        gradlePluginPortal()
                    }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories {
                        google()
                        mavenCentral()
                    }
                }
                rootProject.name = "MonApp"
                include(":app")
            """.trimIndent()),
            TemplateFile("build.gradle.kts", """
                plugins {
                    id("com.android.application") version "8.5.2" apply false
                    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
                    id("com.google.devtools.ksp") version "2.0.0-1.0.23" apply false
                }
            """.trimIndent()),
            TemplateFile("app/build.gradle.kts", """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                }

                android {
                    namespace = "com.example.monapp"
                    compileSdk = 34

                    defaultConfig {
                        applicationId = "com.example.monapp"
                        minSdk = 24
                        targetSdk = 34
                        versionCode = 1
                        versionName = "1.0.0"
                    }

                    buildTypes {
                        release {
                            isMinifyEnabled = false
                        }
                    }
                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                    kotlinOptions { jvmTarget = "17" }
                    buildFeatures { compose = true }
                    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
                }

                dependencies {
                    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
                    implementation("androidx.compose.ui:ui")
                    implementation("androidx.compose.material3:material3")
                    implementation("androidx.activity:activity-compose:1.9.0")
                    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
                    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
                }
            """.trimIndent()),
            TemplateFile("app/src/main/AndroidManifest.xml", """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                    <application
                        android:allowBackup="true"
                        android:label="MonApp"
                        android:theme="@style/Theme.MonApp">
                        <activity
                            android:name=".MainActivity"
                            android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """.trimIndent()),
            TemplateFile("app/src/main/java/com/example/monapp/MainActivity.kt", """
                package com.example.monapp

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.compose.foundation.layout.Column
                import androidx.compose.foundation.layout.Spacer
                import androidx.compose.foundation.layout.fillMaxSize
                import androidx.compose.foundation.layout.height
                import androidx.compose.foundation.layout.padding
                import androidx.compose.material3.Button
                import androidx.compose.material3.MaterialTheme
                import androidx.compose.material3.Surface
                import androidx.compose.material3.Text
                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.getValue
                import androidx.compose.runtime.mutableStateOf
                import androidx.compose.runtime.remember
                import androidx.compose.runtime.setValue
                import androidx.compose.ui.Alignment
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.unit.dp
                import androidx.compose.ui.tooling.preview.Preview

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            MaterialTheme {
                                Surface(modifier = Modifier.fillMaxSize()) {
                                    Compteur()
                                }
                            }
                        }
                    }
                }

                @Composable
                fun Compteur() {
                    var valeur by remember { mutableStateOf(0) }
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Mon application", style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Valeur : " + valeur, style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { valeur++ }) { Text("Incrémenter") }
                        Button(onClick = { valeur = 0 }) { Text("Remettre à zéro") }
                    }
                }

                @Preview(showBackground = true)
                @Composable
                fun CompteurPreview() {
                    MaterialTheme { Compteur() }
                }
            """.trimIndent()),
            TemplateFile("app/src/main/res/values/themes.xml", """
                <?xml version="1.0" encoding="utf-8"?>
                <resources>
                    <style name="Theme.MonApp" parent="android:Theme.Material.Light.NoActionBar" />
                </resources>
            """.trimIndent()),
            TemplateFile(".gitignore", """
                *.iml
                .gradle/
                local.properties
                /.idea/
                **/build/
                captures/
                .externalNativeBuild/
                .cxx/
            """.trimIndent())
        )
    )

    // ---------------------------------------------------------------------- Web

    private fun webVitrineTemplate() = AppTemplate(
        id = "web-vitrine",
        title = "Site vitrine moderne",
        description = "Page d'accueil complète et responsive (hero, services, contact) en HTML/CSS/JS pur, sans dépendance.",
        sectionId = "web",
        icon = "🌐",
        tags = listOf("HTML", "CSS", "JavaScript", "responsive"),
        files = listOf(
            TemplateFile("README.md", """
                # Site vitrine

                Ouvre simplement `index.html` dans un navigateur.
                Personnalise le titre, les textes et les couleurs dans `style.css` (variables en haut du fichier).
            """.trimIndent()),
            TemplateFile("index.html", """
                <!DOCTYPE html>
                <html lang="fr">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Mon Entreprise — Bienvenue</title>
                  <link rel="stylesheet" href="style.css">
                </head>
                <body>
                  <header class="site-header">
                    <a class="logo" href="#">MonEntreprise</a>
                    <button id="menu-btn" aria-label="Menu">☰</button>
                    <nav id="nav">
                      <a href="#services">Services</a>
                      <a href="#apropos">À propos</a>
                      <a href="#contact">Contact</a>
                    </nav>
                  </header>

                  <main>
                    <section class="hero">
                      <h1>Bienvenue chez Mon Entreprise</h1>
                      <p>Nous créons des expériences simples, rapides et belles.</p>
                      <a class="btn" href="#contact">Nous contacter</a>
                    </section>

                    <section id="services">
                      <h2>Nos services</h2>
                      <div class="grid">
                        <article><h3>Service 1</h3><p>Description courte du service 1.</p></article>
                        <article><h3>Service 2</h3><p>Description courte du service 2.</p></article>
                        <article><h3>Service 3</h3><p>Description courte du service 3.</p></article>
                      </div>
                    </section>

                    <section id="apropos">
                      <h2>À propos</h2>
                      <p>Raconte ici ton histoire en quelques phrases.</p>
                    </section>

                    <section id="contact">
                      <h2>Contact</h2>
                      <p>Écris-nous : <a href="mailto:contact@exemple.com">contact@exemple.com</a></p>
                    </section>
                  </main>

                  <footer><p>© <span id="year"></span> Mon Entreprise — Tous droits réservés.</p></footer>
                  <script src="script.js"></script>
                </body>
                </html>
            """.trimIndent()),
            TemplateFile("style.css", """
                :root {
                  --bg: #0f172a;
                  --surface: #1e293b;
                  --text: #e2e8f0;
                  --primary: #38bdf8;
                  --radius: 14px;
                }
                * { box-sizing: border-box; margin: 0; }
                body { font-family: system-ui, Arial, sans-serif; background: var(--bg); color: var(--text); line-height: 1.6; }
                .site-header { display: flex; align-items: center; justify-content: space-between; padding: 16px 24px; background: var(--surface); position: sticky; top: 0; }
                .logo { color: var(--primary); font-weight: 700; text-decoration: none; font-size: 1.2rem; }
                #menu-btn { display: none; background: none; border: none; color: var(--text); font-size: 1.4rem; cursor: pointer; }
                nav a { color: var(--text); text-decoration: none; margin-left: 20px; }
                nav a:hover { color: var(--primary); }
                .hero { text-align: center; padding: 80px 24px; }
                .hero h1 { font-size: 2.4rem; margin-bottom: 12px; }
                .btn { display: inline-block; margin-top: 20px; padding: 12px 26px; background: var(--primary); color: #082f49; border-radius: var(--radius); text-decoration: none; font-weight: 700; }
                section { max-width: 1000px; margin: 0 auto; padding: 48px 24px; }
                .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 16px; margin-top: 20px; }
                .grid article { background: var(--surface); border-radius: var(--radius); padding: 20px; }
                footer { text-align: center; padding: 24px; background: var(--surface); }
                @media (max-width: 640px) {
                  #menu-btn { display: block; }
                  nav { display: none; position: absolute; top: 60px; right: 16px; background: var(--surface); border-radius: var(--radius); padding: 12px; }
                  nav.open { display: flex; flex-direction: column; }
                  nav a { margin: 8px 4px; }
                }
            """.trimIndent()),
            TemplateFile("script.js", """
                // Menu mobile
                var btn = document.getElementById('menu-btn');
                var nav = document.getElementById('nav');
                btn.addEventListener('click', function () { nav.classList.toggle('open'); });

                // Année automatique dans le pied de page
                document.getElementById('year').textContent = new Date().getFullYear();
            """.trimIndent())
        )
    )

    private fun webTodoTemplate() = AppTemplate(
        id = "web-todo",
        title = "Application Todo (web)",
        description = "Mini-application de tâches fonctionnelle : ajout, coche, suppression, sauvegarde locale (localStorage).",
        sectionId = "web",
        icon = "✅",
        tags = listOf("JavaScript", "localStorage", "CRUD", "mini-app"),
        files = listOf(
            TemplateFile("README.md", """
                # Todo App

                Ouvre `index.html` dans un navigateur : tout fonctionne hors-ligne.
                Les tâches sont sauvées dans le navigateur (localStorage).
            """.trimIndent()),
            TemplateFile("index.html", """
                <!DOCTYPE html>
                <html lang="fr">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Mes tâches</title>
                  <link rel="stylesheet" href="style.css">
                </head>
                <body>
                  <main class="app">
                    <h1>Mes tâches</h1>
                    <form id="form">
                      <input id="input" type="text" placeholder="Nouvelle tâche…" autocomplete="off">
                      <button type="submit">Ajouter</button>
                    </form>
                    <ul id="list"></ul>
                    <p id="empty">Aucune tâche pour le moment.</p>
                  </main>
                  <script src="app.js"></script>
                </body>
                </html>
            """.trimIndent()),
            TemplateFile("style.css", """
                body { font-family: system-ui, Arial, sans-serif; background: #0f172a; color: #e2e8f0; margin: 0; }
                .app { max-width: 560px; margin: 40px auto; padding: 24px; background: #1e293b; border-radius: 16px; }
                form { display: flex; gap: 8px; margin: 16px 0; }
                input { flex: 1; padding: 10px; border-radius: 10px; border: none; }
                button { padding: 10px 16px; border-radius: 10px; border: none; background: #38bdf8; color: #082f49; font-weight: 700; cursor: pointer; }
                ul { list-style: none; padding: 0; }
                li { display: flex; align-items: center; gap: 10px; padding: 10px; background: #0f172a; border-radius: 10px; margin-bottom: 8px; }
                li span { flex: 1; }
                li.done span { text-decoration: line-through; opacity: .6; }
                li .del { background: #f87171; }
            """.trimIndent()),
            TemplateFile("app.js", """
                var KEY = 'orga-todo-v1';
                var list = document.getElementById('list');
                var empty = document.getElementById('empty');
                var tasks = JSON.parse(localStorage.getItem(KEY) || '[]');

                function save() { localStorage.setItem(KEY, JSON.stringify(tasks)); }
                function render() {
                  list.innerHTML = '';
                  empty.style.display = tasks.length ? 'none' : 'block';
                  tasks.forEach(function (task, index) {
                    var li = document.createElement('li');
                    if (task.done) li.className = 'done';
                    var check = document.createElement('input');
                    check.type = 'checkbox'; check.checked = task.done;
                    check.addEventListener('change', function () { tasks[index].done = check.checked; save(); render(); });
                    var label = document.createElement('span'); label.textContent = task.text;
                    var del = document.createElement('button'); del.className = 'del'; del.textContent = '✕';
                    del.addEventListener('click', function () { tasks.splice(index, 1); save(); render(); });
                    li.appendChild(check); li.appendChild(label); li.appendChild(del);
                    list.appendChild(li);
                  });
                }
                document.getElementById('form').addEventListener('submit', function (e) {
                  e.preventDefault();
                  var input = document.getElementById('input');
                  var text = input.value.trim();
                  if (!text) return;
                  tasks.push({ text: text, done: false });
                  input.value = ''; save(); render();
                });
                render();
            """.trimIndent())
        )
    )

    // ------------------------------------------------------------------- Python

    private fun pythonCliTemplate() = AppTemplate(
        id = "python-cli",
        title = "Outil Python (CLI)",
        description = "Programme en ligne de commande propre et testé : arguments, fonctions pures, tests unitaires, aucune dépendance.",
        sectionId = "python",
        icon = "🐍",
        tags = listOf("Python", "CLI", "argparse", "tests"),
        files = listOf(
            TemplateFile("README.md", """
                # Mon outil Python

                ## Utilisation
                ```bash
                python3 main.py bonjour --nom Fares
                python3 main.py somme 2 3 4
                ```

                ## Tests
                ```bash
                python3 -m unittest discover -s tests -v
                ```

                Aucune dépendance : bibliothèque standard uniquement.
            """.trimIndent()),
            TemplateFile("main.py", """
                # Mon outil en ligne de commande.
                # Ajoute tes commandes ici : chaque commande est une fonction,
                # testable unitairement (voir tests/test_main.py).

                import argparse
                import sys


                def saluer(nom: str) -> str:
                    nom = (nom or "tout le monde").strip()
                    return f"Bonjour, {nom} !"


                def somme(valeurs) -> float:
                    total = 0.0
                    for v in valeurs:
                        total += float(v)
                    return total


                def main(argv=None) -> int:
                    parser = argparse.ArgumentParser(description="Mon outil CLI")
                    sub = parser.add_subparsers(dest="commande")

                    p_bonjour = sub.add_parser("bonjour", help="Dire bonjour")
                    p_bonjour.add_argument("--nom", default="tout le monde")

                    p_somme = sub.add_parser("somme", help="Additionner des nombres")
                    p_somme.add_argument("valeurs", nargs="+", type=float)

                    args = parser.parse_args(argv)
                    if args.commande == "bonjour":
                        print(saluer(args.nom))
                    elif args.commande == "somme":
                        print(somme(args.valeurs))
                    else:
                        parser.print_help()
                        return 1
                    return 0


                if __name__ == "__main__":
                    sys.exit(main())
            """.trimIndent()),
            TemplateFile("tests/test_main.py", """
                import os
                import sys
                import unittest

                sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

                from main import saluer, somme


                class TestOutil(unittest.TestCase):
                    def test_saluer(self):
                        self.assertEqual(saluer("Fares"), "Bonjour, Fares !")

                    def test_saluer_vide(self):
                        self.assertEqual(saluer(""), "Bonjour, tout le monde !")

                    def test_somme(self):
                        self.assertEqual(somme([1, 2, 3.5]), 6.5)

                    def test_somme_vide(self):
                        self.assertEqual(somme([]), 0.0)


                if __name__ == "__main__":
                    unittest.main()
            """.trimIndent()),
            TemplateFile(".gitignore", """
                __pycache__/
                *.pyc
                .venv/
                venv/
                .env
            """.trimIndent())
        )
    )

    // --------------------------------------------------------------------- Docs

    private fun docsTemplate() = AppTemplate(
        id = "docs-projet",
        title = "Documentation de projet",
        description = "README, spécification et journal de bord : la structure pro pour démarrer n'importe quel projet.",
        sectionId = "docs",
        icon = "📝",
        tags = listOf("README", "specification", "documentation"),
        files = listOf(
            TemplateFile("README.md", """
                # Nom du projet

                Une phrase claire : à quoi sert ce projet, pour qui ?

                ## Fonctionnalités
                - Fonctionnalité 1
                - Fonctionnalité 2

                ## Démarrage rapide
                1. Prérequis : ...
                2. Installation : ...
                3. Lancement : ...

                ## Usage
                Exemples courts et concrets.

                ## Développement
                Comment lancer les tests, où se trouve le code important.

                ## Licence
                MIT (ou autre) — fais ton choix et écris-le ici.
            """.trimIndent()),
            TemplateFile("SPECIFICATION.md", """
                # Spécification du projet

                ## 1. Besoin
                Quel problème résout-on ? Pour quels utilisateurs ?

                ## 2. Fonctionnalités (MVP)
                - [ ] Fonctionnalité cœur n°1
                - [ ] Fonctionnalité cœur n°2
                - [ ] Fonctionnalité secondaire

                ## 3. Hors périmètre (v1)
                Ce que l'on ne fera PAS maintenant.

                ## 4. Contraintes techniques
                Plateformes, délais, budget (0 € si possible), dépendances acceptées.

                ## 5. Critères de succès
                Comment saura-t-on que c'est terminé et utile ?
            """.trimIndent()),
            TemplateFile("JOURNAL.md", """
                # Journal du projet

                ## 2026-01-01 — Démarrage
                - Objectif de la session : ...
                - Fait : ...
                - Blocage : ...
                - Prochaine étape : ...
            """.trimIndent()),
            TemplateFile("TODO.md", """
                # Tâches

                ## En cours
                - [ ] ...

                ## À faire
                - [ ] ...

                ## Terminé
                - [x] ...
            """.trimIndent())
        )
    )

    // ------------------------------------------------------------------- DevOps

    private fun ciAndroidTemplate() = AppTemplate(
        id = "ci-android",
        title = "CI GitHub Actions (Android)",
        description = "Workflow qui lance les tests et construit l'APK debug à chaque push, avec l'APK en artefact téléchargeable.",
        sectionId = "devops",
        icon = "🔧",
        tags = listOf("GitHub Actions", "CI", "Gradle", "APK"),
        files = listOf(
            TemplateFile("README-CI.md", """
                # CI Android

                Copie le dossier `.github` à la racine de ton dépôt Android.
                À chaque push, GitHub :
                1. installe JDK 17,
                2. lance `./gradlew testDebugUnitTest`,
                3. construit l'APK debug (`assembleDebug`),
                4. met l'APK en artefact `app-apk` téléchargeable depuis l'onglet Actions.

                Prérequis : le wrapper Gradle (`gradlew`) doit être dans le dépôt.
            """.trimIndent()),
            TemplateFile(".github/workflows/build.yml", """
                name: Build APK
                on:
                  push:
                  workflow_dispatch:

                jobs:
                  build:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - uses: actions/setup-java@v4
                        with:
                          distribution: temurin
                          java-version: 17
                      - name: Unit tests
                        run: chmod +x gradlew && ./gradlew testDebugUnitTest --no-daemon
                      - name: Build debug APK
                        run: ./gradlew assembleDebug --no-daemon
                      - uses: actions/upload-artifact@v4
                        with:
                          name: app-apk
                          path: app/build/outputs/apk/debug/app-debug.apk
            """.trimIndent()),
            TemplateFile(".gitignore", """
                *.iml
                .gradle/
                local.properties
                /.idea/
                **/build/
                captures/
                .externalNativeBuild/
                .cxx/
            """.trimIndent())
        )
    )

    // ----------------------------------------------------------------- Assistant

    private fun promptsTemplate() = AppTemplate(
        id = "prompts-jarvis",
        title = "Pack de prompts Jarvis",
        description = "Instructions système prêtes à coller dans Orga (Réglages) : assistant général, aide au code, recherche web sourcée.",
        sectionId = "assistant",
        icon = "🤖",
        tags = listOf("prompts", "IA", "Orga", "système"),
        files = listOf(
            TemplateFile("README.md", """
                # Pack de prompts Jarvis

                1. Ouvre Orga → ⚙ Réglages → Instruction système.
                2. Copie le contenu d'un fichier de ce pack, colle-le, Enregistrer.
                3. Tu peux mélanger les sections selon ton usage.
            """.trimIndent()),
            TemplateFile("prompts/systeme-general.md", """
                Tu es Orga, l'assistant personnel IA d'AXIOMTECH.
                - Réponds dans la langue de l'utilisateur (français par défaut).
                - Sois clair, concret et bref : une réponse utile d'abord, les détails ensuite.
                - Si une information est incertaine, dis-le plutôt que d'inventer.
                - Propose des étapes numérotées pour les tâches pratiques.
            """.trimIndent()),
            TemplateFile("prompts/code.md", """
                Tu es un ingénieur logiciel senior.
                - Donne du code complet et exécutable, pas des fragments incomplets.
                - Explique brièvement les choix importants avant/après le code.
                - Signale les bugs et les cas limites (entrées vides, erreurs réseau).
                - Préfère les solutions simples, sans dépendance inutile.
                - Quand tu modifies un fichier existant, montre le fichier entier ou le diff clair.
            """.trimIndent()),
            TemplateFile("prompts/recherche.md", """
                Tu recherches des informations actuelles.
                - Réponds uniquement à partir des sources fournies.
                - Cite chaque affirmation importante avec [1], [2]… correspondant aux sources.
                - Si les sources ne permettent pas de répondre, dis-le franchement.
                - Termine par un résumé en 3 points maximum.
            """.trimIndent())
        )
    )
}
