package com.bmsanalyzer.pro.data

data class BmsRecord(
    val battery: String, val time: String, val voltageV: Double?, val currentA: Double?,
    val powerW: Double?, val socPct: Double?, val minCellV: Double?, val maxCellV: Double?,
    val cellDeltaMv: Double?, val maxTempC: Double?, val cycles: Int?, val errorBits: String
)

data class CsvImportResult(val records: List<BmsRecord>, val delimiter: Char, val headers: List<String>, val warnings: List<String>)
