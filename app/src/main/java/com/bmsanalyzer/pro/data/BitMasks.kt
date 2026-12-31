package com.bmsanalyzer.pro.data

/** Una máscara de bits de la tabla de estado BMS (ej. 0x00000080 = "Charge FET on"). */
data class BitMaskEntry(val mask: Long, val kind: String, val meaning: String)

/** Resultado de descomponer un valor error_bits con la tabla. */
data class DecodedBits(val active: List<BitMaskEntry>, val unknown: List<Long>)

/** Lógica pura de la tabla de máscaras: sin Android, para poder probarla en JVM. */
object BitMasks {
    const val HEADER = "mask,kind,meaning"

    /** Acepta "0x800080", "0X800080" o "800080". Devuelve null si no es hexadecimal válido y no negativo. */
    fun parseValue(text: String): Long? {
        val digits = text.trim().removePrefix("0x").removePrefix("0X")
        if (digits.isEmpty()) return null
        return digits.toLongOrNull(16)?.takeIf { it >= 0 }
    }

    fun format(mask: Long): String = "0x%08X".format(mask)

    /** Lee el CSV ignorando la cabecera, las líneas vacías y las que empiezan por '#'. El significado es la última columna y puede contener comas. */
    fun parseCsv(text: String): List<BitMaskEntry> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split(",", limit = 3).map { it.trim() }
                if (parts.size < 3) return@mapNotNull null
                val mask = parseValue(parts[0]) ?: return@mapNotNull null
                if (mask == 0L) return@mapNotNull null
                BitMaskEntry(mask, parts[1], parts[2])
            }
            .distinctBy { it.mask }
            .toList()

    fun toCsv(entries: List<BitMaskEntry>): String = buildString {
        appendLine(HEADER)
        entries.sortedBy { it.mask }.forEach { e ->
            appendLine("${format(e.mask)},${clean(e.kind).replace(",", " ")},${clean(e.meaning)}")
        }
    }

    private fun clean(text: String) = text.replace(Regex("[\\r\\n]+"), " ").trim()

    /** Descompone [value] en las máscaras de la tabla que están activas; los bits sin definición se listan aparte. */
    fun decode(value: Long, table: List<BitMaskEntry>): DecodedBits {
        val active = table
            .filter { it.mask != 0L && (value and it.mask) == it.mask }
            .sortedBy { it.mask }
        val covered = active.fold(0L) { acc, e -> acc or e.mask }
        val leftover = value and covered.inv()
        val unknown = (0 until 64).map { 1L shl it }.filter { (leftover and it) != 0L }
        return DecodedBits(active, unknown)
    }
}
