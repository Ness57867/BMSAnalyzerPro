package com.bmsanalyzer.pro.data

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.util.Locale

object CsvImporter {
    private val aliases = mapOf(
        "battery" to listOf("battery", "bateria", "name", "battery_name"),
        "time" to listOf("time", "timestamp", "datetime", "date", "fecha", "hora"),
        "voltage_v" to listOf("voltage_v", "voltage", "voltaje", "total_voltage", "pack_voltage"),
        "current_a" to listOf("current_a", "current", "corriente", "amps", "current_amp"),
        "power_w" to listOf("power_w", "power", "potencia", "watts"),
        "soc_pct" to listOf("soc_pct", "soc", "capacity_percent", "charge_percent"),
        "min_cell_v" to listOf("min_cell_v", "min_cell", "cell_min", "minimum_cell_voltage"),
        "max_cell_v" to listOf("max_cell_v", "max_cell", "cell_max", "maximum_cell_voltage"),
        "cell_delta_mv" to listOf("cell_delta_mv", "cell_delta", "delta_mv", "imbalance_mv"),
        "max_temp_c" to listOf("max_temp_c", "temperature", "temp", "max_temperature", "temperature_c"),
        "cycles" to listOf("cycles", "cycle_count", "ciclos"),
        "error_bits" to listOf("error_bits", "errors", "error", "fault", "alarm", "fault_code")
    )

    fun import(input: InputStream): CsvImportResult {
        val text = BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText().removePrefix("\uFEFF") }
        require(text.isNotBlank()) { "El archivo está vacío." }
        val sample = text.lineSequence().filter { it.isNotBlank() }.take(8).joinToString("\n")
        val delimiter = listOf(',', ';', '\t', '|').maxByOrNull { d -> sample.lineSequence().firstOrNull()?.count { it == d } ?: 0 } ?: ','
        val rows = parseRows(text, delimiter)
        require(rows.size >= 2) { "Se necesita una fila de encabezados y al menos un registro." }
        val headers = rows.first().map { normalize(it) }
        val index = mutableMapOf<String, Int>()
        aliases.forEach { (key, names) -> headers.indexOfFirst { h -> names.any { normalize(it) == h } }.takeIf { it >= 0 }?.let { index[key] = it } }
        val warnings = mutableListOf<String>()
        if (!index.containsKey("time")) warnings += "No se reconoció la columna temporal."
        if (!index.containsKey("voltage_v")) warnings += "No se reconoció el voltaje total."
        if (!index.containsKey("error_bits")) warnings += "No se encontró una columna de códigos de error."
        fun cell(row: List<String>, key: String) = index[key]?.let { row.getOrNull(it)?.trim().orEmpty() }.orEmpty()
        fun num(row: List<String>, key: String): Double? = cell(row, key).replace(',', '.').toDoubleOrNull()
        val records = rows.drop(1).filter { it.any(String::isNotBlank) }.map { r ->
            BmsRecord(
                battery = cell(r, "battery").ifBlank { "Batería sin nombre" }, time = cell(r, "time"),
                voltageV = num(r, "voltage_v"), currentA = num(r, "current_a"), powerW = num(r, "power_w"),
                socPct = num(r, "soc_pct"), minCellV = num(r, "min_cell_v"), maxCellV = num(r, "max_cell_v"),
                cellDeltaMv = num(r, "cell_delta_mv"), maxTempC = num(r, "max_temp_c"),
                cycles = cell(r, "cycles").toDoubleOrNull()?.toInt(), errorBits = cell(r, "error_bits")
            )
        }
        require(records.isNotEmpty()) { "No se encontraron registros válidos." }
        return CsvImportResult(records, delimiter, rows.first(), warnings)
    }

    private fun normalize(value: String) = value.trim().lowercase(Locale.ROOT).replace(" ", "_").replace("-", "_")

    private fun parseRows(text: String, delimiter: Char): List<List<String>> {
        val result = mutableListOf<List<String>>()
        var row = mutableListOf<String>(); val field = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' && quoted && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == delimiter && !quoted -> { row.add(field.toString()); field.setLength(0) }
                (c == '\n' || c == '\r') && !quoted -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row.add(field.toString()); field.setLength(0); if (row.any { it.isNotBlank() }) result.add(row); row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        row.add(field.toString()); if (row.any { it.isNotBlank() }) result.add(row)
        return result
    }
}
