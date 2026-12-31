package com.bmsanalyzer.pro

import android.content.ContentValues
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmsanalyzer.pro.data.*
import java.text.DecimalFormat

class MainActivity : ComponentActivity() {
    private var imported by mutableStateOf<List<BmsRecord>>(emptyList())
    private var sourceName by mutableStateOf("Sin archivo cargado")
    private var light by mutableStateOf(false)
    private lateinit var dictionary: ErrorDictionary
    private lateinit var masks: BitMaskStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dictionary = ErrorDictionary(this)
        masks = BitMaskStore(this)
        setContent { BmsApp() }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun BmsApp() {
        val scheme = if (light) lightColorScheme() else darkColorScheme(
            primary = Color(0xFF69D7B0), secondary = Color(0xFF82B8FF),
            background = Color(0xFF10151B), surface = Color(0xFF1A222B)
        )
        MaterialTheme(colorScheme = scheme) {
            var tab by remember { mutableStateOf("Dashboard") }
            var errorText by remember { mutableStateOf("") }
            val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) try {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val parsed = CsvImporter.import(stream); imported = parsed.records
                        sourceName = uri.lastPathSegment ?: "CSV importado"
                        errorText = parsed.warnings.joinToString(" ")
                    }
                } catch (e: Exception) { errorText = e.message ?: "No se pudo leer el CSV." }
            }
            val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> if (uri != null) exportPdf(uri) }
            Scaffold(
                topBar = { TopAppBar(title = { Column { Text("BMS Analyzer Pro", fontWeight = FontWeight.Bold); Text(sourceName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }, actions = {
                    IconButton(onClick = { light = !light }) { Icon(Icons.Default.Contrast, "Cambiar tema") }
                    IconButton(onClick = { csvPicker.launch(arrayOf("text/*", "application/vnd.ms-excel", "application/octet-stream")) }) { Icon(Icons.Default.FileOpen, "Importar CSV") }
                }) },
                bottomBar = { NavigationBar { listOf("Dashboard", "Gráficos", "Celdas", "Diagnóstico", "Explorador", "Diccionario").forEach { name -> NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Icon(when(name) { "Dashboard" -> Icons.Default.Dashboard; "Gráficos" -> Icons.Default.ShowChart; "Celdas" -> Icons.Default.BatteryChargingFull; "Diagnóstico" -> Icons.Default.HealthAndSafety; "Explorador" -> Icons.Default.TableRows; else -> Icons.Default.MenuBook }, null) }, label = { Text(name, fontSize = 9.sp) }) } } }
            ) { padding ->
                Column(Modifier.padding(padding).fillMaxSize()) {
                    if (errorText.isNotBlank()) Text(errorText, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                    if (imported.isEmpty()) EmptyState(onImport = { csvPicker.launch(arrayOf("text/*", "application/vnd.ms-excel", "application/octet-stream")) })
                    else when(tab) {
                        "Dashboard" -> Dashboard(imported, onPdf = { pdfPicker.launch("BMS_Analyzer_Report.pdf") })
                        "Gráficos" -> Charts(imported)
                        "Celdas" -> Cells(imported)
                        "Diagnóstico" -> Diagnostics(imported, dictionary, masks)
                        "Explorador" -> Explorer(imported)
                        else -> DictionaryScreen(dictionary, masks)
                    }
                }
            }
        }
    }

    @Composable private fun EmptyState(onImport: () -> Unit) {
        Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Default.BatteryFull, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp)); Text("Analiza tus registros BMS", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Importa un archivo CSV. El separador y las columnas se detectan automáticamente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp)); Button(onClick = onImport) { Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(8.dp)); Text("Importar CSV") }
            Text("Procesamiento local · Sin conexión", Modifier.padding(top = 14.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }

    @Composable private fun Dashboard(rows: List<BmsRecord>, onPdf: () -> Unit) {
        val last = rows.last(); val max = rows.maxOfOrNull { it.maxTempC ?: Double.NEGATIVE_INFINITY }
        LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text(last.battery, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text("${rows.size} muestras", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Voltaje", last.voltageV, "V", Modifier.weight(1f)); Metric("Corriente", last.currentA, "A", Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Potencia", last.powerW, "W", Modifier.weight(1f)); Metric("SOC", last.socPct, "%", Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Temperatura", last.maxTempC, "°C", Modifier.weight(1f)); Metric("Desequilibrio", last.cellDeltaMv, "mV", Modifier.weight(1f)) } }
            item { Card { Column(Modifier.padding(14.dp)) { Text("Resumen del registro", fontWeight = FontWeight.Bold); Text("Desde ${rows.first().time} hasta ${last.time}", fontSize = 12.sp); Text("Ciclos: ${last.cycles ?: "—"}  ·  Código actual: ${last.errorBits.ifBlank { "—" }}", fontSize = 12.sp) } } }
            item { Button(onClick = onPdf, Modifier.fillMaxWidth()) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text("Exportar informe PDF") } }
        }
    }

    @Composable private fun Metric(label: String, value: Double?, unit: String, modifier: Modifier = Modifier) {
        Card(modifier) { Column(Modifier.padding(12.dp)) { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp); Text(value?.let { fmt(it) } ?: "—", fontSize = 23.sp, fontWeight = FontWeight.Bold); Text(unit, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp) } }
    }

    @Composable private fun Charts(rows: List<BmsRecord>) {
        var selected by remember { mutableStateOf("Voltaje") }
        val options = listOf("Voltaje", "Corriente", "Potencia", "SOC", "Temperatura")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
            Text("Evolución temporal", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { options.forEach { FilterChip(selected == it, { selected = it }, label = { Text(it) }) } }
            val values = rows.mapNotNull { when(selected) { "Voltaje" -> it.voltageV; "Corriente" -> it.currentA; "Potencia" -> it.powerW; "SOC" -> it.socPct; else -> it.maxTempC } }
            Text("${values.size} puntos · mínimo ${values.minOrNull()?.let(::fmt) ?: "—"} · máximo ${values.maxOrNull()?.let(::fmt) ?: "—"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(Modifier.fillMaxWidth().height(260.dp)) { LineChart(values) }
            Text("La gráfica representa las muestras en orden temporal. El eje horizontal corresponde al orden de los registros.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @Composable private fun LineChart(values: List<Double>) {
        val lineColor = MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxSize().padding(16.dp)) {
            if (values.size < 2) return@Canvas
            val lo = values.minOrNull() ?: 0.0; val hi = values.maxOrNull() ?: 1.0; val range = (hi - lo).takeIf { it > 0 } ?: 1.0
            repeat(4) { i -> val y = size.height * i / 3f; drawLine(Color.Gray.copy(alpha=.25f), Offset(0f,y), Offset(size.width,y), 1f) }
            val path = Path(); values.forEachIndexed { i, v -> val x = size.width * i / (values.size - 1).toFloat(); val y = size.height - ((v-lo)/range).toFloat()*size.height; if (i == 0) path.moveTo(x,y) else path.lineTo(x,y) }
            drawPath(path, lineColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width=2.5f))
        }
    }

    @Composable private fun Cells(rows: List<BmsRecord>) {
        val min = rows.mapNotNull { it.minCellV }; val max = rows.mapNotNull { it.maxCellV }; val delta = rows.mapNotNull { it.cellDeltaMv }
        LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Análisis de celdas", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Mínima", min.minOrNull(), "V", Modifier.weight(1f)); Metric("Máxima", max.maxOrNull(), "V", Modifier.weight(1f)) } }
            item { Metric("Mayor desequilibrio", delta.maxOrNull(), "mV", Modifier.fillMaxWidth()) }
            item { Text("Este CSV solo contiene mínimo y máximo de celda, no el voltaje individual de cada celda. No es posible dibujar un mapa individual con este archivo.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
        }
    }

    @Composable private fun Diagnostics(rows: List<BmsRecord>, dict: ErrorDictionary, store: BitMaskStore) {
        val last = rows.last(); val unique = rows.map { it.errorBits }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        val table = store.all()
        LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Diagnóstico", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            item { Text("Códigos observados", fontWeight = FontWeight.SemiBold) }
            items(unique.entries.toList()) { entry ->
                val known = dict.lookup(entry.key)
                val decoded = BitMasks.parseValue(entry.key)?.let { BitMasks.decode(it, table) }
                Card { Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(entry.key, fontWeight = FontWeight.Bold); Text("${entry.value} muestras", fontSize = 12.sp) }
                    Text(known?.title ?: "Código sin definición en el diccionario", color = if (known == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
                    if (known != null) { Text(known.description); Text("Gravedad: ${known.severity}"); Text("Recomendación: ${known.recommendation}") }
                    if (decoded == null) Text("Código no hexadecimal: no se puede decodificar.", fontSize = 12.sp)
                    else {
                        Text("Bits activos (tabla de máscaras)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (decoded.active.isEmpty()) Text("Ningún bit de la tabla está activo.", fontSize = 12.sp)
                        decoded.active.forEach { Text("${BitMasks.format(it.mask)} · ${it.meaning} (${it.kind})", fontSize = 13.sp) }
                        if (decoded.unknown.isNotEmpty()) Text("Bits sin definición: ${decoded.unknown.joinToString { BitMasks.format(it) }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary)
                    }
                } }
            }
            item { Text("Tendencias y límites", fontWeight = FontWeight.SemiBold) }
            item { Text("Voltaje: ${fmt(rows.minOfNotNull { it.voltageV })}–${fmt(rows.maxOfNotNull { it.voltageV })} V\nSOC: ${fmt(rows.minOfNotNull { it.socPct })}–${fmt(rows.maxOfNotNull { it.socPct })} %\nTemperatura: ${fmt(rows.minOfNotNull { it.maxTempC })}–${fmt(rows.maxOfNotNull { it.maxTempC })} °C", fontSize = 13.sp) }
            item { Text("Los umbrales de alarma son configurables y deben ajustarse a la química y especificación de la batería. Los códigos no documentados no se etiquetan como fallos confirmados.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    @Composable private fun Explorer(rows: List<BmsRecord>) {
        var query by remember { mutableStateOf("") }; var sort by remember { mutableStateOf(false) }
        val filtered = rows.filter { it.time.contains(query, true) || it.errorBits.contains(query, true) || it.battery.contains(query, true) }.let { if (sort) it.sortedBy { r -> r.voltageV } else it }
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Text("Explorador CSV", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Buscar fecha, batería o código") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("${filtered.size} registros", Modifier.weight(1f)); TextButton(onClick = { sort = !sort }) { Text(if (sort) "Orden voltaje ↑" else "Orden original") } }
            Row(Modifier.horizontalScroll(rememberScrollState())) { listOf("Fecha", "V", "A", "W", "SOC", "ΔmV", "°C", "Error").forEach { Text(it, Modifier.width(86.dp).padding(5.dp), fontWeight = FontWeight.Bold, fontSize = 11.sp) } }
            LazyColumn { items(filtered) { r -> Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) { listOf(r.time, r.voltageV?.let(::fmt) ?: "", r.currentA?.let(::fmt) ?: "", r.powerW?.let(::fmt) ?: "", r.socPct?.let(::fmt) ?: "", r.cellDeltaMv?.let(::fmt) ?: "", r.maxTempC?.let(::fmt) ?: "", r.errorBits).forEach { Text(it, Modifier.width(86.dp).padding(5.dp), fontSize = 10.sp) } }; HorizontalDivider() } }
        }
    }

    @Composable private fun DictionaryScreen(dict: ErrorDictionary, store: BitMaskStore) {
        var section by remember { mutableStateOf("Máscaras de bits") }
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Máscaras de bits", "Códigos").forEach { name -> FilterChip(section == name, { section = name }, label = { Text(name) }) } }
            if (section == "Códigos") ErrorCodesEditor(dict, Modifier.weight(1f))
            else BitMaskEditor(store, Modifier.weight(1f))
        }
    }

    @Composable private fun ErrorCodesEditor(dict: ErrorDictionary, modifier: Modifier) {
        var code by remember { mutableStateOf("") }; var title by remember { mutableStateOf("") }; var desc by remember { mutableStateOf("") }; var severity by remember { mutableStateOf("Advertencia") }; var recommendation by remember { mutableStateOf("") }; var manufacturer by remember { mutableStateOf("Universal") }; var refresh by remember { mutableIntStateOf(0) }
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Códigos completos", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Define el significado de códigos completos por fabricante. Los códigos desconocidos permanecen sin interpretar.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text("Código hexadecimal (ej. 0x800080)") })
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Nombre del error") })
            OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth(), label = { Text("Descripción") })
            OutlinedTextField(severity, { severity = it }, Modifier.fillMaxWidth(), label = { Text("Gravedad") })
            OutlinedTextField(recommendation, { recommendation = it }, Modifier.fillMaxWidth(), label = { Text("Recomendación") })
            OutlinedTextField(manufacturer, { manufacturer = it }, Modifier.fillMaxWidth(), label = { Text("Fabricante / perfil") })
            Button(onClick = { if (code.isNotBlank() && title.isNotBlank()) { dict.save(ErrorDefinition(code, title, desc, severity, recommendation, manufacturer)); code=""; title=""; desc=""; recommendation=""; refresh++ } }, Modifier.fillMaxWidth()) { Text("Guardar definición") }
            Text("Definiciones guardadas", fontWeight = FontWeight.Bold)
            key(refresh) { dict.all().forEach { e -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) { Text("${e.code} · ${e.title}", fontWeight = FontWeight.Bold); Text("${e.manufacturer} · ${e.severity}", fontSize = 11.sp); Text(e.description); Text(e.recommendation, fontSize = 12.sp) } } } }
        }
    }

    @Composable private fun BitMaskEditor(store: BitMaskStore, modifier: Modifier) {
        var entries by remember { mutableStateOf(store.all()) }
        var maskText by remember { mutableStateOf("") }; var kind by remember { mutableStateOf("Estado") }
        var meaning by remember { mutableStateOf("") }; var formError by remember { mutableStateOf("") }
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tabla de máscaras de bits", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Cada máscara se compara con los bits de error_bits. Los cambios se guardan en el dispositivo y se aplican al diagnóstico.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(maskText, { maskText = it }, Modifier.fillMaxWidth(), label = { Text("Máscara hexadecimal (ej. 0x00000080)") }, singleLine = true)
            OutlinedTextField(kind, { kind = it }, Modifier.fillMaxWidth(), label = { Text("Tipo (Protección, Advertencia, Estado, Fallo, Otro)") }, singleLine = true)
            OutlinedTextField(meaning, { meaning = it }, Modifier.fillMaxWidth(), label = { Text("Significado") })
            if (formError.isNotBlank()) Text(formError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            Button(onClick = {
                val mask = BitMasks.parseValue(maskText)
                when {
                    mask == null || mask == 0L -> formError = "La máscara debe ser hexadecimal y distinta de 0."
                    meaning.isBlank() -> formError = "Escribe el significado de la máscara."
                    else -> {
                        store.save(BitMaskEntry(mask, kind.trim().ifBlank { "Otro" }, meaning.trim()))
                        entries = store.all(); maskText = ""; meaning = ""; formError = ""
                    }
                }
            }, Modifier.fillMaxWidth()) { Text("Guardar máscara") }
            OutlinedButton(onClick = { store.restoreDefaults(); entries = store.all(); formError = "" }, Modifier.fillMaxWidth()) { Text("Restaurar tabla original") }
            Text("${entries.size} máscaras definidas", fontWeight = FontWeight.Bold)
            entries.forEach { e ->
                Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("${BitMasks.format(e.mask)} · ${e.kind}", fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(e.meaning, fontSize = 13.sp) }
                    IconButton(onClick = { maskText = BitMasks.format(e.mask); kind = e.kind; meaning = e.meaning; formError = "" }) { Icon(Icons.Default.Edit, "Editar máscara") }
                    IconButton(onClick = { store.delete(e.mask); entries = store.all() }) { Icon(Icons.Default.Delete, "Eliminar máscara") }
                } }
            }
        }
    }

    private fun describeMasks(code: String): String {
        val value = BitMasks.parseValue(code) ?: return "Formato no decodificable"
        val decoded = BitMasks.decode(value, masks.all())
        val parts = decoded.active.map { it.meaning } + decoded.unknown.map { "bit ${BitMasks.format(it)} sin definición" }
        return parts.joinToString("; ").ifBlank { "Sin bits activos" }
    }

    private fun exportPdf(uri: Uri) {
        val rows = imported; if (rows.isEmpty()) return
        val doc = PdfDocument(); val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create(); val page = doc.startPage(pageInfo); val canvas = page.canvas
        val paint = Paint().apply { textSize = 12f; color = android.graphics.Color.BLACK }
        var y = 48f
        fun line(s: String, bold: Boolean = false) { paint.isFakeBoldText = bold; canvas.drawText(s.take(95), 40f, y, paint); y += 22f }
        line("BMS ANALYZER PRO - INFORME", true); y += 8
        line("Batería: ${rows.last().battery}"); line("Registros: ${rows.size}"); line("Periodo: ${rows.first().time} - ${rows.last().time}"); y += 8
        line("PARAMETROS OBSERVADOS", true)
        line("Voltaje: ${fmt(rows.minOfNotNull { it.voltageV })} a ${fmt(rows.maxOfNotNull { it.voltageV })} V")
        line("Corriente: ${fmt(rows.minOfNotNull { it.currentA })} a ${fmt(rows.maxOfNotNull { it.currentA })} A")
        line("Potencia: ${fmt(rows.minOfNotNull { it.powerW })} a ${fmt(rows.maxOfNotNull { it.powerW })} W")
        line("SOC: ${fmt(rows.minOfNotNull { it.socPct })} a ${fmt(rows.maxOfNotNull { it.socPct })} %")
        line("Desequilibrio: ${fmt(rows.minOfNotNull { it.cellDeltaMv })} a ${fmt(rows.maxOfNotNull { it.cellDeltaMv })} mV")
        line("Temperatura: ${fmt(rows.minOfNotNull { it.maxTempC })} a ${fmt(rows.maxOfNotNull { it.maxTempC })} °C")
        y += 8; line("CODIGOS DE ERROR", true)
        rows.map { it.errorBits }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().forEach { (c,n) -> if (y < 790) line("$c: $n muestras · ${dictionary.lookup(c)?.title ?: describeMasks(c)}") }
        y += 8; line("Nota: resultados basados exclusivamente en los campos disponibles en el CSV.")
        doc.finishPage(page)
        contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }; doc.close()
    }

    private fun fmt(v: Double) = DecimalFormat("0.###").format(v)
    private fun List<BmsRecord>.minOfNotNull(selector: (BmsRecord) -> Double?): Double = mapNotNull(selector).minOrNull() ?: 0.0
    private fun List<BmsRecord>.maxOfNotNull(selector: (BmsRecord) -> Double?): Double = mapNotNull(selector).maxOrNull() ?: 0.0
}
