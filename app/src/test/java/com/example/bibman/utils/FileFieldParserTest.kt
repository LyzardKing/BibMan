package com.example.bibman.utils

import org.junit.Assert.*
import org.junit.Test

class FileFieldParserTest {

    @Test
    fun parseChalkidisEntry() {
        val raw = "Full Text PDF:Chalkidis2020a - LEGAL BERT_ the Muppets Straight Out of Law School.pdf:PDF:https\\://aclanthology.org/2020.findings-emnlp.261.pdf"
        val files = FileFieldParser.parseFileFieldValue(raw)
        assertNotNull(files)
        assertEquals(2, files.size)
            assertEquals("Chalkidis2020a - LEGAL BERT_ the Muppets Straight Out of Law School.pdf", files[0])
            val expectedUrl = "https://aclanthology.org/2020.findings-emnlp.261.pdf".replace("/", "\\/")
            assertEquals(expectedUrl, files[1])
    }

    @Test
    fun parseClocksinEntry() {
        val raw = ":Clocksin, William F. and Mellish, Christopher S./William F. Clocksin and Christopher S. Mellish - Programming in Prolog.pdf:"
        val files = FileFieldParser.parseFileFieldValue(raw)
        assertNotNull(files)
        assertEquals(1, files.size)
            val expectedClocksin = "Clocksin, William F. and Mellish, Christopher S./William F. Clocksin and Christopher S. Mellish - Programming in Prolog.pdf".replace("/", "\\/")
            assertEquals(expectedClocksin, files[0])
    }
}
