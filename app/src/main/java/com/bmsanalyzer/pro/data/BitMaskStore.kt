package com.bmsanalyzer.pro.data

import android.content.Context
import java.io.File

/**
 * Base de datos editable de máscaras de bits. Se guarda como CSV en el almacenamiento privado de la app.
 * La primera vez se copia la tabla original desde assets/bit_masks_default.csv.
 */
class BitMaskStore(private val context: Context) {
    private val file = File(context.filesDir, FILE_NAME)

    fun all(): List<BitMaskEntry> {
        if (!file.exists()) restoreDefaults()
        return BitMasks.parseCsv(file.readText())
    }

    /** Inserta o reemplaza la máscara indicada (identificada por su valor). */
    fun save(entry: BitMaskEntry) = write(all().filterNot { it.mask == entry.mask } + entry)

    fun replace(originalMask: Long, entry: BitMaskEntry) =
        write(all().filterNot { it.mask == originalMask || it.mask == entry.mask } + entry)

    fun delete(mask: Long) = write(all().filterNot { it.mask == mask })

    /** Vuelve a la tabla original incluida en la app. */
    fun restoreDefaults() {
        file.writeText(context.assets.open(DEFAULT_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    private fun write(entries: List<BitMaskEntry>) = file.writeText(BitMasks.toCsv(entries))

    companion object {
        const val FILE_NAME = "bit_masks.csv"
        const val DEFAULT_ASSET = "bit_masks_default.csv"
    }
}
