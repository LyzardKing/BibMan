package com.example.bibman.utils

import org.junit.Assert.*
import org.junit.Test

class FuzzyTest {

    @Test
    fun authorPermutationMatches() {
        // Query with first-last should match last, first in source
        assertTrue(fuzzyMatch("Ross, Tom", "tom ross"))
        assertTrue(fuzzyMatch("ROSS, TOM", "tom ross"))
        assertTrue(fuzzyMatch("Tom Ross", "ross tom"))
        // Middle initials and punctuation shouldn't prevent a match
        assertTrue(fuzzyMatch("Ross, T.", "tom ross"))
    }

    @Test
    fun negativeNonMatching() {
        assertFalse(fuzzyMatch("Smith, John", "tom ross"))
    }

    @Test
    fun fuzzyTyposMatch() {
        // small typo tolerated
        assertTrue(fuzzyMatch("Ross, Tom", "tomm ross"))
        assertTrue(fuzzyMatch("Tom Ross", "tom ross"))
    }
}
