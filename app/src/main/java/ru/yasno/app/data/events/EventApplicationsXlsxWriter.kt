package ru.yasno.app.data.events

import ru.yasno.app.data.remote.EventApplicationExportRowResponse
import ru.yasno.app.data.remote.EventApplicationsExportPageResponse
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventApplicationsXlsxWriter
    @Inject
    constructor() {
        suspend fun write(
            outputStream: OutputStream,
            firstPage: EventApplicationsExportPageResponse,
            statusFilter: String?,
            loadNextPage: suspend (cursor: String?) -> EventApplicationsExportPageResponse,
            onProgress: (Int) -> Unit = {},
        ) {
            ZipOutputStream(outputStream.buffered()).use { zip ->
                zip.writeEntry("[Content_Types].xml", contentTypesXml())
                zip.writeEntry("_rels/.rels", rootRelationshipsXml())
                zip.writeEntry("xl/workbook.xml", workbookXml())
                zip.writeEntry("xl/_rels/workbook.xml.rels", workbookRelationshipsXml())
                zip.writeEntry("xl/styles.xml", stylesXml())

                var currentPage = firstPage
                val includeSensitiveColumns = currentPage.applications.any { it.passportData != null || it.snils != null }
                var totalRows = 0

                zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
                zip.writeUtf8(worksheetStartXml("Заявки"))
                writeApplicationsHeader(zip, includeSensitiveColumns)
                var sheetRowNumber = 2

                while (true) {
                    currentPage.applications.forEach { application ->
                        writeApplicationRow(zip, sheetRowNumber, application, includeSensitiveColumns)
                        sheetRowNumber += 1
                    }
                    totalRows += currentPage.applications.size
                    onProgress(totalRows)

                    if (!currentPage.hasMore || currentPage.nextCursor.isNullOrBlank()) {
                        break
                    }
                    currentPage = loadNextPage(currentPage.nextCursor)
                }

                zip.writeUtf8(worksheetEndXml())
                zip.closeEntry()

                zip.writeEntry(
                    "xl/worksheets/sheet2.xml",
                    infoSheetXml(
                        page = firstPage,
                        totalRows = totalRows,
                        statusFilter = statusFilter,
                    ),
                )
            }
        }

        private fun writeApplicationsHeader(
            zip: ZipOutputStream,
            includeSensitiveColumns: Boolean,
        ) {
            val headers =
                buildList {
                    addAll(
                        listOf(
                            "№",
                            "ID заявки",
                            "Статус заявки",
                            "Дата подачи",
                            "ФИО пользователя",
                            "Email",
                            "Телефон",
                            "Университет",
                            "Группа/курс",
                            "Комментарий к заявке",
                            "Согласие на обработку персональных данных",
                            "Дата последнего обновления заявки",
                        ),
                    )
                    if (includeSensitiveColumns) {
                        add("Паспортные данные")
                        add("СНИЛС")
                    }
                }
            writeRow(zip, 1, headers)
        }

        private fun writeApplicationRow(
            zip: ZipOutputStream,
            sheetRowNumber: Int,
            application: EventApplicationExportRowResponse,
            includeSensitiveColumns: Boolean,
        ) {
            val values =
                buildList {
                    add(application.rowNumber.toString())
                    add(application.applicationId)
                    add(application.status)
                    add(application.createdAt)
                    add(application.userFullName)
                    add(application.email.orEmpty())
                    add(application.phone.orEmpty())
                    add(application.universityName.orEmpty())
                    add(application.groupOrCourse.orEmpty())
                    add(application.comment.orEmpty())
                    add(if (application.personalDataConsent) "Да" else "Нет")
                    add(application.updatedAt.orEmpty())
                    if (includeSensitiveColumns) {
                        add(application.passportData.orEmpty())
                        add(application.snils.orEmpty())
                    }
                }
            writeRow(zip, sheetRowNumber, values)
        }

        private fun infoSheetXml(
            page: EventApplicationsExportPageResponse,
            totalRows: Int,
            statusFilter: String?,
        ): String =
            buildString {
                append(worksheetStartXml("Информация"))
                val event = page.event
                val rows =
                    listOf(
                        "Название мероприятия" to event.eventTitle,
                        "ID мероприятия" to event.eventId,
                        "Дата/время мероприятия" to event.eventDateTime,
                        "СНО/организатор" to listOfNotNull(event.snoName, event.organizerName).joinToString(" / "),
                        "Дата формирования выгрузки" to page.generatedAt,
                        "Пользователь, сформировавший выгрузку" to page.generatedBy.orEmpty(),
                        "Количество выгруженных заявок" to totalRows.toString(),
                        "Статус-фильтр" to statusFilter.orEmpty(),
                    )
                rows.forEachIndexed { index, (name, value) ->
                    append(rowXml(index + 1, listOf(name, value)))
                }
                append(worksheetEndXml())
            }

        private fun writeRow(
            zip: ZipOutputStream,
            rowNumber: Int,
            values: List<String>,
        ) {
            zip.writeUtf8(rowXml(rowNumber, values))
        }

        private fun rowXml(
            rowNumber: Int,
            values: List<String>,
        ): String =
            buildString {
                append("<row r=\"")
                append(rowNumber)
                append("\">")
                values.forEachIndexed { index, value ->
                    val cellRef = "${columnName(index + 1)}$rowNumber"
                    append("<c r=\"")
                    append(cellRef)
                    append("\" t=\"inlineStr\"><is><t>")
                    append(value.excelSafeValue().escapeXml())
                    append("</t></is></c>")
                }
                append("</row>")
            }

        private fun worksheetStartXml(name: String): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetPr><pageSetUpPr fitToPage="false"/></sheetPr><dimension ref="A1"/><sheetViews><sheetView workbookViewId="0"/></sheetViews><sheetFormatPr defaultRowHeight="15"/><sheetData>"""

        private fun worksheetEndXml(): String = "</sheetData></worksheet>"

        private fun contentTypesXml(): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""

        private fun rootRelationshipsXml(): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

        private fun workbookXml(): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Заявки" sheetId="1" r:id="rId1"/><sheet name="Информация" sheetId="2" r:id="rId2"/></sheets></workbook>"""

        private fun workbookRelationshipsXml(): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""

        private fun stylesXml(): String =
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts><fills count="1"><fill><patternFill patternType="none"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs></styleSheet>"""

        private fun ZipOutputStream.writeEntry(
            path: String,
            content: String,
        ) {
            putNextEntry(ZipEntry(path))
            writeUtf8(content)
            closeEntry()
        }

        private fun ZipOutputStream.writeUtf8(content: String) {
            write(content.toByteArray(StandardCharsets.UTF_8))
        }

        private fun columnName(index: Int): String {
            var value = index
            val result = StringBuilder()
            while (value > 0) {
                val remainder = (value - 1) % 26
                result.insert(0, ('A'.code + remainder).toChar())
                value = (value - remainder - 1) / 26
            }
            return result.toString()
        }

        private fun String.excelSafeValue(): String = take(EXCEL_CELL_TEXT_LIMIT)

        private fun String.escapeXml(): String =
            buildString(length) {
                this@escapeXml.forEach { char ->
                    when (char) {
                        '&' -> append("&amp;")
                        '<' -> append("&lt;")
                        '>' -> append("&gt;")
                        '"' -> append("&quot;")
                        '\'' -> append("&apos;")
                        else -> append(char)
                    }
                }
            }

        private companion object {
            const val EXCEL_CELL_TEXT_LIMIT = 32_767
        }
    }
