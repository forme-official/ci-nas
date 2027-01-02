package com.formeofficial.ciunas.core

import org.json.JSONArray
import org.json.JSONObject

/** One Ciúnas paired with this phone. Any paired Ciúnas can start and stop blocking. */
data class PairedTag(
    /** The ID number built into its chip at the factory. It never changes. */
    val id: String,
    /** Shown in Settings, such as "Ciúnas 1" or "Car". */
    val name: String,
)

object PairedTags {
    fun encode(tags: List<PairedTag>): String =
        JSONArray(tags.map { JSONObject().put("id", it.id).put("name", it.name) }).toString()

    fun decode(text: String?): List<PairedTag> {
        if (text == null) return emptyList()
        val list = JSONArray(text)
        return (0 until list.length()).map {
            val tag = list.getJSONObject(it)
            PairedTag(tag.getString("id"), tag.getString("name"))
        }
    }

    /** "Ciúnas 1", "Ciúnas 2" and so on: the first one not in use. */
    fun nextName(tags: List<PairedTag>): String =
        generateSequence(1) { it + 1 }.map { "Ciúnas $it" }.first { name -> tags.none { it.name == name } }

    /** The chip's ID as text, or null if this tag can't be used as a Ciúnas. */
    fun idOf(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        // Phones and many bank cards give a new made-up ID every time: 4 bytes starting 08.
        // Pairing one would leave blocking on with nothing able to stop it.
        if (bytes.size == 4 && bytes[0] == 0x08.toByte()) return null
        return bytes.joinToString("") { "%02X".format(it) }
    }
}
