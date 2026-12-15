package no.ried.riedtv.data.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonsParserTest {
    private val sample = javaClass.classLoader!!.getResource("commons_sample.json")!!.readText()

    @Test fun keepsLandscapeFreeLicences() {
        val photos = CommonsSource.parse(sample)
        assertEquals(10, photos.size) // drops the 800px shot and the 2100x300 banner
        assertTrue(photos.all { it.uri.startsWith("https://") })
    }
    @Test fun creditFormat() {
        val credits = CommonsSource.parse(sample).map { it.credit }
        assertTrue(credits.toString(), credits.any { it == "Andi Gentsch · CC BY-SA 2.0" })
        assertTrue(credits.none { '<' in it || "&amp;" in it })
    }
    @Test fun emptyOnMalformedJson() {
        assertEquals(emptyList<Photo>(), CommonsSource.parse("{not json"))
        assertEquals(emptyList<Photo>(), CommonsSource.parse("{}"))
    }
    @Test fun rejectsNonFreeLicence() {
        val json = """{"query":{"pages":{"1":{"imageinfo":[{"width":3000,"height":2000,"thumburl":"https://x/a.jpg",
            "extmetadata":{"LicenseShortName":{"value":"All rights reserved"},"Artist":{"value":"X"}}}]}}}}"""
        assertEquals(0, CommonsSource.parse(json).size)
    }
}
