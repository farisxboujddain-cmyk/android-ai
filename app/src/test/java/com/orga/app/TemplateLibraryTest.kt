package com.orga.app

import com.orga.app.templates.TemplateLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class TemplateLibraryTest {

    @Test
    fun `library has sections and templates with unique ids`() {
        assertTrue(TemplateLibrary.sections.isNotEmpty())
        assertTrue(TemplateLibrary.templates.isNotEmpty())
        val ids = TemplateLibrary.templates.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        // Every template belongs to a declared section.
        val sectionIds = TemplateLibrary.sections.map { it.id }.toSet()
        TemplateLibrary.templates.forEach { template ->
            assertTrue("unknown section ${template.sectionId}", template.sectionId in sectionIds)
            assertTrue(template.files.isNotEmpty())
            // Paths are unique, relative and safe (no traversal).
            val paths = template.files.map { it.path }
            assertEquals(paths.size, paths.distinct().size)
            paths.forEach { path ->
                assertTrue(path, !path.startsWith("/") && !path.contains("..") && !path.contains("\\"))
            }
        }
    }

    @Test
    fun `core templates exist per section`() {
        fun has(sectionId: String) = TemplateLibrary.templates.any { it.sectionId == sectionId }
        assertTrue(has("android"))
        assertTrue(has("web"))
        assertTrue(has("python"))
        assertTrue(has("docs"))
        assertTrue(has("devops"))
        assertTrue(has("assistant"))
    }

    @Test
    fun `search filters by text tag and section`() {
        val byTag = TemplateLibrary.search("compose", null)
        assertTrue(byTag.any { it.id == "android-compose" })
        val bySection = TemplateLibrary.search("", "web")
        assertTrue(bySection.isNotEmpty())
        assertTrue(bySection.all { it.sectionId == "web" })
        assertTrue(TemplateLibrary.search("zzzz-introuvable", null).isEmpty())
        val byPath = TemplateLibrary.search("mainactivity", null)
        assertTrue(byPath.any { it.id == "android-compose" })
    }

    @Test
    fun `zip contains every file of the template`() {
        val template = TemplateLibrary.templateById("web-todo") ?: throw AssertionError("web-todo template missing")
        val zip = TemplateLibrary.createZipBytes(template)
        val entries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(zip), Charsets.UTF_8).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                entries.add(entry.name)
                entry = input.nextEntry
            }
        }
        assertEquals(template.files.map { it.path }.toSet(), entries.toSet())
    }

    @Test
    fun `template contents are meaningful`() {
        fun content(templateId: String, path: String): String {
            val template = TemplateLibrary.templateById(templateId) ?: throw AssertionError("missing $templateId")
            return template.files.firstOrNull { it.path == path }?.content
                ?: throw AssertionError("missing $path in $templateId")
        }
        assertTrue(content("android-compose", "app/src/main/java/com/example/monapp/MainActivity.kt").contains("setContent"))
        assertTrue(content("web-vitrine", "index.html").contains("<!DOCTYPE html>"))
        assertTrue(content("web-vitrine", "style.css").contains("@media"))
        assertTrue(content("web-todo", "app.js").contains("localStorage"))
        assertTrue(content("python-cli", "main.py").contains("def main"))
        assertTrue(content("python-cli", "tests/test_main.py").contains("unittest"))
        assertTrue(content("ci-android", ".github/workflows/build.yml").contains("assembleDebug"))
        assertTrue(content("prompts-jarvis", "prompts/code.md").contains("code"))
    }

    @Test
    fun `python template main has no escaped quote artefacts`() {
        val template = TemplateLibrary.templateById("python-cli") ?: throw AssertionError("missing python-cli")
        val mainPy = template.files.first { it.path == "main.py" }.content
        assertTrue(!mainPy.contains("\\\""))
    }
}
