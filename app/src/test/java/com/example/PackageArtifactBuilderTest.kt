package com.example

import com.example.data.integrations.ArtifactFormat
import com.example.data.integrations.PackageArtifactBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.jar.JarFile
import java.util.zip.Adler32

class PackageArtifactBuilderTest {

    @Test
    fun generatedApkPassesStructureAndOfficialAndroidTools() {
        val tempDir = File.createTempFile("nexus_apk_test", "").apply {
            delete()
            mkdirs()
        }
        val keystoreDir = File(tempDir, "keystore")
        val built = PackageArtifactBuilder.buildArtifactBytes(
            projectName = "Futbol Live",
            slug = "futbol_live",
            packageId = "com.nexusai.futbol_live",
            cleanLang = "html",
            version = 1L,
            code = "<!DOCTYPE html><html><body><h1>Hola</h1></body></html>",
            format = ArtifactFormat.APK,
            keystoreDir = keystoreDir
        )

        val apkFile = File(tempDir, "futbol_live_v1.apk").apply { writeBytes(built.bytes) }
        assertTrue(apkFile.length() > 1000)

        // Check APK Sig Block 42 magic
        val contentStr = built.bytes.toString(Charsets.ISO_8859_1)
        assertTrue("Missing APK Sig Block 42", contentStr.contains("APK Sig Block 42"))

        // Check JAR v1 signatures and DEX/AXML headers
        JarFile(apkFile, true).use { jar ->
            val manifestEntry = jar.getJarEntry("AndroidManifest.xml")
            val dexEntry = jar.getJarEntry("classes.dex")
            val htmlEntry = jar.getJarEntry("assets/www/index.html")
            assertTrue(manifestEntry != null)
            assertTrue(dexEntry != null)
            assertTrue(htmlEntry != null)

            val manifestBytes = jar.getInputStream(manifestEntry).readBytes()
            val dexBytes = jar.getInputStream(dexEntry).readBytes()
            val htmlBytes = jar.getInputStream(htmlEntry).readBytes()
            assertTrue(htmlBytes.isNotEmpty())

            // Verify binary AXML magic: 0x0003 type, 0x0008 headerSize
            val axmlBuf = ByteBuffer.wrap(manifestBytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(0x0003.toShort(), axmlBuf.getShort(0))
            assertEquals(0x0008.toShort(), axmlBuf.getShort(2))
            assertEquals(manifestBytes.size, axmlBuf.getInt(4))

            // Verify DEX magic, SHA-1 signature, and Adler32 checksum
            assertEquals("dex\n035\u0000", String(dexBytes, 0, 8, Charsets.US_ASCII))
            val expectedSha1 = MessageDigest.getInstance("SHA-1").apply {
                update(dexBytes, 32, dexBytes.size - 32)
            }.digest()
            assertTrue(expectedSha1.contentEquals(dexBytes.copyOfRange(12, 32)))
            val expectedAdler = Adler32().apply {
                update(dexBytes, 12, dexBytes.size - 12)
            }.value.toInt()
            val actualAdler = ByteBuffer.wrap(dexBytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).getInt()
            assertEquals(expectedAdler, actualAdler)

            // Verify JAR v1 entry signature verification succeeded on read
            assertTrue("Expected JarEntry certificates", manifestEntry!!.certificates?.isNotEmpty() == true)
        }

        // Verify with official Android SDK build-tools (aapt2 + apksigner + dexdump)
        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
        assertTrue("ANDROID_SDK_ROOT not set in test env", !sdkRoot.isNullOrBlank())
        val buildToolsRoot = File(sdkRoot!!, "build-tools")
        val latestBuildTools = buildToolsRoot.listFiles()?.sortedByDescending { it.name }?.firstOrNull()
        assertTrue("No build-tools found under $buildToolsRoot", latestBuildTools != null)

        val aapt2 = File(latestBuildTools!!, "aapt2")
        assertTrue("aapt2 missing at $aapt2", aapt2.exists())
        run {
            val proc = ProcessBuilder(aapt2.absolutePath, "dump", "badging", apkFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().readText()
            val exit = proc.waitFor()
            assertEquals("aapt2 dump badging failed:\n$output", 0, exit)
            assertTrue("Missing package name in aapt2 output:\n$output", output.contains("com.nexusai.futbol_live"))
            assertTrue("Missing launchable-activity in aapt2 output:\n$output", output.contains("launchable-activity"))
        }

        val apksigner = File(latestBuildTools, "apksigner")
        assertTrue("apksigner missing at $apksigner", apksigner.exists())
        run {
            val proc = ProcessBuilder(apksigner.absolutePath, "verify", "--verbose", apkFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().readText()
            val exit = proc.waitFor()
            assertEquals("apksigner verify failed:\n$output", 0, exit)
            assertTrue("Expected v2 verification in apksigner output:\n$output", output.contains("Verified using v2 scheme (APK Signature Scheme v2): true"))
        }

        val dexdump = File(latestBuildTools, "dexdump")
        assertTrue("dexdump missing at $dexdump", dexdump.exists())
        run {
            val dexTemp = File(tempDir, "classes.dex").apply {
                JarFile(apkFile).use { j -> writeBytes(j.getInputStream(j.getJarEntry("classes.dex")).readBytes()) }
            }
            val proc = ProcessBuilder(dexdump.absolutePath, "-c", dexTemp.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().readText()
            val exit = proc.waitFor()
            assertEquals("dexdump verification failed:\n$output", 0, exit)
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun generatedAabContainsValidBundleStructure() {
        val tempDir = File.createTempFile("nexus_aab_test", "").apply {
            delete()
            mkdirs()
        }
        val built = PackageArtifactBuilder.buildArtifactBytes(
            projectName = "Mi App",
            slug = "mi_app",
            packageId = "com.nexusai.mi_app",
            cleanLang = "html",
            version = 2L,
            code = "<html><body>OK</body></html>",
            format = ArtifactFormat.AAB,
            keystoreDir = File(tempDir, "keystore")
        )
        val aabFile = File(tempDir, "mi_app_v2.aab").apply { writeBytes(built.bytes) }
        JarFile(aabFile, true).use { jar ->
            assertTrue(jar.getJarEntry("BundleConfig.pb") != null)
            assertTrue(jar.getJarEntry("base/manifest/AndroidManifest.xml") != null)
            assertTrue(jar.getJarEntry("base/dex/classes.dex") != null)
            assertTrue(jar.getJarEntry("base/assets/www/index.html") != null)
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun generatedMultiFileZipAndApkIncludeExtraFiles() {
        val tempDir = File.createTempFile("nexus_multifile_pkg", "").apply {
            delete()
            mkdirs()
        }
        val extra = mapOf(
            "src/App.tsx" to "export default function App() { return <h1>Multi</h1>; }",
            "supabase/schema.sql" to "create table users (id uuid primary key);"
        )

        val builtZip = PackageArtifactBuilder.buildArtifactBytes(
            projectName = "FullStack App",
            slug = "fullstack_app",
            packageId = "com.nexusai.fullstack_app",
            cleanLang = "tsx",
            version = 3L,
            code = extra.getValue("src/App.tsx"),
            format = ArtifactFormat.ZIP,
            keystoreDir = File(tempDir, "keystore"),
            extraFiles = extra
        )
        val zipFile = File(tempDir, "fullstack_v3.zip").apply { writeBytes(builtZip.bytes) }
        JarFile(zipFile, false).use { jar ->
            assertTrue(jar.getJarEntry("src/App.tsx") != null)
            assertTrue(jar.getJarEntry("supabase/schema.sql") != null)
        }

        val builtApk = PackageArtifactBuilder.buildArtifactBytes(
            projectName = "FullStack App",
            slug = "fullstack_app",
            packageId = "com.nexusai.fullstack_app",
            cleanLang = "tsx",
            version = 3L,
            code = "<!DOCTYPE html><html><body>OK</body></html>",
            format = ArtifactFormat.APK,
            keystoreDir = File(tempDir, "keystore"),
            extraFiles = extra
        )
        val apkFile = File(tempDir, "fullstack_v3.apk").apply { writeBytes(builtApk.bytes) }
        JarFile(apkFile, true).use { jar ->
            val tsxEntry = jar.getJarEntry("assets/src/src/App.tsx")
            val sqlEntry = jar.getJarEntry("assets/src/supabase/schema.sql")
            assertTrue(tsxEntry != null)
            assertTrue(sqlEntry != null)
            // Read entry streams so JarFile verifies v1 signatures on extraFiles too
            assertTrue(jar.getInputStream(tsxEntry).readBytes().isNotEmpty())
            assertTrue(jar.getInputStream(sqlEntry).readBytes().isNotEmpty())
        }
        tempDir.deleteRecursively()
    }
}
