package com.thatguycy.worlddynamicsengine.manager.diplomacy;

import java.util.ArrayList;
import java.util.List;

/** 将 Dialog 正文按原版书页容量转换为可读分页。 */
public final class BookPageText {
    public static final int PAGE_CODE_POINT_LIMIT = 256;
    /** 原版书页正文区域宽度，单位为 Dialog 像素。 */
    public static final int BOOK_PAGE_TEXT_WIDTH_PIXELS = 114;

    private BookPageText() {}

    public static List<String> split(String text) {
        if (text == null || text.isEmpty()) return List.of("");
        int[] codePoints = text.codePoints().toArray();
        List<String> pages = new ArrayList<>((codePoints.length + PAGE_CODE_POINT_LIMIT - 1)
                / PAGE_CODE_POINT_LIMIT);
        for (int offset = 0; offset < codePoints.length; offset += PAGE_CODE_POINT_LIMIT) {
            int length = Math.min(PAGE_CODE_POINT_LIMIT, codePoints.length - offset);
            pages.add(new String(codePoints, offset, length));
        }
        return List.copyOf(pages);
    }
}
