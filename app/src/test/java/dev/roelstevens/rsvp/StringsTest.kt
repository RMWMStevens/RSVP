package dev.roelstevens.rsvp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The texts of the app stay short: no text has more than 80 characters, except one behind an (i), whose
 * name ends in _more. Reads strings.xml, also its plurals, as [WidgetStyleTest] reads the colours.
 */
class StringsTest {

    @Test
    fun texts_inSight_areAtMost80CharactersUnlessMore() {
        val xml = File("src/main/res/values/strings.xml").readText()
        val over = mutableListOf<String>()
        val string = Regex("""<string name="(\w+)"[^>]*>([^<]+)</string>""")
        for (match in string.findAll(xml)) {
            val (name, value) = match.destructured
            if (value.length > 80 && !name.endsWith("_more")) over += "$name (${value.length})"
        }
        val plurals = Regex("""<plurals name="(\w+)">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
        val item = Regex("""<item quantity="\w+">([^<]+)</item>""")
        for (match in plurals.findAll(xml)) {
            val (name, body) = match.destructured
            for (one in item.findAll(body)) {
                val value = one.groupValues[1]
                if (value.length > 80 && !name.endsWith("_more")) over += "$name (${value.length})"
            }
        }
        assertTrue("Over 80 characters: $over", over.isEmpty())
    }
}
