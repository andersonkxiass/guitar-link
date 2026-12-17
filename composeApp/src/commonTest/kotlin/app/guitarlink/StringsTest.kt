package app.guitarlink

import app.guitarlink.text.English
import app.guitarlink.text.Portuguese
import app.guitarlink.text.stringsFor
import kotlin.test.Test
import kotlin.test.assertSame

class StringsTest {

    @Test
    fun followsTheSystemLanguageAndFallsBackToEnglish() {
        assertSame(Portuguese, stringsFor("pt"))
        assertSame(English, stringsFor("en"))
        assertSame(English, stringsFor("ja"))
        assertSame(English, stringsFor(""))
    }
}
