package com.example.data.integrations

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Generates genuine Android Binary XML (AXML) for AndroidManifest.xml so Android's
 * PackageParser and PackageInstaller can parse and install generated APKs without error.
 */
object AxmlEncoder {

    private const val RES_XML_TYPE: Short = 0x0003
    private const val RES_STRING_POOL_TYPE: Short = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE: Short = 0x0180
    private const val RES_XML_START_NAMESPACE_TYPE: Short = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE: Short = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE: Short = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE: Short = 0x0103

    private const val TYPE_STRING: Byte = 0x03
    private const val TYPE_INT_DEC: Byte = 0x10
    private const val TYPE_INT_BOOLEAN: Byte = 0x12

    private const val ANDROID_NS_PREFIX = "android"
    private const val ANDROID_NS_URI = "http://schemas.android.com/apk/res/android"

    fun encodeManifest(
        packageName: String,
        appLabel: String,
        versionCode: Int,
        versionName: String,
        activityClassName: String = "com.nexusai.host.MainActivity",
        minSdkVersion: Int = 24,
        targetSdkVersion: Int = 34
    ): ByteArray {
        // Attributes that map to android.R.attr resource IDs MUST come first in the string pool,
        // sorted ascending by their Android framework attribute resource ID.
        val resourceAttrs = listOf(
            android.R.attr.label to "label",
            android.R.attr.name to "name",
            android.R.attr.exported to "exported",
            android.R.attr.minSdkVersion to "minSdkVersion",
            android.R.attr.versionCode to "versionCode",
            android.R.attr.versionName to "versionName",
            android.R.attr.targetSdkVersion to "targetSdkVersion",
            android.R.attr.hardwareAccelerated to "hardwareAccelerated"
        ).sortedBy { it.first }

        val strings = mutableListOf<String>()
        val stringIndices = LinkedHashMap<String, Int>()
        fun intern(value: String): Int {
            return stringIndices.getOrPut(value) {
                val idx = strings.size
                strings.add(value)
                idx
            }
        }

        resourceAttrs.forEach { (_, name) -> intern(name) }

        val nsPrefixIdx = intern(ANDROID_NS_PREFIX)
        val nsUriIdx = intern(ANDROID_NS_URI)
        val pkgAttrNameIdx = intern("package")
        val pkgValueIdx = intern(packageName)
        val verNameValIdx = intern(versionName)
        val appLabelValIdx = intern(appLabel)
        val internetPermIdx = intern("android.permission.INTERNET")
        val activityValIdx = intern(activityClassName)
        val mainActionValIdx = intern("android.intent.action.MAIN")
        val launcherCatValIdx = intern("android.intent.category.LAUNCHER")

        val tagManifest = intern("manifest")
        val tagUsesSdk = intern("uses-sdk")
        val tagUsesPerm = intern("uses-permission")
        val tagApplication = intern("application")
        val tagActivity = intern("activity")
        val tagIntentFilter = intern("intent-filter")
        val tagAction = intern("action")
        val tagCategory = intern("category")

        val attrLabel = intern("label")
        val attrName = intern("name")
        val attrExported = intern("exported")
        val attrMinSdk = intern("minSdkVersion")
        val attrVersionCode = intern("versionCode")
        val attrVersionName = intern("versionName")
        val attrTargetSdk = intern("targetSdkVersion")
        val attrHwAccel = intern("hardwareAccelerated")

        val stringPoolChunk = buildUtf16StringPool(strings)
        val resourceMapChunk = buildResourceMap(resourceAttrs.map { it.first })

        val xmlEvents = ByteArrayOutputStream()
        var line = 2

        // Namespace start
        xmlEvents.write(namespaceChunk(RES_XML_START_NAMESPACE_TYPE, line++, nsPrefixIdx, nsUriIdx))

        // <manifest>
        xmlEvents.write(
            startElementChunk(
                lineNumber = line++,
                nameIdx = tagManifest,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrVersionCode, -1, TYPE_INT_DEC, versionCode),
                    AxmlAttr(nsUriIdx, attrVersionName, verNameValIdx, TYPE_STRING, verNameValIdx),
                    AxmlAttr(-1, pkgAttrNameIdx, pkgValueIdx, TYPE_STRING, pkgValueIdx)
                )
            )
        )

        // <uses-sdk />
        xmlEvents.write(
            startElementChunk(
                lineNumber = line,
                nameIdx = tagUsesSdk,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrMinSdk, -1, TYPE_INT_DEC, minSdkVersion),
                    AxmlAttr(nsUriIdx, attrTargetSdk, -1, TYPE_INT_DEC, targetSdkVersion)
                )
            )
        )
        xmlEvents.write(endElementChunk(line++, tagUsesSdk))

        // <uses-permission android:name="android.permission.INTERNET" />
        xmlEvents.write(
            startElementChunk(
                lineNumber = line,
                nameIdx = tagUsesPerm,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrName, internetPermIdx, TYPE_STRING, internetPermIdx)
                )
            )
        )
        xmlEvents.write(endElementChunk(line++, tagUsesPerm))

        // <application>
        xmlEvents.write(
            startElementChunk(
                lineNumber = line++,
                nameIdx = tagApplication,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrLabel, appLabelValIdx, TYPE_STRING, appLabelValIdx),
                    AxmlAttr(nsUriIdx, attrHwAccel, -1, TYPE_INT_BOOLEAN, -1)
                )
            )
        )

        // <activity>
        xmlEvents.write(
            startElementChunk(
                lineNumber = line++,
                nameIdx = tagActivity,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrName, activityValIdx, TYPE_STRING, activityValIdx),
                    AxmlAttr(nsUriIdx, attrExported, -1, TYPE_INT_BOOLEAN, -1)
                )
            )
        )

        // <intent-filter>
        xmlEvents.write(startElementChunk(line++, tagIntentFilter, emptyList()))

        // <action android:name="android.intent.action.MAIN" />
        xmlEvents.write(
            startElementChunk(
                lineNumber = line,
                nameIdx = tagAction,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrName, mainActionValIdx, TYPE_STRING, mainActionValIdx)
                )
            )
        )
        xmlEvents.write(endElementChunk(line++, tagAction))

        // <category android:name="android.intent.category.LAUNCHER" />
        xmlEvents.write(
            startElementChunk(
                lineNumber = line,
                nameIdx = tagCategory,
                attrs = listOf(
                    AxmlAttr(nsUriIdx, attrName, launcherCatValIdx, TYPE_STRING, launcherCatValIdx)
                )
            )
        )
        xmlEvents.write(endElementChunk(line++, tagCategory))

        // </intent-filter>
        xmlEvents.write(endElementChunk(line++, tagIntentFilter))
        // </activity>
        xmlEvents.write(endElementChunk(line++, tagActivity))
        // </application>
        xmlEvents.write(endElementChunk(line++, tagApplication))
        // </manifest>
        xmlEvents.write(endElementChunk(line++, tagManifest))
        // Namespace end
        xmlEvents.write(namespaceChunk(RES_XML_END_NAMESPACE_TYPE, line, nsPrefixIdx, nsUriIdx))

        val eventsBytes = xmlEvents.toByteArray()
        val totalSize = 8 + stringPoolChunk.size + resourceMapChunk.size + eventsBytes.size
        return leBuffer(totalSize).apply {
            putShort(RES_XML_TYPE)
            putShort(8)
            putInt(totalSize)
            put(stringPoolChunk)
            put(resourceMapChunk)
            put(eventsBytes)
        }.array()
    }

    private data class AxmlAttr(
        val nsIdx: Int,
        val nameIdx: Int,
        val rawValueIdx: Int,
        val dataType: Byte,
        val data: Int
    )

    private fun buildUtf16StringPool(strings: List<String>): ByteArray {
        val stringData = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)

        strings.forEachIndexed { idx, s ->
            offsets[idx] = stringData.size()
            val len = s.length
            // UTF-16LE char length (1-short for < 0x8000 chars)
            stringData.write(len and 0xFF)
            stringData.write((len ushr 8) and 0xFF)
            for (ch in s) {
                val code = ch.code
                stringData.write(code and 0xFF)
                stringData.write((code ushr 8) and 0xFF)
            }
            // Null terminator
            stringData.write(0)
            stringData.write(0)
        }

        while (stringData.size() % 4 != 0) {
            stringData.write(0)
        }

        val rawStringBytes = stringData.toByteArray()
        val headerSize = 28
        val stringsStart = headerSize + strings.size * 4
        val totalSize = stringsStart + rawStringBytes.size

        return leBuffer(totalSize).apply {
            putShort(RES_STRING_POOL_TYPE)
            putShort(headerSize.toShort())
            putInt(totalSize)
            putInt(strings.size) // stringCount
            putInt(0)            // styleCount
            putInt(0)            // flags (0 = UTF-16LE)
            putInt(stringsStart)
            putInt(0)            // stylesStart
            offsets.forEach { putInt(it) }
            put(rawStringBytes)
        }.array()
    }

    private fun buildResourceMap(resourceIds: List<Int>): ByteArray {
        val totalSize = 8 + resourceIds.size * 4
        return leBuffer(totalSize).apply {
            putShort(RES_XML_RESOURCE_MAP_TYPE)
            putShort(8)
            putInt(totalSize)
            resourceIds.forEach { putInt(it) }
        }.array()
    }

    private fun namespaceChunk(type: Short, lineNumber: Int, prefixIdx: Int, uriIdx: Int): ByteArray {
        val size = 24
        return leBuffer(size).apply {
            putShort(type)
            putShort(16)
            putInt(size)
            putInt(lineNumber)
            putInt(-1)
            putInt(prefixIdx)
            putInt(uriIdx)
        }.array()
    }

    private fun startElementChunk(
        lineNumber: Int,
        nameIdx: Int,
        attrs: List<AxmlAttr>
    ): ByteArray {
        val size = 36 + attrs.size * 20
        return leBuffer(size).apply {
            putShort(RES_XML_START_ELEMENT_TYPE)
            putShort(16)
            putInt(size)
            putInt(lineNumber)
            putInt(-1)
            putInt(-1) // ns
            putInt(nameIdx)
            putShort(20) // attributeStart
            putShort(20) // attributeSize
            putShort(attrs.size.toShort())
            putShort(0) // idIndex
            putShort(0) // classIndex
            putShort(0) // styleIndex
            attrs.forEach { attr ->
                putInt(attr.nsIdx)
                putInt(attr.nameIdx)
                putInt(attr.rawValueIdx)
                putShort(8) // TypedValue.size
                put(0)      // TypedValue.res0
                put(attr.dataType)
                putInt(attr.data)
            }
        }.array()
    }

    private fun endElementChunk(lineNumber: Int, nameIdx: Int): ByteArray {
        val size = 24
        return leBuffer(size).apply {
            putShort(RES_XML_END_ELEMENT_TYPE)
            putShort(16)
            putInt(size)
            putInt(lineNumber)
            putInt(-1)
            putInt(-1)
            putInt(nameIdx)
        }.array()
    }

    private fun leBuffer(capacity: Int): ByteBuffer =
        ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN)

    fun encodeEmptyResourceTable(packageName: String): ByteArray {
        val tableHeaderSize = 12
        val emptyPoolSize = 28
        val pkgHeaderSize = 288
        val pkgTotalSize = pkgHeaderSize + emptyPoolSize * 2
        val totalSize = tableHeaderSize + emptyPoolSize + pkgTotalSize

        fun ByteBuffer.putEmptyStringPool() {
            putShort(RES_STRING_POOL_TYPE)
            putShort(emptyPoolSize.toShort())
            putInt(emptyPoolSize)
            putInt(0) // stringCount
            putInt(0) // styleCount
            putInt(0) // flags
            putInt(0) // stringsStart
            putInt(0) // stylesStart
        }

        return leBuffer(totalSize).apply {
            // ResTable_header
            putShort(0x0002) // RES_TABLE_TYPE
            putShort(tableHeaderSize.toShort())
            putInt(totalSize)
            putInt(1) // packageCount

            // Global empty string pool
            putEmptyStringPool()

            // ResTable_package
            putShort(0x0200) // RES_TABLE_PACKAGE_TYPE
            putShort(pkgHeaderSize.toShort())
            putInt(pkgTotalSize)
            putInt(0x7f) // id
            val nameChars = packageName.take(127)
            for (i in 0 until 128) {
                val ch = if (i < nameChars.length) nameChars[i].code else 0
                putShort(ch.toShort())
            }
            putInt(pkgHeaderSize) // typeStrings offset from package chunk start
            putInt(0)             // lastPublicType
            putInt(pkgHeaderSize + emptyPoolSize) // keyStrings offset
            putInt(0)             // lastPublicKey
            putInt(0)             // typeIdOffset

            // Type strings pool & Key strings pool
            putEmptyStringPool()
            putEmptyStringPool()
        }.array()
    }
}
