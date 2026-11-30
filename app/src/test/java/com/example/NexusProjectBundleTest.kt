package com.example

import com.example.data.model.NexusProjectBundle
import com.example.data.model.ProjectFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusProjectBundleTest {

    @Test
    fun inferLanguageAndDefaultPathCoverFullStackTypes() {
        assertEquals("tsx", NexusProjectBundle.inferLanguageFromPath("src/components/App.tsx"))
        assertEquals("sql", NexusProjectBundle.inferLanguageFromPath("supabase/schema.sql"))
        assertEquals("kotlin", NexusProjectBundle.inferLanguageFromPath("Main.kt"))
        assertEquals("python", NexusProjectBundle.inferLanguageFromPath("api/server.py"))
        assertEquals("src/App.tsx", NexusProjectBundle.defaultFilePathForLanguage("react"))
        assertEquals("supabase/schema.sql", NexusProjectBundle.defaultFilePathForLanguage("sql"))
    }

    @Test
    fun extractFilesFromMarkdownParsesMultiFileHeaders() {
        val md = """
            Aquí tienes tu app React con Supabase:

            ```tsx:src/App.tsx
            import React from 'react';
            export default function App() { return <main>Dashboard</main>; }
            ```

            ```css:src/styles.css
            main { padding: 16px; }
            ```

            ```sql:supabase/schema.sql
            create table tasks (id bigint generated always as identity primary key);
            ```
        """.trimIndent()

        val files = NexusProjectBundle.extractFilesFromMarkdown(md)
        assertEquals(3, files.size)
        assertEquals("src/App.tsx", files[0].path)
        assertEquals("tsx", files[0].language)
        assertEquals("src/styles.css", files[1].path)
        assertEquals("supabase/schema.sql", files[2].path)
    }

    @Test
    fun buildRunnableWebPreviewCombinesReactBabelCssAndOptionalInspector() {
        val files = listOf(
            ProjectFile("src/App.tsx", "tsx", "import React from 'react';\nexport default function App() { return <div>Hola React</div>; }"),
            ProjectFile("src/styles.css", "css", "div { font-weight: 700; }")
        )

        val previewWithoutInspector = NexusProjectBundle.buildRunnableWebPreview(files, "Mi React App", inspectorEnabled = false)
        assertTrue(previewWithoutInspector.contains("react.production.min.js"))
        assertTrue(previewWithoutInspector.contains("babel.min.js"))
        assertTrue(previewWithoutInspector.contains("div { font-weight: 700; }"))
        assertTrue(previewWithoutInspector.contains("function App()"))
        assertFalse(previewWithoutInspector.contains("__nexusInspectorInstalled"))

        val previewWithInspector = NexusProjectBundle.buildRunnableWebPreview(files, "Mi React App", inspectorEnabled = true)
        assertTrue(previewWithInspector.contains("__nexusInspectorInstalled"))
        assertTrue(previewWithInspector.contains("window.NexusInspector.onElementSelected"))
    }
}
