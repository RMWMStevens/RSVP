package dev.roelstevens.rsvp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A record in docs/decisions has at most 1,000 characters, from its heading to its last line: its README. */
class DecisionRecordsTest {

    @Test
    fun records_areAtMost1000Characters() {
        val pages = File("../docs/decisions").listFiles { file -> file.name != "README.md" }.orEmpty()
        val records = pages.flatMap { page ->
            val text = page.readText().replace("\r\n", "\n")
            text.split(Regex("(?m)^(?=## )")).drop(1).map { page.name to it.trim() }
        }
        assertTrue("No records read", records.isNotEmpty())
        val over = records.filter { (_, record) -> record.length > 1000 }
            .map { (page, record) -> "$page: ${record.lineSequence().first()} (${record.length})" }
        assertTrue("Over 1,000 characters: $over", over.isEmpty())
    }
}
