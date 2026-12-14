package com.thatguycy.worlddynamicsengine.manager.menu;

import java.util.ArrayList;
import java.util.List;

/** QTree's radial overview and bottom-up, layer-aligned branch viewport. */
final class GuildTreeGeometry {
    static final int NODE = 24, LAYER = 63, VIEW_HEIGHT = 189, PER_PAGE = 6;

    enum Kind { CENTER, HEAD, SKILL }
    record Spot(String id, String icon, Kind kind, int x, int y, int layer) {
        int cx() { return x + NODE / 2; }
        int cy() { return y + NODE / 2; }
    }
    record Edge(int x1, int y1, int x2, int y2, boolean head) {}
    record View(int width, int height, List<Spot> spots, List<Edge> edges) {
        int maxOffset() { return height - VIEW_HEIGHT; }
    }

    private GuildTreeGeometry() {}

    static View overview(int width, List<GuildSkillTreeLayout.TreeNode> skills) {
        List<Spot> spots = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        Spot center = spot("", "ENCHANTED_BOOK", Kind.CENTER, width / 2, VIEW_HEIGHT / 2, 0);
        spots.add(center);
        double stretch = Math.min(1.55, (width / 2.0 - NODE / 2.0 - 1) / 84);
        for (int i = 0; i < skills.size(); i++) {
            var skill = skills.get(i);
            double angle = Math.toRadians(90 + 360.0 * (i + 0.5) / skills.size());
            Spot head = polar(skill, Kind.HEAD, center, angle, 46, stretch, 1);
            Spot preview = polar(skill, Kind.SKILL, center, angle, 84, stretch, 2);
            spots.add(head);
            spots.add(preview);
            edges.add(edge(center, head, true));
            edges.add(edge(head, preview, false));
        }
        return new View(width, VIEW_HEIGHT, List.copyOf(spots), List.copyOf(edges));
    }

    static View branch(int width, int xmlWidth, GuildSkillTreeLayout.TreeNode skill, int layer) {
        int height = Math.max(VIEW_HEIGHT, LAYER * (layer + 1));
        Spot head = spot(skill.id(), skill.icon(), Kind.HEAD, width / 2, height - 33, 0);
        int x = (int) Math.round(skill.x() * (double) width / xmlWidth);
        x = Math.max(NODE / 2, Math.min(width - NODE / 2 - 1, x));
        Spot node = spot(skill.id(), skill.icon(), Kind.SKILL, x, head.cy() - LAYER * layer, layer);
        int mid = node.y() + NODE + (LAYER - NODE) / 2;
        return new View(width, height, List.of(head, node), List.of(
                new Edge(head.cx(), head.y(), head.cx(), mid, false),
                new Edge(head.cx(), mid, node.cx(), mid, false),
                new Edge(node.cx(), mid, node.cx(), node.y() + NODE, false)));
    }

    static int width(int xmlWidth) {
        return Math.max(200, Math.min(440, xmlWidth / 2));
    }

    private static Spot polar(GuildSkillTreeLayout.TreeNode skill, Kind kind, Spot center,
                              double angle, int radius, double stretch, int layer) {
        double vertical = Math.min(1, (VIEW_HEIGHT - NODE - 4) / 2.0 / 84);
        return spot(skill.id(), skill.icon(), kind,
                center.cx() + (int) Math.round(stretch * radius * Math.cos(angle)),
                center.cy() - (int) Math.round(vertical * radius * Math.sin(angle)), layer);
    }

    private static Spot spot(String id, String icon, Kind kind, int x, int y, int layer) {
        int top = (int) Math.round((y - NODE / 2.0) / 9) * 9;
        top = Math.max(0, top);
        return new Spot(id, icon, kind, x - NODE / 2, top, layer);
    }

    private static Edge edge(Spot from, Spot to, boolean head) {
        return new Edge(from.cx(), from.cy(), to.cx(), to.cy(), head);
    }
}
