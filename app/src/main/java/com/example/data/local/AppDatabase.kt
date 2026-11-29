package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SpaceEntity::class,
        CachedThreadEntity::class,
        CachedMessageEntity::class,
        CachedProjectEntity::class,
        CachedRevisionEntity::class,
        EssentialKnowledgeEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun offlineDao(): OfflineDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `spaces` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `customInstructions` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `cached_threads` ADD COLUMN `spaceId` TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "nexus_ai_offline.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        suspend fun ensureSeededEssentialKnowledge(dao: OfflineDao) {
            if (dao.countEssentialKnowledge() > 0) return
            dao.insertEssentialKnowledge(
                listOf(
                    EssentialKnowledgeEntity(
                        id = "ek_e2ee",
                        category = "Seguridad",
                        title = "Protocolo E2EE AES-256-GCM + PBKDF2",
                        summary = "Cada hilo y proyecto de código se cifra localmente con AES-GCM de 256 bits (IV aleatorio de 96 bits y etiqueta de autenticación de 128 bits) antes de sincronizarse con Firestore.",
                        codeSnippet = "Cipher.getInstance(\"AES/GCM/NoPadding\")\n// IV 12 bytes + Tag 128 bits + PBKDF2 100k iteraciones",
                        tags = "cifrado,aes,seguridad,offline"
                    ),
                    EssentialKnowledgeEntity(
                        id = "ek_totp",
                        category = "Seguridad",
                        title = "Autenticación 2FA TOTP (RFC 6238)",
                        summary = "Los códigos de 6 dígitos rotan cada 30 segundos usando HMAC-SHA1 sobre el contador temporal UNIX, compatibles con aplicaciones autenticadoras estándar.",
                        codeSnippet = "counter = (epochSeconds / 30L)\nOTP = truncate(HMAC_SHA1(secret, counter)) % 1_000_000",
                        tags = "2fa,totp,autenticacion"
                    ),
                    EssentialKnowledgeEntity(
                        id = "ek_data_stats",
                        category = "Análisis de Datos",
                        title = "Fórmulas Rápidas de Análisis y Anomalías",
                        summary = "Para detectar valores atípicos en series temporales sin conexión, calcula Z-score = (x - μ) / σ; valores |Z| > 2.5 indican anomalías significativas.",
                        codeSnippet = "val mean = values.average()\nval std = sqrt(values.map { (it - mean).pow(2) }.average())\nval zScore = (x - mean) / std",
                        tags = "datos,estadistica,z-score,series"
                    ),
                    EssentialKnowledgeEntity(
                        id = "ek_vercel_gh",
                        category = "DevOps",
                        title = "Flujo GitHub -> Versiones -> Vercel -> Slack",
                        summary = "1) Guarda una instantánea de versión (v1.x.x). 2) Exporta el archivo a GitHub vía API Contents PUT. 3) Despliega en Vercel v13/deployments. 4) Envía alerta por Slack Webhook.",
                        codeSnippet = "PUT /repos/{owner}/{repo}/contents/{path}\nPOST https://api.vercel.com/v13/deployments\nPOST https://hooks.slack.com/services/...",
                        tags = "github,vercel,slack,devops"
                    ),
                    EssentialKnowledgeEntity(
                        id = "ek_html_preview",
                        category = "Código",
                        title = "Plantilla Full-Stack React / HTML5 en NE><US",
                        summary = "Crea proyectos multipantalla con React/JSX, CSS, SQL para Supabase o HTML5 autónomo con vista previa interactiva e inspección visual.",
                        codeSnippet = "export default function App() {\n  return <main>NE><US Full-Stack Studio</main>;\n}",
                        tags = "html,react,supabase,preview,codigo"
                    )
                )
            )
        }
    }
}
