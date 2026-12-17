package com.thatguycy.worlddynamicsengine.manager.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** QTree's radial overview and bottom-up, layer-aligned branch viewport. */
final class GuildTreeGeometry {
    static final int NODE = 24, LAYER = 63, VIEW_HEIGHT = 189, PER_PAGE = 6;

    enum Kind { CENTER, TREE, TREE_PREVIEW, SKILL }
    record Spot(String id, String icon, Kind kind, int x, int y, int layer) {
        int cx() { return x + NODE / 2; }
        int cy() { return y + NODE / 2; }
    }
    record Edge(int x1, int y1, int x2, int y2, boolean head) {}
    record View(int width, int height, List<Spot> spots, List<Edge> edges) {
        int maxOffset() { return height - VIEW_HEIGHT; }
    }

    private GuildTreeGeometry() {}

    static View overview(int width, List<GuildSkillTreeLayout.Tree> trees) {
        List<Spot> spots = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        Spot center = spot("", "ENCHANTED_BOOK", Kind.CENTER, width / 2, VIEW_HEIGHT / 2, 0);
        spots.add(center);
        double stretch = Math.min(1.55, (width / 2.0 - NODE / 2.0 - 1) / 84);
        for (int i = 0; i < trees.size(); i++) {
            var tree = trees.get(i);
            double angle = Math.toRadians(90 + 360.0 * (i + 0.5) / trees.size());
            Spot head = polar(tree.id(), tree.icon(), Kind.TREE, center, angle, 46, stretch, 1);
            Spot preview = polar(tree.id(), tree.icon(), Kind.TREE_PREVIEW, center, angle, 84, stretch, 2);
            spots.add(head);
            spots.add(preview);
            edges.add(edge(center, head, true));
            edges.add(edge(head, preview, false));
        }
        return new View(width, VIEW_HEIGHT, List.copyOf(spots), List.copyOf(edges));
    }

    static View branch(int width, int xmlWidth, GuildSkillTreeLayout.Tree tree,
                       Function<String, String> requirement) {
        int maxLayer = tree.nodes().stream().mapToInt(GuildSkillTreeLayout.TreeNode::layer)
                .max().orElse(1);
        int height = Math.max(VIEW_HEIGHT, LAYER * (maxLayer + 1));
        Spot head = spot(tree.id(), tree.icon(), Kind.TREE,
                width / 2, height - 33, 0);
        Map<String, Spot> spots = new LinkedHashMap<>();
        for (var node : tree.nodes()) {
            int x = scaledX(node.x(), width, xmlWidth);
            int layer = Math.max(1, node.layer());
            spots.put(node.id(), spot(node.id(), node.icon(), Kind.SKILL,
                    x, head.cy() - LAYER * layer, layer));
        }
        List<Edge> edges = new ArrayList<>();
        for (var node : tree.nodes()) {
            Spot child = spots.get(node.id());
            String required = requirement.apply(node.id());
            Spot parent = spots.get(required);
            if (parent == null) parent = head;
            int middle = (parent.y() + child.y() + NODE) / 2;
            edges.add(new Edge(parent.cx(), parent.y(), parent.cx(), middle, false));
            edges.add(new Edge(parent.cx(), middle, child.cx(), middle, false));
            edges.add(new Edge(child.cx(), middle, child.cx(), child.y() + NODE, false));
        }
        List<Spot> allSpots = new ArrayList<>();
        allSpots.add(head);
        allSpots.addAll(spots.values());
        return new View(width, height, List.copyOf(allSpots), List.copyOf(edges));
    }

    static int width(int xmlWidth) {
        return Math.max(200, Math.min(440, xmlWidth / 2));
    }

    private static Spot polar(String id, String icon, Kind kind, Spot center,
                              double angle, int radius, double stretch, int layer) {
        double vertical = Math.min(1, (VIEW_HEIGHT - NODE - 4) / 2.0 / 84);
        return spot(id, icon, kind,
                center.cx() + (int) Math.round(stretch * radius * Math.cos(angle)),
                center.cy() - (int) Math.round(vertical * radius * Math.sin(angle)), layer);
    }

    private static int scaledX(int xmlX, int width, int xmlWidth) {
        int x = (int) Math.round(xmlX * (double) width / xmlWidth);
        return Math.max(NODE / 2, Math.min(width - NODE / 2 - 1, x));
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
