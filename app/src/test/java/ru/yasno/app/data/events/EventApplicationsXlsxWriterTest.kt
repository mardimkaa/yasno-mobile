package ru.yasno.app.data.events

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.yasno.app.data.remote.EventApplicationExportRowResponse
import ru.yasno.app.data.remote.EventApplicationsExportPageResponse
import ru.yasno.app.data.remote.EventExportInfoResponse
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class EventApplicationsXlsxWriterTest {
    @Test
    fun write_createsValidXlsxZipWithHeadersAndCyrillic() =
        runTest {
            val output = ByteArrayOutputStream()

            EventApplicationsXlsxWriter().write(
                outputStream = output,
                firstPage =
                    exportPage(
                        applications =
                            listOf(
                                EventApplicationExportRowResponse(
                                    rowNumber = 1,
                                    applicationId = "app-1",
                                    status = "PENDING",
                                    createdAt = "2026-05-17T10:00:00Z",
                                    userFullName = "Иван Петров",
                                    email = "ivan@example.com",
                                    phone = "+79990000000",
                                    universityName = "Московский Политех",
                                    groupOrCourse = "241-321",
                                    comment = "A&B <test> \"quote\" 'single'",
                                    personalDataConsent = true,
                                    updatedAt = "2026-05-17T10:00:00Z",
                                ),
                            ),
                    ),
                statusFilter = null,
                loadNextPage = { error("No next page expected") },
            )

            val entries = output.toByteArray().readZipEntries()
            assertThat(entries.keys).containsAtLeast(
                "[Content_Types].xml",
                "xl/workbook.xml",
                "xl/worksheets/sheet1.xml",
                "xl/worksheets/sheet2.xml",
            )
            assertThat(entries.getValue("xl/worksheets/sheet1.xml")).contains("ФИО пользователя")
            assertThat(entries.getValue("xl/worksheets/sheet1.xml")).contains("Иван Петров")
            assertThat(entries.getValue("xl/worksheets/sheet1.xml")).contains("A&amp;B &lt;test&gt; &quot;quote&quot; &apos;single&apos;")
            assertThat(entries.getValue("xl/workbook.xml")).contains("Заявки")
        }

    @Test
    fun write_emptyApplicationsStillCreatesHeader() =
        runTest {
            val output = ByteArrayOutputStream()

            EventApplicationsXlsxWriter().write(
                outputStream = output,
                firstPage = exportPage(applications = emptyList()),
                statusFilter = "APPROVED",
                loadNextPage = { error("No next page expected") },
            )

            val sheet = output.toByteArray().readZipEntries().getValue("xl/worksheets/sheet1.xml")
            assertThat(sheet).contains("ID заявки")
            assertThat(sheet).contains("Дата последнего обновления заявки")
        }

    private fun exportPage(applications: List<EventApplicationExportRowResponse>) =
        EventApplicationsExportPageResponse(
            event =
                EventExportInfoResponse(
                    eventId = "event-1",
                    eventTitle = "Научная конференция",
                    eventDateTime = "2026-05-17T10:00:00Z",
                    snoName = "СНО ЯСНО",
                    organizerName = "Организатор",
                ),
            applications = applications,
            nextCursor = null,
            hasMore = false,
            generatedAt = "2026-05-17T11:00:00Z",
            generatedBy = "Администратор",
        )

    private fun ByteArray.readZipEntries(): Map<String, String> {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(this)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return entries
    }
}
