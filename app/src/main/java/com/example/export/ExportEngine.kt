package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.database.DictionaryDao
import com.example.database.DictionaryEntryEntity
import com.example.database.NoteDao
import com.example.database.NoteEntity
import com.example.database.StyleDao
import com.example.database.StyleEntity
import com.example.speech.TranscriptSegment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class ExportFormat(val ext: String, val mimeType: String, val label: String) {
    TXT("txt", "text/plain", "TXT"),
    MARKDOWN("md", "text/markdown", "Markdown"),
    JSON("json", "application/json", "JSON"),
    PDF("pdf", "application/pdf", "PDF"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX"),
    SRT("srt", "application/x-subrip", "SRT Subtitles"),
    VTT("vtt", "text/vtt", "WebVTT Subtitles"),
    ZIP("zip", "application/zip", "ZIP Backup")
}

interface ExportProvider {
    suspend fun exportNotes(notes: List<NoteEntity>, format: ExportFormat): File
    fun shareFile(file: File, mimeType: String)
}

class AutoPenExportEngine(
    private val context: Context,
    private val noteDao: NoteDao,
    private val styleDao: StyleDao,
    private val dictionaryDao: DictionaryDao
) : ExportProvider {

    private val exportDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    override suspend fun exportNotes(notes: List<NoteEntity>, format: ExportFormat): File =
        withContext(Dispatchers.IO) {
            require(notes.isNotEmpty()) { "No notes selected for export" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val baseName = if (notes.size == 1) {
                notes.first().title.replace(Regex("[^\\p{L}\\p{N}_-]"), "_").take(32).ifBlank { "note" }
            } else {
                "autopen_export_$stamp"
            }
            val outFile = File(exportDir, "$baseName.${format.ext}")
            when (format) {
                ExportFormat.TXT -> outFile.writeText(renderPlainText(notes))
                ExportFormat.MARKDOWN -> outFile.writeText(renderMarkdown(notes))
                ExportFormat.JSON -> outFile.writeText(renderJson(notes))
                ExportFormat.PDF -> writePdf(notes, outFile)
                ExportFormat.DOCX -> writeDocx(notes, outFile)
                ExportFormat.SRT -> outFile.writeText(renderSubtitles(notes, isVtt = false))
                ExportFormat.VTT -> outFile.writeText(renderSubtitles(notes, isVtt = true))
                ExportFormat.ZIP -> writeFullBackupZip(notes, outFile)
            }
            outFile
        }

    override fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Экспорт AutoPen").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun sharePlainText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться текстом").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    suspend fun exportFullLibraryZip(): File = withContext(Dispatchers.IO) {
        val allNotes = noteDao.getAllNonTrashedOnce()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val zipFile = File(exportDir, "autopen_backup_$stamp.zip")
        writeFullBackupZip(allNotes, zipFile)
        zipFile
    }

    suspend fun importBackupZip(uri: Uri): Int = withContext(Dispatchers.IO) {
        var importedCount = 0
        val recordingsDir = File(context.filesDir, "recordings").apply { mkdirs() }
        var backupJsonStr: String? = null

        context.contentResolver.openInputStream(uri)?.use { rawIn ->
            ZipInputStream(rawIn).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name
                        if (name == "autopen_backup.json") {
                            backupJsonStr = zis.readBytes().decodeToString()
                        } else if (name.startsWith("audio/")) {
                            val safeName = File(name).name
                            val dest = File(recordingsDir, safeName)
                            FileOutputStream(dest).use { out -> zis.copyTo(out) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        backupJsonStr?.let { raw ->
            val root = JSONObject(raw)
            val notesArr = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until notesArr.length()) {
                val o = notesArr.getJSONObject(i)
                val audioName = o.optString("audioFileName", "")
                val restoredAudio = if (audioName.isNotBlank()) {
                    File(recordingsDir, audioName).takeIf { it.exists() }?.absolutePath
                } else null
                noteDao.insert(
                    NoteEntity(
                        title = o.optString("title", "Imported Note"),
                        originalTranscript = o.optString("originalTranscript", ""),
                        processedText = o.optString("processedText", ""),
                        audioFilePath = restoredAudio,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                        folder = o.optString("folder", "Inbox"),
                        tagsCsv = o.optString("tagsCsv", ""),
                        styleId = o.optString("styleId", "smart_dictation"),
                        sourceLanguage = o.optString("sourceLanguage", "auto"),
                        targetLanguage = o.optString("targetLanguage", "ru-RU"),
                        modelUsed = o.optString("modelUsed", "imported"),
                        providerId = o.optString("providerId", "imported"),
                        isFavorite = o.optBoolean("isFavorite", false),
                        isPinned = o.optBoolean("isPinned", false),
                        durationMs = o.optLong("durationMs", 0L),
                        segmentsJson = o.optString("segmentsJson", "[]")
                    )
                )
                importedCount++
            }
            val stylesArr = root.optJSONArray("customStyles") ?: JSONArray()
            for (i in 0 until stylesArr.length()) {
                val s = stylesArr.getJSONObject(i)
                styleDao.upsert(
                    StyleEntity(
                        id = s.getString("id"),
                        name = s.getString("name"),
                        category = s.optString("category", "Пользовательские"),
                        systemPrompt = s.getString("systemPrompt"),
                        tone = s.optString("tone", "balanced"),
                        length = s.optString("length", "medium"),
                        detailLevel = s.optString("detailLevel", "medium"),
                        outputFormat = s.optString("outputFormat", "markdown"),
                        isCustom = true,
                        sampleWriting = s.optString("sampleWriting", "")
                    )
                )
            }
            val dictArr = root.optJSONArray("dictionary") ?: JSONArray()
            for (i in 0 until dictArr.length()) {
                val d = dictArr.getJSONObject(i)
                dictionaryDao.insert(
                    DictionaryEntryEntity(
                        term = d.getString("term"),
                        phoneticHint = d.optString("phoneticHint", ""),
                        category = d.optString("category", "Project")
                    )
                )
            }
        }
        importedCount
    }

    private fun renderPlainText(notes: List<NoteEntity>): String =
        notes.joinToString("\n\n====================\n\n") { n ->
            "${n.title}\nFolder: ${n.folder} | Style: ${n.styleId}\n\n${n.processedText}\n\n[Original Transcript]\n${n.originalTranscript}"
        }

    private fun renderMarkdown(notes: List<NoteEntity>): String =
        notes.joinToString("\n\n---\n\n") { n ->
            val tags = if (n.tags.isNotEmpty()) n.tags.joinToString(" ") { "#$it" } else ""
            "# ${n.title}\n\n*Folder:* `${n.folder}` · *Model:* `${n.modelUsed}` ${if (tags.isNotBlank()) "· $tags" else ""}\n\n${n.processedText}\n\n<details>\n<summary>Original Transcript</summary>\n\n${n.originalTranscript}\n\n</details>"
        }

    private fun renderJson(notes: List<NoteEntity>): String {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("folder", n.folder)
                put("tags", JSONArray(n.tags))
                put("styleId", n.styleId)
                put("sourceLanguage", n.sourceLanguage)
                put("targetLanguage", n.targetLanguage)
                put("modelUsed", n.modelUsed)
                put("createdAt", n.createdAt)
                put("updatedAt", n.updatedAt)
                put("processedText", n.processedText)
                put("originalTranscript", n.originalTranscript)
                put("segments", JSONArray(n.segmentsJson))
            })
        }
        return JSONObject().apply { put("notes", arr) }.toString(2)
    }

    private fun renderSubtitles(notes: List<NoteEntity>, isVtt: Boolean): String {
        val allSegments = notes.flatMap { TranscriptSegment.listFromJson(it.segmentsJson) }
        if (allSegments.isEmpty()) {
            throw IllegalStateException("В выбранных заметках нет реальных временных меток распознавания речи (SRT/VTT не генерирует фиктивные таймкоды).")
        }
        val sb = StringBuilder()
        if (isVtt) sb.append("WEBVTT\n\n")
        allSegments.forEachIndexed { index, seg ->
            if (!isVtt) sb.append("${index + 1}\n")
            val start = formatTimestamp(seg.startMs, isVtt)
            val end = formatTimestamp(seg.endMs.coerceAtLeast(seg.startMs + 200L), isVtt)
            sb.append("$start --> $end\n${seg.text.trim()}\n\n")
        }
        return sb.toString()
    }

    private fun formatTimestamp(ms: Long, isVtt: Boolean): String {
        val hours = ms / 3_600_000
        val mins = (ms % 3_600_000) / 60_000
        val secs = (ms % 60_000) / 1000
        val millis = ms % 1000
        val sep = if (isVtt) '.' else ','
        return String.format(Locale.US, "%02d:%02d:%02d%c%03d", hours, mins, secs, sep, millis)
    }

    private fun writePdf(notes: List<NoteEntity>, outFile: File) {
        val pdf = PdfDocument()
        val pageW = 595
        val pageH = 842
        val margin = 44
        val contentW = pageW - margin * 2
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 18f
            isFakeBoldText = true
            color = 0xFF0F172A.toInt()
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 12f
            color = 0xFF1E293B.toInt()
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = margin.toFloat()

        fun nextPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = page.canvas
            y = margin.toFloat()
        }

        notes.forEach { n ->
            val titleLayout = StaticLayout.Builder.obtain(n.title, 0, n.title.length, titlePaint, contentW).build()
            if (y + titleLayout.height > pageH - margin) nextPage()
            canvas.save()
            canvas.translate(margin.toFloat(), y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 10f

            val paragraphs = n.processedText.split("\n")
            paragraphs.forEach { para ->
                val line = para.ifEmpty { " " }
                val layout = StaticLayout.Builder.obtain(line, 0, line.length, bodyPaint, contentW).build()
                if (y + layout.height > pageH - margin) nextPage()
                canvas.save()
                canvas.translate(margin.toFloat(), y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 4f
            }
            y += 20f
        }
        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
    }

    private fun writeDocx(notes: List<NoteEntity>, outFile: File) {
        val bodyXml = StringBuilder()
        notes.forEach { n ->
            bodyXml.append(paragraphXml(n.title, bold = true))
            n.processedText.split("\n").forEach { line ->
                bodyXml.append(paragraphXml(line, bold = false))
            }
            bodyXml.append(paragraphXml("", bold = false))
        }
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$bodyXml<w:sectPr/></w:body>
</w:document>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rels)
            addEntry("word/document.xml", documentXml)
        }
    }

    private fun paragraphXml(text: String, bold: Boolean): String {
        val esc = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val rPr = if (bold) "<w:rPr><w:b/></w:rPr>" else ""
        return "<w:p><w:r>$rPr<w:t xml:space=\"preserve\">$esc</w:t></w:r></w:p>"
    }

    private suspend fun writeFullBackupZip(notes: List<NoteEntity>, outFile: File) {
        val styles = styleDao.getAllStylesOnce().filter { it.isCustom }
        val dict = dictionaryDao.getEntriesOnce()
        val notesArr = JSONArray()
        notes.forEach { n ->
            notesArr.put(JSONObject().apply {
                put("title", n.title)
                put("originalTranscript", n.originalTranscript)
                put("processedText", n.processedText)
                put("audioFileName", n.audioFilePath?.let { File(it).name } ?: "")
                put("createdAt", n.createdAt)
                put("updatedAt", n.updatedAt)
                put("folder", n.folder)
                put("tagsCsv", n.tagsCsv)
                put("styleId", n.styleId)
                put("sourceLanguage", n.sourceLanguage)
                put("targetLanguage", n.targetLanguage)
                put("modelUsed", n.modelUsed)
                put("providerId", n.providerId)
                put("isFavorite", n.isFavorite)
                put("isPinned", n.isPinned)
                put("durationMs", n.durationMs)
                put("segmentsJson", n.segmentsJson)
            })
        }
        val stylesArr = JSONArray()
        styles.forEach { s ->
            stylesArr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("category", s.category)
                put("systemPrompt", s.systemPrompt)
                put("tone", s.tone)
                put("length", s.length)
                put("detailLevel", s.detailLevel)
                put("outputFormat", s.outputFormat)
                put("sampleWriting", s.sampleWriting)
            })
        }
        val dictArr = JSONArray()
        dict.forEach { d ->
            dictArr.put(JSONObject().apply {
                put("term", d.term)
                put("phoneticHint", d.phoneticHint)
                put("category", d.category)
            })
        }
        val root = JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("notes", notesArr)
            put("customStyles", stylesArr)
            put("dictionary", dictArr)
        }

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            zos.putNextEntry(ZipEntry("autopen_backup.json"))
            zos.write(root.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            notes.mapNotNull { it.audioFilePath?.let(::File) }
                .filter { it.exists() }
                .distinctBy { it.name }
                .forEach { audioFile ->
                    zos.putNextEntry(ZipEntry("audio/${audioFile.name}"))
                    audioFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
        }
    }
}
