package com.example.data.integrations

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Adler32

/**
 * Generates a valid Dalvik Executable (classes.dex, format 035) containing
 * com.nexusai.host.MainActivity which opens assets/www/index.html inside a native WebView.
 */
object DexEncoder {

    private const val HEADER_SIZE = 0x70
    private const val ENDIAN_CONSTANT = 0x12345678
    private const val NO_INDEX = -1

    private const val ACC_PUBLIC = 0x0001
    private const val ACC_CONSTRUCTOR = 0x10000

    private const val TYPE_HEADER_ITEM: Short = 0x0000
    private const val TYPE_STRING_ID_ITEM: Short = 0x0001
    private const val TYPE_TYPE_ID_ITEM: Short = 0x0002
    private const val TYPE_PROTO_ID_ITEM: Short = 0x0003
    private const val TYPE_METHOD_ID_ITEM: Short = 0x0005
    private const val TYPE_CLASS_DEF_ITEM: Short = 0x0006
    private const val TYPE_MAP_LIST: Short = 0x1000
    private const val TYPE_TYPE_LIST: Short = 0x1001
    private const val TYPE_CLASS_DATA_ITEM: Short = 0x2000
    private const val TYPE_CODE_ITEM: Short = 0x2001
    private const val TYPE_STRING_DATA_ITEM: Short = 0x2002

    private data class ProtoSpec(
        val shorty: String,
        val returnType: String,
        val params: List<String>
    )

    private data class MethodSpec(
        val classType: String,
        val name: String,
        val proto: ProtoSpec
    )

    fun buildWebViewHostDex(assetUrl: String = "file:///android_asset/www/index.html"): ByteArray {
        val protoVoid = ProtoSpec("V", "V", emptyList())
        val protoGetSettings = ProtoSpec("L", "Landroid/webkit/WebSettings;", emptyList())
        val protoContextVoid = ProtoSpec("VL", "V", listOf("Landroid/content/Context;"))
        val protoBundleVoid = ProtoSpec("VL", "V", listOf("Landroid/os/Bundle;"))
        val protoViewVoid = ProtoSpec("VL", "V", listOf("Landroid/view/View;"))
        val protoStringVoid = ProtoSpec("VL", "V", listOf("Ljava/lang/String;"))
        val protoBoolVoid = ProtoSpec("VZ", "V", listOf("Z"))

        val protosUnsorted = listOf(
            protoVoid,
            protoGetSettings,
            protoContextVoid,
            protoBundleVoid,
            protoViewVoid,
            protoStringVoid,
            protoBoolVoid
        )

        val mActivityInit = MethodSpec("Landroid/app/Activity;", "<init>", protoVoid)
        val mActivityOnCreate = MethodSpec("Landroid/app/Activity;", "onCreate", protoBundleVoid)
        val mActivitySetContentView = MethodSpec("Landroid/app/Activity;", "setContentView", protoViewVoid)
        val mSettingsSetDomStorage = MethodSpec("Landroid/webkit/WebSettings;", "setDomStorageEnabled", protoBoolVoid)
        val mSettingsSetJs = MethodSpec("Landroid/webkit/WebSettings;", "setJavaScriptEnabled", protoBoolVoid)
        val mWebViewInit = MethodSpec("Landroid/webkit/WebView;", "<init>", protoContextVoid)
        val mWebViewGetSettings = MethodSpec("Landroid/webkit/WebView;", "getSettings", protoGetSettings)
        val mWebViewLoadUrl = MethodSpec("Landroid/webkit/WebView;", "loadUrl", protoStringVoid)
        val mMainInit = MethodSpec("Lcom/nexusai/host/MainActivity;", "<init>", protoVoid)
        val mMainOnCreate = MethodSpec("Lcom/nexusai/host/MainActivity;", "onCreate", protoBundleVoid)

        val methodsUnsorted = listOf(
            mActivityInit,
            mActivityOnCreate,
            mActivitySetContentView,
            mSettingsSetDomStorage,
            mSettingsSetJs,
            mWebViewInit,
            mWebViewGetSettings,
            mWebViewLoadUrl,
            mMainInit,
            mMainOnCreate
        )

        val typesUnsorted = listOf(
            "Landroid/app/Activity;",
            "Landroid/content/Context;",
            "Landroid/os/Bundle;",
            "Landroid/view/View;",
            "Landroid/webkit/WebSettings;",
            "Landroid/webkit/WebView;",
            "Lcom/nexusai/host/MainActivity;",
            "Ljava/lang/String;",
            "V",
            "Z"
        )

        val rawStrings = (
            typesUnsorted +
                protosUnsorted.map { it.shorty } +
                methodsUnsorted.map { it.name } +
                listOf(assetUrl)
            ).distinct().sorted()

        val strIdx = rawStrings.withIndex().associate { it.value to it.index }

        val sortedTypes = typesUnsorted.sortedBy { strIdx.getValue(it) }
        val typeIdx = sortedTypes.withIndex().associate { it.value to it.index }

        val sortedProtos = protosUnsorted.sortedWith(
            compareBy<ProtoSpec> { typeIdx.getValue(it.returnType) }
                .thenComparator { a, b ->
                    val min = minOf(a.params.size, b.params.size)
                    for (i in 0 until min) {
                        val cmp = typeIdx.getValue(a.params[i]).compareTo(typeIdx.getValue(b.params[i]))
                        if (cmp != 0) return@thenComparator cmp
                    }
                    a.params.size.compareTo(b.params.size)
                }
        )
        val protoIdx = sortedProtos.withIndex().associate { it.value to it.index }

        val sortedMethods = methodsUnsorted.sortedWith(
            compareBy<MethodSpec>(
                { typeIdx.getValue(it.classType) },
                { strIdx.getValue(it.name) },
                { protoIdx.getValue(it.proto) }
            )
        )
        val methodIdx = sortedMethods.withIndex().associate { it.value to it.index }

        // Layout offsets before data section
        val stringIdsOff = HEADER_SIZE
        val typeIdsOff = stringIdsOff + rawStrings.size * 4
        val protoIdsOff = typeIdsOff + sortedTypes.size * 4
        val methodIdsOff = protoIdsOff + sortedProtos.size * 12
        val classDefsOff = methodIdsOff + sortedMethods.size * 8
        val dataOff = classDefsOff + 32 // 1 class_def_item (32 bytes)

        val dataBuf = ByteArrayOutputStream()
        fun alignData4() {
            while ((dataOff + dataBuf.size()) % 4 != 0) {
                dataBuf.write(0)
            }
        }
        fun currentDataAbsOffset(): Int = dataOff + dataBuf.size()

        // 1. STRING_DATA_ITEMs
        val firstStringDataOff = currentDataAbsOffset()
        val stringDataOffsets = IntArray(rawStrings.size)
        rawStrings.forEachIndexed { idx, s ->
            stringDataOffsets[idx] = currentDataAbsOffset()
            val utf8 = s.toByteArray(Charsets.UTF_8)
            writeUleb128(dataBuf, s.length)
            dataBuf.write(utf8)
            dataBuf.write(0)
        }

        // 2. TYPE_LISTs (for non-empty proto parameter lists)
        val nonEmptyProtos = sortedProtos.filter { it.params.isNotEmpty() }
        alignData4()
        val firstTypeListOff = currentDataAbsOffset()
        val protoTypeListOffsets = mutableMapOf<ProtoSpec, Int>()
        nonEmptyProtos.forEach { proto ->
            alignData4()
            protoTypeListOffsets[proto] = currentDataAbsOffset()
            writeIntLe(dataBuf, proto.params.size)
            proto.params.forEach { p ->
                writeShortLe(dataBuf, typeIdx.getValue(p))
            }
        }

        // 3. CODE_ITEMs
        alignData4()
        val firstCodeItemOff = currentDataAbsOffset()

        // <init>()V bytecode:
        // p0 = v0 (registers=1, ins=1, outs=1)
        val initInsns = shortArrayOf(
            0x1070.toShort(),                        // invoke-direct {v0}
            methodIdx.getValue(mActivityInit).toShort(),
            0x0000.toShort(),
            0x000e.toShort()                         // return-void
        )
        val initCodeOff = currentDataAbsOffset()
        writeCodeItem(
            out = dataBuf,
            registersSize = 1,
            insSize = 1,
            outsSize = 1,
            insns = initInsns
        )

        alignData4()
        // onCreate(Bundle)V bytecode:
        // v0 = webView, v1 = webSettings / url, v2 = const 1, v3 = p0 (this), v4 = p1 (savedInstanceState)
        val onCreateInsns = shortArrayOf(
            0x206f.toShort(),                                       // invoke-super {v3, v4}
            methodIdx.getValue(mActivityOnCreate).toShort(),
            0x0043.toShort(),
            0x0022.toShort(),                                       // new-instance v0, WebView
            typeIdx.getValue("Landroid/webkit/WebView;").toShort(),
            0x2070.toShort(),                                       // invoke-direct {v0, v3}, WebView.<init>(Context)
            methodIdx.getValue(mWebViewInit).toShort(),
            0x0030.toShort(),
            0x106e.toShort(),                                       // invoke-virtual {v0}, WebView.getSettings()
            methodIdx.getValue(mWebViewGetSettings).toShort(),
            0x0000.toShort(),
            0x010c.toShort(),                                       // move-result-object v1
            0x1212.toShort(),                                       // const/4 v2, 1
            0x206e.toShort(),                                       // invoke-virtual {v1, v2}, setJavaScriptEnabled(true)
            methodIdx.getValue(mSettingsSetJs).toShort(),
            0x0021.toShort(),
            0x206e.toShort(),                                       // invoke-virtual {v1, v2}, setDomStorageEnabled(true)
            methodIdx.getValue(mSettingsSetDomStorage).toShort(),
            0x0021.toShort(),
            0x011a.toShort(),                                       // const-string v1, assetUrl
            strIdx.getValue(assetUrl).toShort(),
            0x206e.toShort(),                                       // invoke-virtual {v0, v1}, WebView.loadUrl(String)
            methodIdx.getValue(mWebViewLoadUrl).toShort(),
            0x0010.toShort(),
            0x206e.toShort(),                                       // invoke-virtual {v3, v0}, Activity.setContentView(View)
            methodIdx.getValue(mActivitySetContentView).toShort(),
            0x0003.toShort(),
            0x000e.toShort()                                        // return-void
        )
        val onCreateCodeOff = currentDataAbsOffset()
        writeCodeItem(
            out = dataBuf,
            registersSize = 5,
            insSize = 2,
            outsSize = 2,
            insns = onCreateInsns
        )

        // 4. CLASS_DATA_ITEM
        val classDataOff = currentDataAbsOffset()
        writeUleb128(dataBuf, 0) // static_fields_size
        writeUleb128(dataBuf, 0) // instance_fields_size
        writeUleb128(dataBuf, 1) // direct_methods_size
        writeUleb128(dataBuf, 1) // virtual_methods_size
        // direct method: <init>
        writeUleb128(dataBuf, methodIdx.getValue(mMainInit))
        writeUleb128(dataBuf, ACC_PUBLIC or ACC_CONSTRUCTOR)
        writeUleb128(dataBuf, initCodeOff)
        // virtual method: onCreate
        writeUleb128(dataBuf, methodIdx.getValue(mMainOnCreate))
        writeUleb128(dataBuf, ACC_PUBLIC)
        writeUleb128(dataBuf, onCreateCodeOff)

        // 5. MAP_LIST
        alignData4()
        val mapOff = currentDataAbsOffset()
        data class MapItem(val type: Short, val size: Int, val offset: Int)
        val mapItems = listOf(
            MapItem(TYPE_HEADER_ITEM, 1, 0),
            MapItem(TYPE_STRING_ID_ITEM, rawStrings.size, stringIdsOff),
            MapItem(TYPE_TYPE_ID_ITEM, sortedTypes.size, typeIdsOff),
            MapItem(TYPE_PROTO_ID_ITEM, sortedProtos.size, protoIdsOff),
            MapItem(TYPE_METHOD_ID_ITEM, sortedMethods.size, methodIdsOff),
            MapItem(TYPE_CLASS_DEF_ITEM, 1, classDefsOff),
            MapItem(TYPE_STRING_DATA_ITEM, rawStrings.size, firstStringDataOff),
            MapItem(TYPE_TYPE_LIST, nonEmptyProtos.size, firstTypeListOff),
            MapItem(TYPE_CODE_ITEM, 2, firstCodeItemOff),
            MapItem(TYPE_CLASS_DATA_ITEM, 1, classDataOff),
            MapItem(TYPE_MAP_LIST, 1, mapOff)
        )
        writeIntLe(dataBuf, mapItems.size)
        mapItems.forEach { item ->
            writeShortLe(dataBuf, item.type.toInt())
            writeShortLe(dataBuf, 0)
            writeIntLe(dataBuf, item.size)
            writeIntLe(dataBuf, item.offset)
        }

        val dataBytes = dataBuf.toByteArray()
        val dataSize = dataBytes.size
        val fileSize = dataOff + dataSize

        val out = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN)
        // Header (0x70 = 112 bytes)
        out.put("dex\n035\u0000".toByteArray(Charsets.US_ASCII))
        out.putInt(0) // checksum placeholder (offset 8)
        out.put(ByteArray(20)) // SHA-1 signature placeholder (offset 12)
        out.putInt(fileSize)
        out.putInt(HEADER_SIZE)
        out.putInt(ENDIAN_CONSTANT)
        out.putInt(0) // link_size
        out.putInt(0) // link_off
        out.putInt(mapOff)
        out.putInt(rawStrings.size)
        out.putInt(stringIdsOff)
        out.putInt(sortedTypes.size)
        out.putInt(typeIdsOff)
        out.putInt(sortedProtos.size)
        out.putInt(protoIdsOff)
        out.putInt(0) // field_ids_size
        out.putInt(0) // field_ids_off
        out.putInt(sortedMethods.size)
        out.putInt(methodIdsOff)
        out.putInt(1) // class_defs_size
        out.putInt(classDefsOff)
        out.putInt(dataSize)
        out.putInt(dataOff)

        // string_ids
        stringDataOffsets.forEach { out.putInt(it) }

        // type_ids
        sortedTypes.forEach { t -> out.putInt(strIdx.getValue(t)) }

        // proto_ids
        sortedProtos.forEach { p ->
            out.putInt(strIdx.getValue(p.shorty))
            out.putInt(typeIdx.getValue(p.returnType))
            out.putInt(protoTypeListOffsets[p] ?: 0)
        }

        // method_ids
        sortedMethods.forEach { m ->
            out.putShort(typeIdx.getValue(m.classType).toShort())
            out.putShort(protoIdx.getValue(m.proto).toShort())
            out.putInt(strIdx.getValue(m.name))
        }

        // class_def_item
        out.putInt(typeIdx.getValue("Lcom/nexusai/host/MainActivity;"))
        out.putInt(ACC_PUBLIC)
        out.putInt(typeIdx.getValue("Landroid/app/Activity;"))
        out.putInt(0) // interfaces_off
        out.putInt(NO_INDEX) // source_file_idx
        out.putInt(0) // annotations_off
        out.putInt(classDataOff)
        out.putInt(0) // static_values_off

        // data section
        out.put(dataBytes)

        val dexBytes = out.array()

        // Compute SHA-1 over [32 .. fileSize)
        val sha1 = MessageDigest.getInstance("SHA-1").apply {
            update(dexBytes, 32, dexBytes.size - 32)
        }.digest()
        System.arraycopy(sha1, 0, dexBytes, 12, 20)

        // Compute Adler32 checksum over [12 .. fileSize)
        val adler = Adler32().apply {
            update(dexBytes, 12, dexBytes.size - 12)
        }.value.toInt()
        ByteBuffer.wrap(dexBytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(adler)

        return dexBytes
    }

    private fun writeCodeItem(
        out: ByteArrayOutputStream,
        registersSize: Int,
        insSize: Int,
        outsSize: Int,
        insns: ShortArray
    ) {
        writeShortLe(out, registersSize)
        writeShortLe(out, insSize)
        writeShortLe(out, outsSize)
        writeShortLe(out, 0) // tries_size
        writeIntLe(out, 0)   // debug_info_off
        writeIntLe(out, insns.size)
        insns.forEach { writeShortLe(out, it.toInt()) }
    }

    private fun writeUleb128(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v == 0) {
                out.write(b)
                return
            } else {
                out.write(b or 0x80)
            }
        }
    }

    private fun writeShortLe(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun writeIntLe(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }
}
