package com.example.utils

import java.nio.ByteBuffer
import java.nio.ByteOrder

class BinaryXmlDecoder {

    companion object {
        private const val AXML_CHUNK_TYPE = 0x00080003
        private const val STRING_POOL_CHUNK_TYPE = 0x001C0001
        private const val RESOURCE_MAP_CHUNK_TYPE = 0x00080180
        private const val START_NAMESPACE_CHUNK_TYPE = 0x00100100
        private const val END_NAMESPACE_CHUNK_TYPE = 0x00100101
        private const val START_ELEMENT_CHUNK_TYPE = 0x00100102
        private const val END_ELEMENT_CHUNK_TYPE = 0x00100103
        private const val TEXT_CHUNK_TYPE = 0x00100104

        // Typed values constants
        private const val TYPE_NULL = 0x00
        private const val TYPE_REFERENCE = 0x01
        private const val TYPE_ATTRIBUTE = 0x02
        private const val TYPE_STRING = 0x03
        private const val TYPE_FLOAT = 0x04
        private const val TYPE_DIMENSION = 0x05
        private const val TYPE_FRACTION = 0x06
        private const val TYPE_INT_DEC = 0x10
        private const val TYPE_INT_HEX = 0x11
        private const val TYPE_INT_BOOLEAN = 0x12
    }

    fun decode(bytes: ByteArray): String {
        if (bytes.size < 8) return "<!-- Error: File is too small to be valid Binary XML -->"
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val fileHeader = buffer.int
        if (fileHeader != AXML_CHUNK_TYPE) {
            // Probably already plain XML, or some other asset. Return it as plain text.
            return String(bytes, Charsets.UTF_8)
        }

        val fileSize = buffer.int
        val stringPool = mutableListOf<String>()
        val resourceIds = mutableListOf<Int>()
        val namespaces = mutableMapOf<String, String>() // prefix -> uri
        val xmlBuilder = StringBuilder()
        xmlBuilder.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")

        var indent = 0

        while (buffer.hasRemaining()) {
            val chunkType = buffer.int
            val chunkSize = buffer.int
            val chunkStart = buffer.position() - 8

            when (chunkType) {
                STRING_POOL_CHUNK_TYPE -> {
                    val stringCount = buffer.int
                    val styleCount = buffer.int
                    val flags = buffer.int
                    val stringStart = buffer.int
                    val styleStart = buffer.int

                    val stringOffsets = IntArray(stringCount)
                    for (i in 0 until stringCount) {
                        stringOffsets[i] = buffer.int
                    }

                    if (styleCount > 0) {
                        for (i in 0 until styleCount) {
                            buffer.int // Skip style offsets
                        }
                    }

                    val basePosition = chunkStart + stringStart
                    val isUtf8 = (flags and 0x100) != 0

                    for (i in 0 until stringCount) {
                        buffer.position(basePosition + stringOffsets[i])
                        if (isUtf8) {
                            // UTF-8 strings
                            val len = buffer.get().toInt() and 0xFF
                            val actualLen = if ((len and 0x80) != 0) {
                                ((len and 0x7F) shl 8) or (buffer.get().toInt() and 0xFF)
                            } else len

                            val utf8Len = buffer.get().toInt() and 0xFF
                            val finalUtf8Len = if ((utf8Len and 0x80) != 0) {
                                ((utf8Len and 0x7F) shl 8) or (buffer.get().toInt() and 0xFF)
                            } else utf8Len

                            val strBytes = ByteArray(finalUtf8Len)
                            buffer.get(strBytes)
                            stringPool.add(String(strBytes, Charsets.UTF_8))
                        } else {
                            // UTF-16 strings
                            val len = buffer.short.toInt() and 0xFFFF
                            val actualLen = if ((len and 0x8000) != 0) {
                                ((len and 0x7FFF) shl 16) or (buffer.short.toInt() and 0xFFFF)
                            } else len

                            val strBytes = ByteArray(actualLen * 2)
                            buffer.get(strBytes)
                            stringPool.add(String(strBytes, Charsets.UTF_16LE))
                        }
                    }
                    // Reset to chunk end
                    buffer.position(chunkStart + chunkSize)
                }

                RESOURCE_MAP_CHUNK_TYPE -> {
                    val idCount = chunkSize / 4 - 2
                    for (i in 0 until idCount) {
                        resourceIds.add(buffer.int)
                    }
                }

                START_NAMESPACE_CHUNK_TYPE -> {
                    buffer.int // line number
                    buffer.int // comment
                    val prefixIdx = buffer.int
                    val uriIdx = buffer.int
                    val prefix = getString(stringPool, prefixIdx)
                    val uri = getString(stringPool, uriIdx)
                    if (prefix.isNotEmpty()) {
                        namespaces[prefix] = uri
                    }
                    // Skip remaining chunk
                    buffer.position(chunkStart + chunkSize)
                }

                END_NAMESPACE_CHUNK_TYPE -> {
                    // Skip chunk
                    buffer.position(chunkStart + chunkSize)
                }

                START_ELEMENT_CHUNK_TYPE -> {
                    buffer.int // line
                    buffer.int // comment
                    val nsIdx = buffer.int
                    val nameIdx = buffer.int
                    val attrStart = buffer.short
                    val attrSize = buffer.short
                    val attrCount = buffer.short
                    val idAttrIdx = buffer.short
                    val classAttrIdx = buffer.short
                    val styleAttrIdx = buffer.short

                    val name = getString(stringPool, nameIdx)
                    val ns = getString(stringPool, nsIdx)

                    xmlBuilder.append("  ".repeat(indent))
                    xmlBuilder.append("<")
                    if (ns.isNotEmpty()) {
                        val prefix = namespaces.entries.find { it.value == ns }?.key ?: "android"
                        xmlBuilder.append("$prefix:")
                    }
                    xmlBuilder.append(name)

                    // Inject namespaces on root element
                    if (indent == 0) {
                        for ((prefix, uri) in namespaces) {
                            xmlBuilder.append("\n").append("  ".repeat(indent + 1))
                            xmlBuilder.append("xmlns:$prefix=\"$uri\"")
                        }
                    }

                    // Attributes
                    for (i in 0 until attrCount.toInt()) {
                        val attrNsIdx = buffer.int
                        val attrNameIdx = buffer.int
                        val rawValueIdx = buffer.int
                        val size = buffer.short
                        buffer.get() // res
                        val type = buffer.get().toInt() and 0xFF
                        val data = buffer.int

                        val attrName = getString(stringPool, attrNameIdx)
                        val attrNs = getString(stringPool, attrNsIdx)
                        val attrPrefix = if (attrNs.isNotEmpty()) {
                            namespaces.entries.find { it.value == attrNs }?.key ?: "android"
                        } else ""

                        val strVal = if (rawValueIdx != -1) {
                            getString(stringPool, rawValueIdx)
                        } else {
                            decodeDataValue(type, data, stringPool)
                        }

                        xmlBuilder.append("\n").append("  ".repeat(indent + 1))
                        if (attrPrefix.isNotEmpty()) {
                            xmlBuilder.append("$attrPrefix:")
                        }
                        xmlBuilder.append("$attrName=\"$strVal\"")
                    }

                    xmlBuilder.append(">\n")
                    indent++
                    buffer.position(chunkStart + chunkSize)
                }

                END_ELEMENT_CHUNK_TYPE -> {
                    indent--
                    buffer.int // line
                    buffer.int // comment
                    val nsIdx = buffer.int
                    val nameIdx = buffer.int
                    val name = getString(stringPool, nameIdx)
                    val ns = getString(stringPool, nsIdx)

                    xmlBuilder.append("  ".repeat(indent))
                    xmlBuilder.append("</")
                    if (ns.isNotEmpty()) {
                        val prefix = namespaces.entries.find { it.value == ns }?.key ?: "android"
                        xmlBuilder.append("$prefix:")
                    }
                    xmlBuilder.append(name).append(">\n")
                    buffer.position(chunkStart + chunkSize)
                }

                TEXT_CHUNK_TYPE -> {
                    buffer.position(chunkStart + chunkSize)
                }

                else -> {
                    // Unknown or unhandled chunk
                    buffer.position(chunkStart + chunkSize)
                }
            }
        }

        return xmlBuilder.toString()
    }

    private fun getString(pool: List<String>, idx: Int): String {
        return if (idx >= 0 && idx < pool.size) pool[idx] else ""
    }

    private fun decodeDataValue(type: Int, data: Int, pool: List<String>): String {
        return when (type) {
            TYPE_STRING -> getString(pool, data)
            TYPE_INT_BOOLEAN -> if (data != 0) "true" else "false"
            TYPE_INT_HEX -> "0x${Integer.toHexString(data).uppercase()}"
            TYPE_INT_DEC -> data.toString()
            TYPE_REFERENCE -> "@ref/0x${Integer.toHexString(data).uppercase()}"
            TYPE_DIMENSION -> {
                val value = (data shr 8).toFloat() / 256f
                val unit = when (data and 0xFF) {
                    0 -> "px"
                    1 -> "dp"
                    2 -> "sp"
                    3 -> "pt"
                    4 -> "in"
                    5 -> "mm"
                    else -> "dp"
                }
                "$value$unit"
            }
            else -> "Resource(type=$type, data=$data)"
        }
    }
}
