package com.ryangustafson.kotmol.data.model

import java.net.URLDecoder
import java.net.URLEncoder

/** What the user wrote about one structure. */
data class Annotations(val notes: String = "", val pins: List<CustomAnnotation> = emptyList()) {
    val isEmpty: Boolean get() = notes.isEmpty() && pins.isEmpty()

    /** One line for every pin, and one for the notes. */
    fun encode(): String = buildString {
        if (notes.isNotEmpty()) appendLine(line("notes", notes))
        for (p in pins) appendLine(line("pin", p.id, p.chainId, p.resSeq.toString(), p.insCode, p.resName, p.colorHex.toString(), p.text))
    }

    companion object {
        private fun line(vararg parts: String) = parts.joinToString("\t") { URLEncoder.encode(it, "UTF-8") }

        /** Leaves out lines that it does not understand. */
        fun decode(text: String): Annotations {
            var notes = ""
            val pins = mutableListOf<CustomAnnotation>()
            for (line in text.lineSequence()) {
                val parts = runCatching { line.split('\t').map { URLDecoder.decode(it, "UTF-8") } }.getOrNull() ?: continue
                if (parts[0] == "notes" && parts.size == 2) notes = parts[1]
                if (parts[0] == "pin" && parts.size == 8) {
                    pins += CustomAnnotation(
                        id = parts[1],
                        chainId = parts[2],
                        resSeq = parts[3].toIntOrNull() ?: continue,
                        insCode = parts[4],
                        resName = parts[5],
                        colorHex = parts[6].toLongOrNull() ?: continue,
                        text = parts[7]
                    )
                }
            }
            return Annotations(notes, pins)
        }
    }
}
