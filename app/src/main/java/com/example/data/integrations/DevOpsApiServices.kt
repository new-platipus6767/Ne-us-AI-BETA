package com.example.data.integrations

import android.util.Base64
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.TimeUnit

// --- GitHub REST API v3 DTOs ---
@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    val login: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    val name: String = "",
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "html_url") val htmlUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class CreateGitHubRepoRequest(
    val name: String,
    val description: String = "Exportado desde NE><US AI",
    @Json(name = "private") val isPrivateRepo: Boolean = true,
    @Json(name = "auto_init") val autoInit: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GitHubFileMetaDto(
    val sha: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubPutFileRequest(
    val message: String,
    val content: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubPutFileResponse(
    val content: GitHubContentUrlDto? = null,
    val commit: GitHubCommitUrlDto? = null
)

@JsonClass(generateAdapter = true)
data class GitHubContentUrlDto(
    @Json(name = "html_url") val htmlUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubCommitUrlDto(
    val sha: String = "",
    @Json(name = "html_url") val htmlUrl: String = ""
)

interface GitHubApiService {
    @GET("user")
    suspend fun getAuthenticatedUser(
        @Header("Authorization") bearer: String,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): GitHubUserDto

    @GET("user/repos?per_page=30&sort=updated")
    suspend fun listRepos(
        @Header("Authorization") bearer: String,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): List<GitHubRepoDto>

    @POST("user/repos")
    suspend fun createRepo(
        @Header("Authorization") bearer: String,
        @Body body: CreateGitHubRepoRequest,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): GitHubRepoDto

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getFileMeta(
        @Header("Authorization") bearer: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): GitHubFileMetaDto

    @PUT("repos/{owner}/{repo}/contents/{path}")
    suspend fun putFileContent(
        @Header("Authorization") bearer: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Body body: GitHubPutFileRequest,
        @Header("Accept") accept: String = "application/vnd.github+json"
    ): GitHubPutFileResponse
}

// --- Vercel REST API v13 DTOs ---
@JsonClass(generateAdapter = true)
data class VercelInlineFileDto(
    val file: String,
    val data: String
)

@JsonClass(generateAdapter = true)
data class VercelDeployRequest(
    val name: String,
    val files: List<VercelInlineFileDto>,
    val target: String = "production"
)

@JsonClass(generateAdapter = true)
data class VercelDeployResponse(
    val id: String = "",
    val url: String = "",
    val readyState: String = ""
)

interface VercelApiService {
    @POST("v13/deployments")
    suspend fun createDeployment(
        @Header("Authorization") bearer: String,
        @Body request: VercelDeployRequest
    ): VercelDeployResponse

    @GET("v13/deployments/{id}")
    suspend fun getDeploymentStatus(
        @Header("Authorization") bearer: String,
        @Path("id") id: String
    ): VercelDeployResponse
}

data class GitHubExportResult(
    val repoFullName: String,
    val fileHtmlUrl: String,
    val commitSha: String
)

data class VercelDeployResult(
    val deploymentId: String,
    val deploymentUrl: String,
    val state: String
)

class DevOpsIntegrationsRepository {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val githubApi: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }

    private val vercelApi: VercelApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.vercel.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(VercelApiService::class.java)
    }

    suspend fun exportToGitHub(
        token: String,
        repoInput: String,
        filePath: String,
        codeContent: String,
        commitMessage: String
    ): Result<GitHubExportResult> = runCatching {
        val cleanToken = token.trim()
        require(cleanToken.isNotBlank()) { "Configura tu Token de GitHub en Seguridad e Integraciones." }
        val bearer = "Bearer $cleanToken"

        val parts = repoInput.trim().split("/").filter { it.isNotBlank() }
        val (owner, repo) = when (parts.size) {
            2 -> parts[0] to parts[1]
            1 -> {
                val user = githubApi.getAuthenticatedUser(bearer)
                user.login to parts[0]
            }
            else -> throw IllegalArgumentException("Usa el formato 'propietario/repositorio' o nombre de repo.")
        }

        // Ensure repository exists (create private repo automatically if 404 on getFileMeta/repo)
        val cleanPath = filePath.trim().trimStart('/').ifBlank { "index.html" }
        val existingSha = try {
            githubApi.getFileMeta(bearer, owner, repo, cleanPath).sha
        } catch (e: HttpException) {
            if (e.code() == 404) {
                // Check if repo itself needs creation
                runCatching {
                    githubApi.createRepo(bearer, CreateGitHubRepoRequest(name = repo))
                }
                null
            } else throw e
        }

        val encoded = Base64.encodeToString(codeContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val response = githubApi.putFileContent(
            bearer = bearer,
            owner = owner,
            repo = repo,
            path = cleanPath,
            body = GitHubPutFileRequest(
                message = commitMessage.ifBlank { "Actualización desde NE><US AI" },
                content = encoded,
                sha = existingSha
            )
        )

        GitHubExportResult(
            repoFullName = "$owner/$repo",
            fileHtmlUrl = response.content?.htmlUrl ?: "https://github.com/$owner/$repo/blob/main/$cleanPath",
            commitSha = response.commit?.sha?.take(7) ?: "main"
        )
    }

    suspend fun deployToVercel(
        token: String,
        projectName: String,
        fileName: String,
        codeContent: String
    ): Result<VercelDeployResult> = runCatching {
        val cleanToken = token.trim()
        require(cleanToken.isNotBlank()) { "Configura tu Token de Vercel en Seguridad e Integraciones." }
        val bearer = "Bearer $cleanToken"
        val sanitizedProject = projectName.lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .trim('-')
            .ifBlank { "nexus-ai-preview" }
            .take(64)

        val targetFile = fileName.trim().trimStart('/').ifBlank { "index.html" }
        val files = mutableListOf(
            VercelInlineFileDto(file = targetFile, data = codeContent)
        )
        if (targetFile != "index.html") {
            // Ensure Vercel static preview always serves an entry page
            files.add(
                VercelInlineFileDto(
                    file = "index.html",
                    data = "<!DOCTYPE html><html><body style='background:#000;color:#fff;font-family:monospace;padding:24px'><h2>NE><US AI Artifact: $targetFile</h2><pre>${
                        codeContent.replace("<", "&lt;").replace(">", "&gt;")
                    }</pre></body></html>"
                )
            )
        }

        val created = vercelApi.createDeployment(
            bearer = bearer,
            request = VercelDeployRequest(
                name = sanitizedProject,
                files = files,
                target = "production"
            )
        )
        val finalStatus = runCatching {
            vercelApi.getDeploymentStatus(bearer, created.id)
        }.getOrDefault(created)

        val normalizedUrl = finalStatus.url.let {
            if (it.startsWith("http")) it else "https://$it"
        }

        VercelDeployResult(
            deploymentId = finalStatus.id,
            deploymentUrl = normalizedUrl,
            state = finalStatus.readyState.ifBlank { "READY" }
        )
    }

    suspend fun exportMultiFileToGitHub(
        token: String,
        repoInput: String,
        files: Map<String, String>,
        commitMessage: String
    ): Result<GitHubExportResult> = runCatching {
        require(files.isNotEmpty()) { "No hay archivos en el proyecto para exportar." }
        var lastResult: GitHubExportResult? = null
        files.entries.forEach { (path, content) ->
            val res = exportToGitHub(
                token = token,
                repoInput = repoInput,
                filePath = path,
                codeContent = content,
                commitMessage = commitMessage
            ).getOrThrow()
            lastResult = res
        }
        lastResult!!
    }

    suspend fun deployMultiFileToVercel(
        token: String,
        projectName: String,
        files: Map<String, String>,
        fallbackPreviewHtml: String
    ): Result<VercelDeployResult> = runCatching {
        val cleanToken = token.trim()
        require(cleanToken.isNotBlank()) { "Configura tu Token de Vercel en Ajustes." }
        val bearer = "Bearer $cleanToken"
        val sanitizedProject = projectName.lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .trim('-')
            .ifBlank { "nexus-ai-preview" }
            .take(64)

        val inlineFiles = files.entries.map { (path, content) ->
            VercelInlineFileDto(file = path.trimStart('/'), data = content)
        }.toMutableList()
        if (inlineFiles.none { it.file.equals("index.html", ignoreCase = true) }) {
            inlineFiles.add(VercelInlineFileDto(file = "index.html", data = fallbackPreviewHtml))
        }

        val created = vercelApi.createDeployment(
            bearer = bearer,
            request = VercelDeployRequest(
                name = sanitizedProject,
                files = inlineFiles,
                target = "production"
            )
        )
        val finalStatus = runCatching {
            vercelApi.getDeploymentStatus(bearer, created.id)
        }.getOrDefault(created)

        val normalizedUrl = finalStatus.url.let {
            if (it.startsWith("http")) it else "https://$it"
        }

        VercelDeployResult(
            deploymentId = finalStatus.id,
            deploymentUrl = normalizedUrl,
            state = finalStatus.readyState.ifBlank { "READY" }
        )
    }

    suspend fun sendSlackNotification(
        webhookUrl: String,
        title: String,
        message: String,
        linkUrl: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = webhookUrl.trim()
            validateSafeWebhookUrl(cleanUrl)
            val escapedTitle = escapeJson(title)
            val escapedMessage = escapeJson(message)
            val linkSuffix = if (!linkUrl.isNullOrBlank()) "\\n🔗 <${escapeJson(linkUrl)}|Ver recurso>" else ""
            val jsonPayload = """{"text":"*$escapedTitle*\n$escapedMessage$linkSuffix"}"""
            val body = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(cleanUrl).post(body).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Slack respondió con código HTTP ${resp.code}")
                }
            }
        }
    }

    private fun validateSafeWebhookUrl(rawUrl: String) {
        require(rawUrl.isNotBlank()) { "Configura tu Slack Webhook URL primero." }
        val parsed = URL(rawUrl)
        require(parsed.protocol.equals("https", ignoreCase = true)) {
            "El Webhook de Slack debe usar HTTPS."
        }
        val host = parsed.host.lowercase()
        require(host.isNotBlank() && host != "localhost" && host != "127.0.0.1") {
            "Host de Webhook inválido."
        }
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
        if (addr != null) {
            require(!addr.isLoopbackAddress && !addr.isSiteLocalAddress && !addr.isLinkLocalAddress) {
                "No se permiten direcciones locales o privadas para webhooks."
            }
        }
    }

    private fun escapeJson(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
    }
}
