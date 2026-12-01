package com.attendra.uitm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.attendra.uitm.helpers.TextHelper;

import org.junit.Test;

public class GroupIdsTest {

    @Test
    public void buildsCdcsIds() {
        assertEquals("CDCS2405A", TextHelper.GroupIds.build("CS240", 5, "A"));
        assertEquals("CDCS2306B", TextHelper.GroupIds.build("CS230", 6, "b"));
    }

    @Test
    public void convertsOldIdsOnly() {
        assertEquals("CDCS2405A", TextHelper.GroupIds.toCdcs("CS2405A"));
        assertEquals("CDCS2405A", TextHelper.GroupIds.toCdcs("CDCS2405A")); // Safe to run twice
        assertEquals("CS240", TextHelper.GroupIds.toCdcs("CS240"));           // Programme code
        assertEquals("CS240_ICT602", TextHelper.GroupIds.toCdcs("CS240_ICT602")); // Course ID
    }

    @Test
    public void recognisesOldFormat() {
        assertTrue(TextHelper.GroupIds.isOldFormat("CS2664C"));
        assertFalse(TextHelper.GroupIds.isOldFormat("CDCS2664C"));
        assertFalse(TextHelper.GroupIds.isOldFormat(null));
    }
}
