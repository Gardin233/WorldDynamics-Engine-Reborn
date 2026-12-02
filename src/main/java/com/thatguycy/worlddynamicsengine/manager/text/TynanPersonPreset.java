package com.thatguycy.worlddynamicsengine.manager.text;

/** 参考 TynanArtSimulator 本地预设格式的玩家个人角色预设。 */
public record TynanPersonPreset(String name, String title, String pronounId, boolean auto) {
    public TynanPersonPreset {
        name = name == null ? "" : name.trim();
        title = title == null ? "" : title.trim();
        pronounId = pronounId == null || pronounId.isBlank() ? "he" : pronounId.trim();
    }
}
