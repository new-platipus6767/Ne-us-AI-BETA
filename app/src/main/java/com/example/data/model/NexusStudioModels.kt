package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

data class CitationSource(
    val index: Int,
    val title: String,
    val url: String
)

data class ProjectFile(
    val path: String,
    val language: String,
    val content: String
)

object NexusProjectBundle {
    private const val MULTI_FILE_MARKER = "\"nexusMultiFile\":true"

    fun encode(files: List<ProjectFile>, entryPath: String? = null): String {
        val cleanFiles = files.filter { it.path.isNotBlank() }
        if (cleanFiles.isEmpty()) return ""
        if (cleanFiles.size == 1 && !cleanFiles.first().path.contains("/") &&
            (cleanFiles.first().path == "index.html" || cleanFiles.first().path.startsWith("code."))
        ) {
            return cleanFiles.first().content
        }
        val arr = JSONArray()
        cleanFiles.forEach { file ->
            arr.put(
                JSONObject().apply {
                    put("path", file.path.trimStart('/'))
                    put("language", file.language.ifBlank { inferLanguageFromPath(file.path) })
                    put("content", file.content)
                }
            )
        }
        return JSONObject().apply {
            put("nexusMultiFile", true)
            put("entry", entryPath ?: cleanFiles.first().path)
            put("files", arr)
        }.toString()
    }

    fun decode(raw: String, fallbackLanguage: String = "html"): List<ProjectFile> {
        val trimmed = raw.trim()
        if (trimmed.contains(MULTI_FILE_MARKER) && trimmed.startsWith("{")) {
            val parsed = runCatching {
                val obj = JSONObject(trimmed)
                if (!obj.optBoolean("nexusMultiFile", false)) return@runCatching null
                val arr = obj.optJSONArray("files") ?: return@runCatching null
                val list = mutableListOf<ProjectFile>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val path = item.optString("path").ifBlank { "file_${i + 1}.txt" }
                    val lang = item.optString("language").ifBlank { inferLanguageFromPath(path) }
                    val content = item.optString("content")
                    list.add(ProjectFile(path = path, language = lang, content = content))
                }
                list.ifEmpty { null }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        val defaultPath = defaultFilePathForLanguage(fallbackLanguage)
        return listOf(
            ProjectFile(
                path = defaultPath,
                language = fallbackLanguage.ifBlank { "html" },
                content = raw
            )
        )
    }

    fun defaultFilePathForLanguage(language: String): String = when (language.lowercase()) {
        "html", "html5" -> "index.html"
        "tsx", "react" -> "src/App.tsx"
        "jsx" -> "src/App.jsx"
        "typescript", "ts" -> "src/index.ts"
        "javascript", "js" -> "src/index.js"
        "css" -> "src/styles.css"
        "kotlin", "kt" -> "Main.kt"
        "python", "py" -> "main.py"
        "sql" -> "supabase/schema.sql"
        "json" -> "package.json"
        else -> "src/main.${language.lowercase().ifBlank { "txt" }}"
    }

    fun inferLanguageFromPath(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm" -> "html"
            "tsx" -> "tsx"
            "jsx" -> "jsx"
            "ts" -> "typescript"
            "js", "mjs" -> "javascript"
            "css" -> "css"
            "kt", "kts" -> "kotlin"
            "py" -> "python"
            "sql" -> "sql"
            "json" -> "json"
            "md" -> "markdown"
            "xml" -> "xml"
            else -> ext.ifBlank { "txt" }
        }
    }

    /**
     * Extracts 1 or more code files from markdown responses supporting headers like:
     * ```tsx:src/App.tsx
     * ```html file="index.html"
     * or standard ```html ... ```
     */
    fun extractFilesFromMarkdown(markdown: String): List<ProjectFile> {
        val regex = Regex("```([^\\r\\n`]*)\\r?\\n([\\s\\S]*?)```")
        val matches = regex.findAll(markdown).toList()
        if (matches.isEmpty()) {
            val htmlMatch = Regex("(?is)(<!doctype\\s+html[\\s\\S]*?</html>|<html[\\s\\S]*?</html>)")
                .find(markdown)
            return if (htmlMatch != null) {
                listOf(ProjectFile("index.html", "html", htmlMatch.value.trim()))
            } else emptyList()
        }

        val usedPaths = mutableSetOf<String>()
        val extracted = mutableListOf<ProjectFile>()

        matches.forEachIndexed { idx, match ->
            val header = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            if (body.isBlank()) return@forEachIndexed

            val colonSplit = header.split(":", limit = 2)
            val spaceFileMatch = Regex("file=[\"']?([^\\s\"']+)[\"']?").find(header)

            var rawLang = if (colonSplit.size == 2) colonSplit[0].trim() else header.substringBefore(" ").trim()
            var filePath = when {
                colonSplit.size == 2 && colonSplit[1].contains(".") -> colonSplit[1].trim()
                spaceFileMatch != null -> spaceFileMatch.groupValues[1].trim()
                else -> {
                    val firstLine = body.lineSequence().firstOrNull()?.trim().orEmpty()
                    val commentPath = Regex("^(?://|#|<!--)\\s*(?:file|path|archivo):\\s*([^\\s>]+)", RegexOption.IGNORE_CASE)
                        .find(firstLine)?.groupValues?.getOrNull(1)
                    commentPath ?: ""
                }
            }

            if (rawLang.equals("html5", ignoreCase = true)) rawLang = "html"
            if (rawLang.isBlank() && (body.startsWith("<!doctype", true) || body.startsWith("<html", true))) {
                rawLang = "html"
            }
            if (rawLang.isBlank() && filePath.isNotBlank()) {
                rawLang = inferLanguageFromPath(filePath)
            }
            if (rawLang.isBlank()) rawLang = "txt"

            if (filePath.isBlank()) {
                val base = defaultFilePathForLanguage(rawLang.lowercase())
                filePath = if (base !in usedPaths) {
                    base
                } else {
                    val stem = base.substringBeforeLast('.')
                    val ext = base.substringAfterLast('.', "txt")
                    "${stem}_${idx + 1}.$ext"
                }
            }
            while (filePath in usedPaths) {
                val stem = filePath.substringBeforeLast('.')
                val ext = filePath.substringAfterLast('.', "txt")
                filePath = "${stem}_copy.$ext"
            }
            usedPaths.add(filePath)
            extracted.add(
                ProjectFile(
                    path = filePath,
                    language = rawLang.lowercase(),
                    content = body
                )
            )
        }
        return extracted
    }

    /**
     * Combines multi-file web/React projects into a single runnable HTML document for live WebView preview & APK wrapping.
     */
    fun buildRunnableWebPreview(
        files: List<ProjectFile>,
        appTitle: String = "NE><US App",
        inspectorEnabled: Boolean = false
    ): String {
        val htmlFile = files.firstOrNull {
            it.path.endsWith(".html", true) || it.path.endsWith(".htm", true) || it.language == "html"
        }
        val cssBundle = files.filter {
            it.language == "css" || it.path.endsWith(".css", true)
        }.joinToString("\n") { it.content }
        val jsBundle = files.filter {
            it.language in setOf("javascript", "js") || it.path.endsWith(".js", true)
        }.joinToString("\n") { it.content }
        val reactFiles = files.filter {
            it.language in setOf("tsx", "jsx", "react") ||
                it.path.endsWith(".tsx", true) ||
                it.path.endsWith(".jsx", true)
        }

        val inspectorScript = if (inspectorEnabled) VISUAL_INSPECTOR_JS else ""

        if (htmlFile != null && reactFiles.isEmpty()) {
            var doc = htmlFile.content
            if (cssBundle.isNotBlank() && !doc.contains(cssBundle.take(40))) {
                val styleTag = "<style>\n$cssBundle\n</style>"
                doc = if (doc.contains("</head>", true)) {
                    doc.replace("</head>", "$styleTag\n</head>", ignoreCase = true)
                } else {
                    "$styleTag\n$doc"
                }
            }
            if (jsBundle.isNotBlank() && !doc.contains(jsBundle.take(40))) {
                val scriptTag = "<script>\n$jsBundle\n</script>"
                doc = if (doc.contains("</body>", true)) {
                    doc.replace("</body>", "$scriptTag\n</body>", ignoreCase = true)
                } else {
                    "$doc\n$scriptTag"
                }
            }
            return injectInspector(doc, inspectorScript)
        }

        if (reactFiles.isNotEmpty()) {
            val combinedReact = reactFiles.joinToString("\n\n") { file ->
                sanitizeReactModuleForBrowser(file.content)
            }
            val reactHtml = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>$appTitle</title>
                  <script src="https://unpkg.com/react@18/umd/react.production.min.js" crossorigin></script>
                  <script src="https://unpkg.com/react-dom@18/umd/react-dom.production.min.js" crossorigin></script>
                  <script src="https://unpkg.com/@babel/standalone/babel.min.js"></script>
                  <style>
                    * { box-sizing: border-box; }
                    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #0d0d0f; color: #f5f5f7; }
                    $cssBundle
                  </style>
                </head>
                <body>
                  <div id="root"></div>
                  <div id="nexus-error" style="display:none;padding:16px;color:#f87171;font-family:monospace;white-space:pre-wrap;"></div>
                  <script type="text/babel" data-presets="react,typescript">
                    const { useState, useEffect, useMemo, useRef, useCallback } = React;
                    try {
                      $combinedReact
                      const RootComponent = typeof App !== 'undefined' ? App : (typeof Main !== 'undefined' ? Main : null);
                      if (RootComponent) {
                        ReactDOM.createRoot(document.getElementById('root')).render(<RootComponent />);
                      } else {
                        document.getElementById('root').innerHTML = '<div style="padding:24px">Define un componente <code>App</code> para renderizar la vista previa React.</div>';
                      }
                    } catch (err) {
                      const el = document.getElementById('nexus-error');
                      el.style.display = 'block';
                      el.textContent = 'Error en vista previa React: ' + (err.message || err);
                      console.error(err);
                    }
                  </script>
                </body>
                </html>
            """.trimIndent()
            return injectInspector(reactHtml, inspectorScript)
        }

        // Fallback: multi-file code inspector view for Kotlin, Python, SQL, TypeScript, etc.
        val filesHtml = files.joinToString("\n") { f ->
            val esc = f.content.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            """
            <section class="file-card">
              <header><span class="path">${f.path}</span><span class="lang">${f.language.uppercase()}</span></header>
              <pre>$esc</pre>
            </section>
            """.trimIndent()
        }
        val doc = """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>$appTitle</title>
              <style>
                body { margin: 0; padding: 16px; background: #0d0d0f; color: #fafafa; font-family: system-ui, sans-serif; }
                .file-card { background: #151518; border: 1px solid #2b2b32; border-radius: 12px; margin-bottom: 14px; overflow: hidden; }
                header { display: flex; justify-content: space-between; padding: 10px 14px; background: #1e1e23; font-size: 12px; }
                .path { font-weight: 700; }
                .lang { opacity: 0.75; }
                pre { margin: 0; padding: 14px; overflow-x: auto; font-family: ui-monospace, monospace; font-size: 12.5px; line-height: 1.5; white-space: pre-wrap; }
              </style>
            </head>
            <body>
              $filesHtml
            </body>
            </html>
        """.trimIndent()
        return injectInspector(doc, inspectorScript)
    }

    private fun sanitizeReactModuleForBrowser(code: String): String {
        return code
            .lines()
            .filterNot { line ->
                val t = line.trim()
                t.startsWith("import ") && (t.contains(" from ") || t.startsWith("import '") || t.startsWith("import \""))
            }
            .joinToString("\n")
            .replace(Regex("\\bexport\\s+default\\s+function\\s+"), "function ")
            .replace(Regex("\\bexport\\s+default\\s+const\\s+"), "const ")
            .replace(Regex("\\bexport\\s+default\\s+[A-Za-z0-9_]+;?"), "")
            .replace(Regex("\\bexport\\s+(function|const|class|type|interface)\\s+"), "$1 ")
    }

    private fun injectInspector(html: String, script: String): String {
        if (script.isBlank()) return html
        return if (html.contains("</body>", ignoreCase = true)) {
            html.replace("</body>", "$script\n</body>", ignoreCase = true)
        } else {
            "$html\n$script"
        }
    }

    private const val VISUAL_INSPECTOR_JS = """
<script>
(function() {
  if (window.__nexusInspectorInstalled) return;
  window.__nexusInspectorInstalled = true;
  let lastEl = null;
  document.addEventListener('click', function(e) {
    e.preventDefault();
    e.stopPropagation();
    const target = e.target;
    if (!target || target === document.body || target === document.documentElement) return;
    if (lastEl) lastEl.style.outline = lastEl.__prevOutline || '';
    target.__prevOutline = target.style.outline || '';
    target.style.outline = '2px solid #ff4081';
    lastEl = target;
    const tag = (target.tagName || 'el').toLowerCase();
    const idPart = target.id ? '#' + target.id : '';
    const clsPart = (typeof target.className === 'string' && target.className.trim())
      ? '.' + target.className.trim().split(/\s+/).slice(0, 2).join('.')
      : '';
    const txt = (target.innerText || target.value || '').trim().replace(/\s+/g, ' ').slice(0, 48);
    const descriptor = tag + idPart + clsPart + (txt ? ' ("' + txt + '")' : '');
    if (window.NexusInspector && window.NexusInspector.onElementSelected) {
      window.NexusInspector.onElementSelected(descriptor);
    }
  }, true);
})();
</script>
"""
}
