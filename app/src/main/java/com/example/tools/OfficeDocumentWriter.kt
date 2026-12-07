package com.example.tools

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin, zero-dependency OpenXML (OOXML) writer for basic text-based conversions:
 * - Word (.docx): paragraphs per page with page breaks between pages
 * - Excel (.xlsx): rows & detected columns written into Sheet1
 * - PowerPoint (.pptx): one 16:9 slide per PDF page with title + body text
 *
 * All XML text is UTF-8 encoded and strictly sanitized against invalid XML 1.0 control characters,
 * ensuring full compatibility with English and Hindi (Devanagari) in Office, Google Docs/Sheets/Slides,
 * and LibreOffice.
 */
internal object OfficeDocumentWriter {

    private const val MAX_CELL_CHARS = 8_000
    private const val MAX_SLIDE_LINES = 24
    private const val MAX_SLIDE_CHARS_PER_LINE = 180

    fun writeDocx(
        pageTexts: List<String>,
        outputFile: File,
    ) {
        val safePages = pageTexts.ifEmpty { listOf("") }
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeUtf8Entry(zip, "[Content_Types].xml", DOCX_CONTENT_TYPES)
            writeUtf8Entry(zip, "_rels/.rels", DOCX_ROOT_RELS)
            writeUtf8Entry(zip, "word/_rels/document.xml.rels", DOCX_DOC_RELS)
            writeUtf8Entry(zip, "word/styles.xml", DOCX_STYLES)
            writeUtf8Entry(zip, "word/document.xml", buildDocxDocumentXml(safePages))
        }
    }

    fun writeXlsx(
        pageRows: List<List<List<String>>>,
        pageHeaderPrefix: String,
        outputFile: File,
    ) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeUtf8Entry(zip, "[Content_Types].xml", XLSX_CONTENT_TYPES)
            writeUtf8Entry(zip, "_rels/.rels", XLSX_ROOT_RELS)
            writeUtf8Entry(zip, "xl/_rels/workbook.xml.rels", XLSX_WORKBOOK_RELS)
            writeUtf8Entry(zip, "xl/workbook.xml", XLSX_WORKBOOK)
            writeUtf8Entry(zip, "xl/styles.xml", XLSX_STYLES)
            writeUtf8Entry(
                zip,
                "xl/worksheets/sheet1.xml",
                buildXlsxSheetXml(pageRows, pageHeaderPrefix),
            )
        }
    }

    fun writePptx(
        pageTexts: List<String>,
        slideTitlePrefix: String,
        outputFile: File,
    ) {
        val safePages = pageTexts.ifEmpty { listOf("") }
        val slideCount = safePages.size
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeUtf8Entry(zip, "[Content_Types].xml", buildPptxContentTypes(slideCount))
            writeUtf8Entry(zip, "_rels/.rels", PPTX_ROOT_RELS)
            writeUtf8Entry(zip, "ppt/_rels/presentation.xml.rels", buildPptxPresentationRels(slideCount))
            writeUtf8Entry(zip, "ppt/presentation.xml", buildPptxPresentationXml(slideCount))
            writeUtf8Entry(zip, "ppt/slideMasters/slideMaster1.xml", PPTX_SLIDE_MASTER)
            writeUtf8Entry(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", PPTX_SLIDE_MASTER_RELS)
            writeUtf8Entry(zip, "ppt/slideLayouts/slideLayout1.xml", PPTX_SLIDE_LAYOUT)
            writeUtf8Entry(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", PPTX_SLIDE_LAYOUT_RELS)
            writeUtf8Entry(zip, "ppt/theme/theme1.xml", PPTX_THEME)

            safePages.forEachIndexed { index, text ->
                val slideNum = index + 1
                writeUtf8Entry(
                    zip,
                    "ppt/slides/slide$slideNum.xml",
                    buildPptxSlideXml(
                        title = "$slideTitlePrefix $slideNum",
                        bodyText = text,
                    ),
                )
                writeUtf8Entry(
                    zip,
                    "ppt/slides/_rels/slide$slideNum.xml.rels",
                    PPTX_SLIDE_RELS,
                )
            }
        }
    }

    private fun buildDocxDocumentXml(pages: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""",
        )
        append("<w:body>")

        pages.forEachIndexed { pageIndex, rawText ->
            if (pageIndex > 0) {
                append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            }
            val paragraphs = splitIntoParagraphs(rawText)
            if (paragraphs.isEmpty()) {
                append("<w:p/>")
            } else {
                for (paragraph in paragraphs) {
                    val escaped = escapeXml(paragraph)
                    append(
                        """<w:p><w:r><w:t xml:space="preserve">$escaped</w:t></w:r></w:p>""",
                    )
                }
            }
        }

        append(
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>""",
        )
        append("</w:body></w:document>")
    }

    private fun buildXlsxSheetXml(
        pageRows: List<List<List<String>>>,
        pageHeaderPrefix: String,
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""",
        )

        var rowNumber = 1
        val showPageSeparators = pageRows.size > 1

        pageRows.forEachIndexed { pageIndex, rows ->
            if (showPageSeparators) {
                if (rowNumber > 1) {
                    rowNumber++ // blank visual spacer row between PDF pages
                }
                val marker = escapeXml("--- $pageHeaderPrefix ${pageIndex + 1} ---")
                append(
                    """<row r="$rowNumber"><c r="A$rowNumber" t="inlineStr"><is><t xml:space="preserve">$marker</t></is></c></row>""",
                )
                rowNumber++
            }

            for (cells in rows) {
                if (cells.isEmpty()) continue
                append("""<row r="$rowNumber">""")
                cells.forEachIndexed { colIndex, rawVal ->
                    val trimmed = rawVal.trim().take(MAX_CELL_CHARS)
                    if (trimmed.isNotEmpty()) {
                        val ref = "${columnIndexToName(colIndex)}$rowNumber"
                        if (isPlainExcelNumber(trimmed)) {
                            append("""<c r="$ref"><v>$trimmed</v></c>""")
                        } else {
                            val escaped = escapeXml(trimmed)
                            append(
                                """<c r="$ref" t="inlineStr"><is><t xml:space="preserve">$escaped</t></is></c>""",
                            )
                        }
                    }
                }
                append("</row>")
                rowNumber++
            }
        }

        append("</sheetData></worksheet>")
    }

    private fun buildPptxContentTypes(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>""")
        append("""<Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>""")
        append("""<Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
        append("""<Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
        for (i in 1..slideCount) {
            append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildPptxPresentationRels(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
        for (i in 1..slideCount) {
            val rId = i + 1
            append("""<Relationship Id="rId$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide$i.xml"/>""")
        }
        append("</Relationships>")
    }

    private fun buildPptxPresentationXml(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""",
        )
        append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
        append("<p:sldIdLst>")
        for (i in 1..slideCount) {
            val slideId = 255 + i
            val rId = i + 1
            append("""<p:sldId id="$slideId" r:id="rId$rId"/>""")
        }
        append("</p:sldIdLst>")
        // 16:9 widescreen slide dimensions in EMU (10in x 5.625in)
        append("""<p:sldSz cx="9144000" cy="5143500" type="screen16x9"/>""")
        append("""<p:notesSz cx="6858000" cy="9144000"/>""")
        append("</p:presentation>")
    }

    private fun buildPptxSlideXml(title: String, bodyText: String): String = buildString {
        val safeTitle = escapeXml(title)
        val rawLines = bodyText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val clippedLines = if (rawLines.size > MAX_SLIDE_LINES) {
            rawLines.take(MAX_SLIDE_LINES - 1) + "..."
        } else {
            rawLines
        }

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""",
        )
        append("<p:cSld><p:spTree>")
        append(
            """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>""",
        )

        // Title TextBox
        append(
            """<p:sp><p:nvSpPr><p:cNvPr id="2" name="Slide Title"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>""" +
                """<p:spPr><a:xfrm><a:off x="457200" y="274320"/><a:ext cx="8229600" cy="640080"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>""" +
                """<p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="2400" b="1"><a:solidFill><a:srgbClr val="007A3D"/></a:solidFill></a:rPr><a:t>$safeTitle</a:t></a:r></a:p></p:txBody></p:sp>""",
        )

        // Body TextBox
        append(
            """<p:sp><p:nvSpPr><p:cNvPr id="3" name="Page Text"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>""" +
                """<p:spPr><a:xfrm><a:off x="457200" y="1005840"/><a:ext cx="8229600" cy="3810000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>""" +
                """<p:txBody><a:bodyPr wrap="square"><a:normAutofit/></a:bodyPr><a:lstStyle/>""",
        )

        if (clippedLines.isEmpty()) {
            append("""<a:p><a:endParaRPr lang="en-US" sz="1400"/></a:p>""")
        } else {
            val fontSizeHundredths = when {
                clippedLines.size > 16 -> 1100
                clippedLines.size > 10 -> 1300
                else -> 1500
            }
            for (line in clippedLines) {
                val safeLine = escapeXml(line.take(MAX_SLIDE_CHARS_PER_LINE))
                append(
                    """<a:p><a:r><a:rPr lang="en-US" sz="$fontSizeHundredths"><a:solidFill><a:srgbClr val="1F2937"/></a:solidFill></a:rPr><a:t>$safeLine</a:t></a:r></a:p>""",
                )
            }
        }
        append("</p:txBody></p:sp>")
        append("</p:spTree></p:cSld></p:sld>")
    }

    internal fun splitIntoParagraphs(rawText: String): List<String> {
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isEmpty()) return emptyList()
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        for (line in normalized.split('\n')) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                if (current.isNotEmpty()) {
                    paragraphs.add(current.toString())
                    current.clear()
                }
            } else {
                if (current.isNotEmpty()) {
                    // Start a new paragraph if previous line looks sentence-ended or short heading
                    val prev = current.toString()
                    if (prev.endsWith(".") || prev.endsWith("।") || prev.endsWith(":") || prev.length < 48) {
                        paragraphs.add(prev)
                        current.clear()
                        current.append(trimmed)
                    } else {
                        current.append(' ').append(trimmed)
                    }
                } else {
                    current.append(trimmed)
                }
            }
        }
        if (current.isNotEmpty()) {
            paragraphs.add(current.toString())
        }
        return paragraphs
    }

    internal fun columnIndexToName(zeroBasedIndex: Int): String {
        var n = zeroBasedIndex
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun isPlainExcelNumber(value: String): Boolean {
        if (value.length > 15) return false
        if (value.startsWith("0") && value.length > 1 && !value.startsWith("0.")) return false
        return NUMBER_REGEX.matches(value)
    }

    internal fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> {
                    val code = ch.code
                    // Keep valid XML 1.0 characters only
                    val valid = code == 0x9 || code == 0xA || code == 0xD ||
                        (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
                    if (valid) sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun writeUtf8Entry(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private val NUMBER_REGEX = Regex("^-?\\d+(\\.\\d+)?$")

    private const val DOCX_CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
            """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
            """</Types>"""

    private const val DOCX_ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""" +
            """</Relationships>"""

    private const val DOCX_DOC_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            """</Relationships>"""

    private const val DOCX_STYLES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
            """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/>""" +
            """<w:pPr><w:spacing w:after="140" w:line="276" w:lineRule="auto"/></w:pPr>""" +
            """<w:rPr><w:sz w:val="22"/><w:szCs w:val="22"/></w:rPr></w:style></w:styles>"""

    private const val XLSX_CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
            """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" +
            """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            """</Types>"""

    private const val XLSX_ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private const val XLSX_WORKBOOK_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>""" +
            """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            """</Relationships>"""

    private const val XLSX_WORKBOOK =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""" +
            """<sheets><sheet name="Extracted Data" sheetId="1" r:id="rId1"/></sheets></workbook>"""

    private const val XLSX_STYLES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs>""" +
            """</styleSheet>"""

    private const val PPTX_ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>""" +
            """</Relationships>"""

    private const val PPTX_SLIDE_MASTER_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""" +
            """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>""" +
            """</Relationships>"""

    private const val PPTX_SLIDE_LAYOUT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>""" +
            """</Relationships>"""

    private const val PPTX_SLIDE_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>""" +
            """</Relationships>"""

    private const val PPTX_SLIDE_MASTER =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""" +
            """<p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>""" +
            """<p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>""" +
            """<p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>""" +
            """<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst></p:sldMaster>"""

    private const val PPTX_SLIDE_LAYOUT =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">""" +
            """<p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld></p:sldLayout>"""

    private const val PPTX_THEME =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="SmartDocTheme">""" +
            """<a:themeElements><a:clrScheme name="SmartDoc"><a:dk1><a:srgbClr val="111827"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1><a:dk2><a:srgbClr val="1F2937"/></a:dk2><a:lt2><a:srgbClr val="F5F7F6"/></a:lt2><a:accent1><a:srgbClr val="00BF63"/></a:accent1><a:accent2><a:srgbClr val="007A3D"/></a:accent2><a:accent3><a:srgbClr val="2563EB"/></a:accent3><a:accent4><a:srgbClr val="F59E0B"/></a:accent4><a:accent5><a:srgbClr val="7C3AED"/></a:accent5><a:accent6><a:srgbClr val="EA580C"/></a:accent6><a:hlink><a:srgbClr val="2563EB"/></a:hlink><a:folHlink><a:srgbClr val="7C3AED"/></a:folHlink></a:clrScheme>""" +
            """<a:fontScheme name="SmartDocFonts"><a:majorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont></a:fontScheme>""" +
            """<a:fmtScheme name="SmartDocFmt"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>""" +
            """</a:themeElements></a:theme>"""
}
