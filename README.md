# BMS Analyzer Pro — Android source project

Versión 1.2.1 · Kotlin + Jetpack Compose · Android 10 (API 29) o superior.

## Funciones implementadas
- Importación CSV local mediante Android Storage Access Framework.
- Detección automática de separador (coma, punto y coma, tabulador o barra vertical).
- Reconocimiento de alias en español e inglés para 12 campos BMS.
- Dashboard de voltaje, corriente, potencia, SOC, temperatura y delta de celdas.
- Gráfica temporal seleccionable para cinco magnitudes, con ejes rotulados con unidades (V, A, W, %, °C) y fecha/hora.
- Gráficas interactivas: al tocar o deslizar sobre cualquier gráfica se muestra el resumen de ese punto en el tiempo.
- Resumen de celdas en el tiempo (mínima y máxima) con la misma interacción.
- Icono de aplicación y transiciones animadas entre apartados.
- Resumen de celdas mínimo/máximo/desequilibrio.
- Diagnóstico de códigos observados y diccionario local por código/fabricante con alta, edición y borrado.
- Tabla de 32 máscaras de bits (`error_bits`) editable en la app: se decodifican los bits activos de cada código y se listan los bits sin definición.
- Explorador con búsqueda y ordenación básica por voltaje.
- Exportación de informe PDF mediante el selector de documentos de Android.
- Selector de tema claro/oscuro.
- No solicita permisos de Internet ni contiene llamadas de red.

## Abrir y compilar
1. Abrir esta carpeta en Android Studio (Hedgehog o posterior recomendado).
2. Usar JDK 17.
3. Permitir que Gradle resuelva dependencias de compilación desde los repositorios configurados.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. El APK de depuración quedará en `app/build/outputs/apk/debug/app-debug.apk`.

La app no requiere Internet durante su ejecución. Android Studio sí necesita acceso a los repositorios la primera vez para descargar Gradle y dependencias.

## CSV de referencia
- `sample_data/batmon-20261217-1232.csv`: archivo de prueba inicial.
- `sample_data/batmon-20261230-2317.csv`: registro más largo (20.427 filas, mismas 12 columnas). Incluye los códigos `0x800000`, `0x800008`, `0x800800` y `0x801008`, además de los anteriores.

## Tabla de máscaras de bits
- Fuente: `docs/tabla_mascaras_bits.jpg`.
- Valor inicial incluido en la app: `app/src/main/assets/bit_masks_default.csv` (columnas `mask,kind,meaning`).
- En la app, pestaña Diccionario > Máscaras de bits: añadir, editar, eliminar o restaurar la tabla original. Los cambios se guardan en el dispositivo (`bit_masks.csv`).
- Los valores de `error_bits` se leen en hexadecimal (`0x800080` o `800080`).
- La columna `kind` (Protección, Advertencia, Estado, Fallo, Otro) es una clasificación orientativa que puede cambiarse.

## Límites conocidos de esta versión
- El CSV de referencia solo aporta voltaje mínimo/máximo de celda y delta; no contiene voltaje por celda individual.
- Los valores de `error_bits` se decodifican bit a bit con la tabla de máscaras. Un bit sin definición se muestra como tal; no se inventan interpretaciones.
- Los límites eléctricos no se presuponen: deben configurarse según química, modelo y especificación del fabricante.
- El historial persistente entre sesiones, comparación de baterías, filtros avanzados y edición de perfiles/umbrales están previstos para una siguiente iteración; esta base inicial no los presenta como terminados.
- El reconocimiento automático usa alias de encabezados conocidos. Si un CSV tiene nombres totalmente distintos, habrá que ampliar el mapeo o añadir un asistente de asignación de columnas.

## Privacidad
Todos los datos se procesan en el dispositivo. No se declara permiso INTERNET.
