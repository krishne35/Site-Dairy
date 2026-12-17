package com.sitediary.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.sitediary.app.data.SiteDatabase
import com.sitediary.app.data.SiteSearchResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportResource(
    val category: String,
    val name: String,
    val quantity: String,
    val unit: String,
    val supplier: String,
    val amount: String
)

data class ExportPhoto(val name: String, val mimeType: String, val uri: String)
data class ExportJournal(val date: String, val notes: String, val photos: List<ExportPhoto>, val resources: List<ExportResource>)
data class ExportPayload(val title: String, val start: String, val end: String, val journals: List<ExportJournal>)
data class PdfResourceSummary(val category: String, val name: String, val unit: String, val quantity: Double, val records: Int, val amount: Double)

fun resourceSummary(items: List<ExportResource>): List<PdfResourceSummary> = items
    .groupBy { it.name.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
    .map { (_, rows) ->
        PdfResourceSummary(
            "All categories",
            rows.first().name.trim(),
            rows.first().unit.trim(),
            rows.sumOf { it.quantity.toDoubleOrNull() ?: 0.0 },
            rows.size,
            rows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 }
        )
    }
    .sortedWith(compareBy<PdfResourceSummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.unit })

fun queryDisplayName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }

fun createAndShareExport(context: Context, fileName: String, mimeType: String, writer: (Uri) -> Unit) {
    val exportDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
    val outputFile = File(exportDir, fileName)
    if (outputFile.exists()) outputFile.delete()
    val outputUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
    writer(outputUri)
    val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outputFile)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, shareUri)
        clipData = ClipData.newUri(context.contentResolver, fileName, shareUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share $fileName"))
}

fun writeReportXlsx(context: Context, uri: Uri, payload: ExportPayload) {
    val rows = buildString {
        append("<row r=\"1\">")
        listOf("Date", "Journal Notes", "Category", "Resource", "Quantity", "Unit", "Supplier", "Amount")
            .forEachIndexed { i, value -> append(cell(i, 1, value, true)) }
        append("</row>")
        var rowNumber = 2
        payload.journals.forEach { journal ->
            if (journal.resources.isEmpty()) {
                append("<row r=\"$rowNumber\">")
                listOf(journal.date, journal.notes, "", "", "", "", "", "")
                    .forEachIndexed { i, value -> append(cell(i, rowNumber, value, false)) }
                append("</row>")
                rowNumber++
            }
            journal.resources.forEach { resource ->
                append("<row r=\"$rowNumber\">")
                listOf(
                    journal.date, journal.notes, resource.category, resource.name,
                    resource.quantity, resource.unit, resource.supplier, resource.amount
                ).forEachIndexed { i, value -> append(cell(i, rowNumber, value, false)) }
                append("</row>")
                rowNumber++
            }
        }
    }
    fun entry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
    val types = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>"
    val sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"1\" width=\"16\"/><col min=\"2\" max=\"3\" width=\"28\"/><col min=\"4\" max=\"6\" width=\"16\"/><col min=\"7\" max=\"7\" width=\"24\"/><col min=\"8\" max=\"8\" width=\"18\"/></cols><sheetData>$rows</sheetData><autoFilter ref=\"A1:H${payload.journals.sumOf { maxOf(1, it.resources.size) } + 1}\"/></worksheet>"
    context.contentResolver.openOutputStream(uri)?.use { output ->
        ZipOutputStream(output).use { zip ->
            entry(zip, "[Content_Types].xml", types)
            entry(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            entry(zip, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Site Diary Report\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
            entry(zip, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            entry(zip, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF465C79\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf xfId=\"0\"/><xf xfId=\"0\" fontId=\"1\" fillId=\"1\" applyFont=\"1\" applyFill=\"1\"/></cellXfs></styleSheet>")
            entry(zip, "xl/worksheets/sheet1.xml", sheet)
        }
    } ?: error("Cannot open Excel destination")
}

private fun moneyForReport(amount: Double): String = "₹${String.format(Locale.getDefault(), "%,.2f", amount)}"

fun writePdfReport(context: Context, uri: Uri, payload: ExportPayload) {
    val pageWidth = 595
    val pageHeight = 842
    val left = 40f
    val right = 555f
    val paperColor = AndroidColor.rgb(250, 247, 237)
    val ink = AndroidColor.rgb(55, 52, 47)
    val mutedInk = AndroidColor.rgb(112, 104, 91)
    val rule = AndroidColor.rgb(190, 178, 153)
    val document = PdfDocument()
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = 9.5f
        typeface = Typeface.create("serif", Typeface.NORMAL)
    }
    var pageNumber = 0
    lateinit var page: PdfDocument.Page
    lateinit var canvas: AndroidCanvas
    var y = 0f

    fun drawHeader() {
        canvas.drawColor(paperColor)
        val masthead = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 15f
            isFakeBoldText = true
            letterSpacing = 1.5f
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 8.5f
            typeface = Typeface.create("serif", Typeface.NORMAL)
        }
        canvas.drawText("SITE DIARY", left, 31f, masthead)
        val generatedDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(generatedDate, right - datePaint.measureText(generatedDate), 30f, datePaint)
        canvas.drawLine(left, 43f, right, 43f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rule
            strokeWidth = 0.8f
        })
    }

    fun beginPage() {
        pageNumber++
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = page.canvas
        drawHeader()
        y = 76f
    }

    fun finishPage() {
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 8f
            typeface = Typeface.create("serif", Typeface.NORMAL)
        }
        canvas.drawLine(left, 805f, right, 805f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = rule
            strokeWidth = 0.7f
        })
        val label = "—  $pageNumber  —"
        canvas.drawText(label, (pageWidth - footer.measureText(label)) / 2f, 822f, footer)
        document.finishPage(page)
    }

    fun ensureSpace(height: Float) {
        if (y + height > 785f) {
            finishPage()
            beginPage()
        }
    }

    fun drawWrapped(
        text: String,
        x: Float = left,
        size: Float = 9.5f,
        bold: Boolean = false,
        color: Int = ink,
        lineGap: Float = 4f
    ) {
        val p = Paint(body).apply {
            textSize = size
            isFakeBoldText = bold
            this.color = color
        }
        val available = right - x
        val words = text.replace("\n", " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        words.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (p.measureText(candidate) <= available) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines += current.toString()
                var remainder = word
                while (p.measureText(remainder) > available && remainder.isNotEmpty()) {
                    var cut = 1
                    while (cut < remainder.length && p.measureText(remainder.substring(0, cut + 1)) <= available) cut++
                    lines += remainder.substring(0, cut)
                    remainder = remainder.substring(cut)
                }
                current = StringBuilder(remainder)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        val lineHeight = size + lineGap
        lines.forEach { line ->
            ensureSpace(lineHeight)
            canvas.drawText(line, x, y, p)
            y += lineHeight
        }
    }

    try {
        beginPage()
        val titlePaint = Paint(body).apply {
            textSize = 16f
            isFakeBoldText = true
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        canvas.drawText("FIELD RECORDS / WEEKLY REPORT", left, y, titlePaint)
        y += 27f
        drawWrapped("Period: ${payload.start} to ${payload.end}", size = 9f, color = mutedInk)
        drawWrapped("Generated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())}", size = 9f, color = mutedInk)
        y += 10f

        val allResources = payload.journals.flatMap { it.resources }
        drawWrapped("${payload.journals.size} journal entries   ·   ${allResources.size} resource records", size = 9f, color = mutedInk)
        y += 8f
        drawWrapped("RESOURCE SUMMARY", size = 10f, bold = true, color = ink)
        val summary = resourceSummary(allResources)
        if (summary.isEmpty()) drawWrapped("No resource records in the selected period.", size = 9f, color = mutedInk)
        else summary.forEach { item ->
            val amountLabel = if (item.amount > 0.0) "  ·  ₹${String.format(Locale.getDefault(), "%,.2f", item.amount)}" else ""
            drawWrapped(
                "${item.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", item.quantity)} ${item.unit}  ·  ${item.records} records$amountLabel",
                x = left + 8f, size = 8.8f, lineGap = 3f
            )
        }
        y += 12f
        val supplierSummary = allResources.groupBy { it.supplier.trim().ifBlank { "Unspecified supplier" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
        if (supplierSummary.isNotEmpty()) {
            drawWrapped("SUPPLIER SUMMARY", size = 10f, bold = true, color = ink)
            supplierSummary.forEach { (name, entries) ->
                drawWrapped(name, x = left + 8f, size = 9f, bold = true, color = ink, lineGap = 2f)
                val materials = entries.groupBy { it.name.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
                materials.values.forEach { rows ->
                    val first = rows.first()
                    val quantity = rows.sumOf { it.quantity.toDoubleOrNull() ?: 0.0 }
                    val suppliedAmountRows = rows.filter { it.amount.toDoubleOrNull() != null }
                    val amountLabel = if (suppliedAmountRows.isNotEmpty()) "  ·  ${moneyForReport(suppliedAmountRows.sumOf { it.amount.toDoubleOrNull() ?: 0.0 })}" else ""
                    drawWrapped("${first.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", quantity)} ${first.unit}$amountLabel", x = left + 18f, size = 8.5f, lineGap = 2f)
                }
            }
            y += 10f
        }
        val categorySummary = allResources.groupBy { it.category.trim().ifBlank { "Uncategorised" } }
            .map { (name, entries) -> name to entries.sumOf { it.amount.toDoubleOrNull() ?: 0.0 } }
            .sortedByDescending { it.second }
        if (categorySummary.isNotEmpty()) {
            drawWrapped("CATEGORY EXPENDITURE", size = 10f, bold = true, color = ink)
            categorySummary.forEach { (name, amount) -> drawWrapped("$name  ·  ${moneyForReport(amount)}", x = left + 8f, size = 8.8f, lineGap = 3f) }
            y += 10f
        }

        if (payload.journals.isEmpty()) {
            drawWrapped("No journal entries were recorded during this period.", size = 10f, color = mutedInk)
        } else {
            payload.journals.forEachIndexed { index, journal ->
                ensureSpace(34f)
                canvas.drawLine(left, y, right, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = rule
                    strokeWidth = 0.55f
                })
                y += 17f
                drawWrapped("${journal.date}   ·   ENTRY ${index + 1}", size = 9f, bold = true, color = mutedInk, lineGap = 3f)
                if (journal.notes.isNotBlank()) {
                    drawWrapped(journal.notes, x = left, size = 10f, bold = true, lineGap = 4f)
                } else {
                    drawWrapped("No journal notes", x = left, size = 9f, color = mutedInk)
                }
                if (journal.resources.isEmpty()) {
                    drawWrapped("No resource entries", x = left + 10f, size = 9f, color = mutedInk)
                } else {
                    journal.resources.forEach { resource ->
                        val details = buildString {
                            append("${resource.category}  ·  ${resource.name}  ·  ${resource.quantity} ${resource.unit}")
                            if (resource.supplier.isNotBlank()) append("  ·  ${resource.supplier}")
                            if (resource.amount.isNotBlank()) append("  ·  ₹${resource.amount}")
                        }
                        drawWrapped(details, x = left + 10f, size = 9f, lineGap = 4f)
                    }
                }
                y += 12f
            }
        }
        finishPage()
        context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) }
            ?: error("Cannot open PDF destination")
    } finally {
        document.close()
    }
}

fun exportSearchResultsPdf(context: Context, @Suppress("UNUSED_PARAMETER") db: SiteDatabase, uri: Uri, results: List<SiteSearchResult>) {
    val document = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f }
    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    var canvas = page.canvas
    var y = 74f
    val ink = AndroidColor.rgb(55, 52, 47)
    fun drawDiaryHeader() {
        canvas.drawColor(AndroidColor.rgb(250, 247, 237))
        val top = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 9f
            typeface = Typeface.create("serif", Typeface.NORMAL)
        }
        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(dateLabel, 455f, 30f, top)
        canvas.drawText("SITE DIARY", 40f, 31f, Paint(top).apply { textSize = 15f; isFakeBoldText = true; letterSpacing = 1.5f })
        canvas.drawLine(40f, 43f, 555f, 43f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.rgb(190, 178, 153); strokeWidth = 0.8f })
    }
    drawDiaryHeader()
    fun newPage() {
        document.finishPage(page)
        pageNumber++
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        canvas = page.canvas
        y = 74f
        paint.textSize = 10f
        drawDiaryHeader()
    }
    fun line(text: String, indent: Float = 40f, size: Float = 10f) {
        paint.textSize = size
        text.chunked(105).forEach { part ->
            if (y > 790f) newPage()
            canvas.drawText(part, indent, y, paint)
            y += size + 5f
        }
    }
    canvas.drawText("FIELD RECORDS / SEARCH REPORT", 40f, y, Paint(paint).apply {
        textSize = 14f; isFakeBoldText = true; typeface = Typeface.create("serif", Typeface.BOLD); color = ink
    })
    y += 28f
    canvas.drawText("Generated: ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())}", 40f, y, paint)
    y += 24f
    canvas.drawText("Matching resource records: ${results.size}", 40f, y, paint)
    y += 22f
    val projectGroups = results.groupBy { it.projectId to it.projectName }
        .toSortedMap(compareBy<Pair<String, String>> { it.second.lowercase(Locale.getDefault()) })
    line("PROJECT-WISE RESOURCE SUMMARY", size = 11f)
    if (projectGroups.isEmpty()) line("No resource records in the selected data.", 48f, 9f)
    projectGroups.forEach { (project, projectRows) ->
        if (y > 745f) newPage()
        line("PROJECT: ${project.second}", size = 11f)
        val summary = projectRows.groupBy { it.resourceName.trim().lowercase(Locale.ROOT) to it.unit.trim().lowercase(Locale.ROOT) }
            .map { (_, rows) ->
                PdfResourceSummary(
                    "All categories", rows.first().resourceName.trim(), rows.first().unit.trim(),
                    rows.sumOf { it.quantity }, rows.size, rows.sumOf { it.amount ?: 0.0 }
                )
            }
            .sortedWith(compareBy<PdfResourceSummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.unit })
        summary.forEach { item ->
            val amountLabel = if (item.amount > 0.0) "  ·  ₹${String.format(Locale.getDefault(), "%,.2f", item.amount)}" else ""
            line("${item.name}  ·  ${String.format(Locale.getDefault(), "%,.2f", item.quantity)} ${item.unit}  ·  ${item.records} records$amountLabel", 48f, 9f)
        }
        y += 8f
    }
    projectGroups.forEach { (project, projectRows) ->
        if (y > 700f) newPage()
        line("PROJECT: ${project.second} – DETAILED ENTRIES", size = 11f)
        projectRows.forEachIndexed { index, r ->
            if (y > 700f) newPage()
            line("${index + 1}. ${r.resourceName}  ·  ${r.date}", size = 12f)
            line("Category: ${r.category}    Quantity: ${r.quantity} ${r.unit}", 52f)
            if (r.supplier.isNotBlank()) line("Supplier: ${r.supplier}", 52f)
            r.amount?.let { line("Purchase amount: ${String.format(Locale.getDefault(), "%.2f", it)}", 52f) }
            if (r.description.isNotBlank()) line("Journal notes: ${r.description}", 52f)
            y += 12f
        }
    }
    canvas.drawText("—  $pageNumber  —", 275f, 820f, Paint(paint).apply {
        textSize = 9f; color = ink; typeface = Typeface.create("serif", Typeface.NORMAL)
    })
    document.finishPage(page)
    try {
        context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) } ?: error("Cannot open PDF destination")
    } finally {
        document.close()
    }
}

private fun xmlEscape(value: String): String =
    value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

fun exportSearchResultsXlsx(context: Context, uri: Uri, results: List<SiteSearchResult>) {
    val rows = buildString {
        append("<row r=\"1\">")
        val headers = listOf("Project", "Date", "Material", "Category", "Quantity", "Unit", "Supplier", "Purchase Amount", "Journal Notes")
        headers.forEachIndexed { i, v -> append(cell(i, 1, v, true)) }
        append("</row>")
        var row = 2
        results.groupBy { it.projectId to it.projectName }
            .toSortedMap(compareBy<Pair<String, String>> { it.second.lowercase(Locale.getDefault()) })
            .forEach { (project, projectRows) ->
                append("<row r=\"$row\">")
                append(cell(0, row, "PROJECT: ${project.second}", true))
                append("</row>")
                row++
                projectRows.forEach { item ->
                    append("<row r=\"$row\">")
                    val values = listOf(
                        item.projectName, item.date, item.resourceName, item.category,
                        item.quantity.toString(), item.unit, item.supplier,
                        item.amount?.toString().orEmpty(), item.description
                    )
                    values.forEachIndexed { col, value -> append(cell(col, row, value, false)) }
                    append("</row>")
                    row++
                }
            }
    }
    fun zipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
    val contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>"
    val sheetXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"1\" width=\"24\"/><col min=\"2\" max=\"2\" width=\"16\"/><col min=\"3\" max=\"4\" width=\"22\"/><col min=\"5\" max=\"6\" width=\"13\"/><col min=\"7\" max=\"7\" width=\"24\"/><col min=\"8\" max=\"8\" width=\"18\"/><col min=\"9\" max=\"9\" width=\"42\"/></cols><sheetData>$rows</sheetData><autoFilter ref=\"A1:I${results.size + results.map { it.projectId }.distinct().size + 1}\"/></worksheet>"
    context.contentResolver.openOutputStream(uri)?.use { output ->
        ZipOutputStream(output).use { z ->
            zipEntry(z, "[Content_Types].xml", contentTypes)
            zipEntry(z, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            zipEntry(z, "xl/workbook.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Search Results\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
            zipEntry(z, "xl/_rels/workbook.xml.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            zipEntry(z, "xl/styles.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF625B71\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf xfId=\"0\"/><xf xfId=\"0\" fontId=\"1\" fillId=\"1\" applyFont=\"1\" applyFill=\"1\"/></cellXfs></styleSheet>")
            zipEntry(z, "xl/worksheets/sheet1.xml", sheetXml)
        }
    } ?: error("Cannot open Excel destination")
}

private fun cell(col: Int, row: Int, value: String, header: Boolean): String {
    val ref = buildString {
        var n = col + 1
        while (n > 0) {
            val r = (n - 1) % 26
            insert(0, ('A'.code + r).toChar())
            n = (n - 1) / 26
        }
        append(row)
    }
    val style = if (header) " s=\"1\"" else ""
    return "<c r=\"$ref\" t=\"inlineStr\"$style><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>"
}
