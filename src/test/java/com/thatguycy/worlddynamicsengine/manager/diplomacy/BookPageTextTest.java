package com.thatguycy.worlddynamicsengine.manager.diplomacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BookPageTextTest {
    @Test
    void splitsAtCodePointBoundariesAndPreservesTheWholeBody() {
        String supplementary = new String(Character.toChars(0x1F600));
        String body = "\u6c49".repeat(255) + supplementary + "xy";

        List<String> pages = BookPageText.split(body);

        assertEquals(2, pages.size());
        assertEquals(256, pages.get(0).codePointCount(0, pages.get(0).length()));
        assertEquals(body, String.join("", pages));
    }

    @Test
    void createsAnEmptyPageForAnEmptyBody() {
        assertEquals(List.of(""), BookPageText.split(""));
    }
}
