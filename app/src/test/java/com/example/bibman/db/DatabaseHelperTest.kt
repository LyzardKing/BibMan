package com.example.bibman.db

import org.junit.Test
import org.junit.Assert.*
import java.io.File

class DatabaseHelperTest {

    @Test
    fun parseBibliographyFile() {
        // Find bibliography.bib by walking up from the current working directory.
        val startDir = System.getProperty("user.dir") ?: "."
        var dir: File? = File(startDir)
        var bibFile: File? = null
        while (dir != null) {
            val candidate = File(dir, "bibliography.bib")
            if (candidate.exists()) {
                bibFile = candidate
                break
            }
            dir = dir.parentFile
        }

        val text: String = if (bibFile != null && bibFile.exists()) {
            bibFile.readText()
        } else {
            // Fallback sample BibTeX to ensure the parser is tested even when the repo file isn't available.
            """
            @InProceedings{Contissa2008,
              author    = {Contissa, Giuseppe},
              title     = {Rulebase Technology and Legal Knowledge Representation},
              year      = {2008},
            }
            """.trimIndent()
        }
        val entries = DatabaseHelper.parseBibtexString(text)

        // Debug: print parsed entries to console to help test failures
        println("Parsed entries: ${entries}")

        assertTrue("Parsed entries should not be empty. Parsed: ${entries.map { it.title to it.fields }}", entries.isNotEmpty())

        // Expect at least one entry to have an author and a title
        assertTrue("At least one entry should have an author. Parsed: ${entries.map { it.title to it.authors }}", entries.any { it.authors != null && it.authors!!.isNotBlank() })
        assertTrue("At least one entry should have a non-empty title. Parsed: ${entries.map { it.title }}", entries.any { it.title.isNotBlank() })

        // Check for a known snippet from the provided bibliography file
        assertTrue("Should parse an entry containing 'Rulebase' in a title. Parsed titles: ${entries.map { it.title }}", entries.any { it.title.contains("Rulebase", ignoreCase = true) })
    }

    @Test
    fun appendBibtexText_preservesCommentBlocks() {
        val original = """@article{orig,
  title={Original Title},
}

@Comment{jabref-meta: blgFilePath-galileo:
/home/galileo/Documents/Dropbox (Maestral)/Bibliography/bibliography.blg;
}

@Comment{jabref-meta: databaseType:biblatex;}

@Comment{jabref-meta: grouping:
0 AllEntriesGroup:;
}
"""

        val toInsert = "@article{new, title={Inserted Title},}"

        val result = DatabaseHelper.appendBibtexText(original, toInsert)

        // Basic checks: original present, new present, order preserved, trailing comments preserved
        assertTrue("Original entry missing", result.contains("@article{orig"))
        assertTrue("Inserted entry missing", result.contains("@article{new"))

        val idxOrig = result.indexOf("@article{orig")
        val idxNew = result.indexOf("@article{new")
        val idxComment = result.indexOf("@Comment{jabref-meta: blgFilePath-galileo:")

        assertTrue("Original should come before inserted", idxOrig >= 0 && idxNew > idxOrig)
        assertTrue("Inserted should come before comment blocks", idxNew >= 0 && idxComment > idxNew)

        // Ensure the trailing comments still exist at end (rough check)
        val trimmed = result.trimEnd()
        assertTrue("Trailing comment block not preserved", trimmed.endsWith("}"))
    }
}
