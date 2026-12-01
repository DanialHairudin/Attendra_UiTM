package com.attendra.uitm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.attendra.uitm.helpers.TextHelper;

import org.junit.Test;

import java.util.Arrays;

/** The documented name examples, plus a few edge cases. */
public class NameSuggestionsTest {

    @Test
    public void malayNameWithBin() {
        assertEquals(Arrays.asList("Danial", "Muhammad Danial", "Muhammad"),
                TextHelper.NameSuggestions.suggest("Muhammad Danial Bin Mohd Hairudin"));
    }

    @Test
    public void chineseNameWithoutSeparator() {
        assertEquals(Arrays.asList("Wei Ming", "Ming", "Tan Wei Ming"),
                TextHelper.NameSuggestions.suggest("Tan Wei Ming"));
    }

    @Test
    public void indianNameWithAp() {
        assertEquals(Arrays.asList("Kavitha"), TextHelper.NameSuggestions.suggest("Kavitha A/P Ramasamy"));
    }

    @Test
    public void separatorsAreCaseInsensitive() {
        assertEquals("Aina", TextHelper.NameSuggestions.first("Nur Aina BINTI Ahmad"));
        assertEquals("Raju", TextHelper.NameSuggestions.first("Raju s/o Muthu"));
        assertEquals("Ali", TextHelper.NameSuggestions.first("Ali @ Alias Bin Abu"));
    }

    @Test
    public void allCapsIsTidied() {
        assertEquals("Danial", TextHelper.NameSuggestions.first("MUHAMMAD DANIAL BIN MOHD HAIRUDIN"));
    }

    @Test
    public void titleIsDropped() {
        assertEquals("Natrah", TextHelper.NameSuggestions.first("Prof. Madya Dr. Natrah binti Abdullah"));
    }

    @Test
    public void otherFieldRules() {
        assertEquals("Danny", TextHelper.NameSuggestions.validOther("  Danny "));
        assertEquals("Wei Ming", TextHelper.NameSuggestions.validOther("Wei  Ming"));
        assertNull(TextHelper.NameSuggestions.validOther("D"));
        assertNull(TextHelper.NameSuggestions.validOther("Danny123"));
        assertNull(TextHelper.NameSuggestions.validOther("A name that is far too long"));
    }
}
