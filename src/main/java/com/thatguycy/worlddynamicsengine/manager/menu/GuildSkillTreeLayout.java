package com.thatguycy.worlddynamicsengine.manager.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** XML-backed visual layout; skill costs, prerequisites and effects remain in guild YAML. */
final class GuildSkillTreeLayout {
    record TreeNode(String id, int x, int y, int layer, String icon) {}
    record Tree(String id, String name, String icon, List<TreeNode> nodes) {}

    private final String title;
    private final int width;
    private final int height;
    private final List<Tree> trees;

    private GuildSkillTreeLayout(String title, int width, int height, List<Tree> trees) {
        this.title = title;
        this.width = width;
        this.height = height;
        this.trees = List.copyOf(trees);
    }

    String title() {
        return title;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    List<Tree> orderedTrees(List<String> skillIds) {
        var available = java.util.Set.copyOf(skillIds);
        return trees.stream()
                .map(tree -> new Tree(tree.id(), tree.name(), tree.icon(), tree.nodes().stream()
                        .filter(node -> available.contains(node.id()))
                        .sorted(Comparator.comparingInt(TreeNode::layer)
                                .thenComparingInt(TreeNode::x)
                                .thenComparing(TreeNode::id))
                        .toList()))
                .filter(tree -> !tree.nodes().isEmpty())
                .sorted(Comparator.comparingInt((Tree tree) ->
                                tree.nodes().stream().mapToInt(TreeNode::y).min().orElse(0))
                        .thenComparingInt(tree -> tree.nodes().stream()
                                .mapToInt(TreeNode::x).min().orElse(0))
                        .thenComparing(Tree::id))
                .toList();
    }

    List<TreeNode> orderedNodes(List<String> skillIds) {
        Map<String, TreeNode> configured = new LinkedHashMap<>();
        trees.forEach(tree -> tree.nodes().forEach(node -> configured.putIfAbsent(node.id(), node)));
        List<TreeNode> ordered = new ArrayList<>();
        int nextY = configured.values().stream().mapToInt(TreeNode::y).max().orElse(40) + 100;
        int nextLayer = trees.stream().flatMap(tree -> tree.nodes().stream())
                .mapToInt(TreeNode::layer).max().orElse(0) + 1;
        for (String id : skillIds) {
            TreeNode node = configured.get(id);
            if (node == null) {
                node = new TreeNode(id, width / 2, nextY, nextLayer++, "ENCHANTED_BOOK");
                nextY += 100;
            }
            ordered.add(node);
        }
        return ordered.stream()
                .sorted(java.util.Comparator.comparingInt(TreeNode::y)
                        .thenComparingInt(TreeNode::x)
                        .thenComparing(TreeNode::id))
                .toList();
    }

    static GuildSkillTreeLayout load(File file, List<String> skillIds,
                                     java.util.function.Consumer<String> warning) {
        String fallbackTitle = "Guild Skill Tree";
        int fallbackWidth = 720;
        int fallbackHeight = 420;
        Map<String, TreeBuilder> trees = new LinkedHashMap<>();
        if (file != null && file.isFile()) {
            try {
                var factory = DocumentBuilderFactory.newInstance();
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setXIncludeAware(false);
                factory.setExpandEntityReferences(false);
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                Element root = factory.newDocumentBuilder().parse(file).getDocumentElement();
                if (root == null || !"guild-skill-tree".equals(root.getTagName())) {
                    throw new IllegalArgumentException("Expected <guild-skill-tree> root element.");
                }
                fallbackTitle = attribute(root, "title", fallbackTitle);
                fallbackWidth = boundedInt(root, "width", fallbackWidth, 400, 900);
                fallbackHeight = boundedInt(root, "height", fallbackHeight, 240, 900);
                Element nodeList = child(root, "nodes");
                if (nodeList != null) {
                    int legacyLayer = 1;
                    for (Node current = nodeList.getFirstChild(); current != null;
                         current = current.getNextSibling()) {
                        if (!(current instanceof Element element)) continue;
                        if ("tree".equals(element.getTagName())) {
                            String treeId = safeId(attribute(element, "id", ""));
                            if (treeId == null) continue;
                            TreeBuilder tree = trees.computeIfAbsent(treeId,
                                    ignored -> new TreeBuilder(treeId,
                                            attribute(element, "name", treeId),
                                            attribute(element, "icon", "ENCHANTED_BOOK")));
                            for (Node child = element.getFirstChild(); child != null;
                                 child = child.getNextSibling()) {
                                if (child instanceof Element skill && "node".equals(skill.getTagName())) {
                                    addNode(tree, skill, fallbackWidth, fallbackHeight);
                                }
                            }
                        } else if ("node".equals(element.getTagName())) {
                            TreeBuilder legacy = trees.get("main");
                            if (legacy == null) {
                                legacy = new TreeBuilder("main", fallbackTitle, "ENCHANTED_BOOK");
                                trees.put("main", legacy);
                            }
                            addNode(legacy, element, fallbackWidth, fallbackHeight, legacyLayer++);
                        }
                    }
                }
            } catch (Exception exception) {
                if (warning != null) {
                    warning.accept("Could not read guild skill tree layout "
                            + file.getPath() + ": " + exception.getMessage());
                }
                trees.clear();
                fallbackTitle = "Guild Skill Tree";
                fallbackWidth = 720;
                fallbackHeight = 420;
            }
        }
        Map<String, String> assigned = new LinkedHashMap<>();
        for (TreeBuilder tree : trees.values()) {
            tree.nodes.removeIf(node -> assigned.putIfAbsent(node.id(), tree.id) != null);
        }
        if (trees.isEmpty()) {
            trees.put("main", new TreeBuilder("main", fallbackTitle, "ENCHANTED_BOOK"));
        }
        TreeBuilder fallbackTree = trees.values().iterator().next();
        int nextY = fallbackTree.nodes.stream().mapToInt(TreeNode::y).max().orElse(40) + 100;
        int nextLayer = fallbackTree.nodes.stream().mapToInt(TreeNode::layer).max().orElse(0) + 1;
        for (String id : skillIds) {
            if (assigned.containsKey(id)) continue;
            fallbackTree.nodes.add(new TreeNode(id, fallbackWidth / 2, nextY,
                    Math.min(16, nextLayer++), "ENCHANTED_BOOK"));
            nextY += 100;
        }
        if (fallbackTree.nodes.isEmpty()) {
            int y = Math.min(70, Math.max(0, fallbackHeight - 40));
            int layer = 1;
            for (String id : skillIds) {
                fallbackTree.nodes.add(new TreeNode(id, fallbackWidth / 2, y,
                        layer++, "ENCHANTED_BOOK"));
                y = Math.min(fallbackHeight, y + 100);
            }
        }
        List<Tree> immutableTrees = trees.values().stream()
                .map(tree -> new Tree(tree.id, tree.name, tree.icon, List.copyOf(tree.nodes)))
                .toList();
        return new GuildSkillTreeLayout(fallbackTitle, fallbackWidth, fallbackHeight, immutableTrees);
    }

    private static void addNode(TreeBuilder tree, Element element, int width, int height) {
        addNode(tree, element, width, height, tree.nodes.size() + 1);
    }

    private static void addNode(TreeBuilder tree, Element element, int width, int height,
                                int fallbackLayer) {
        String id = safeId(attribute(element, "id", ""));
        if (id == null || tree.nodes.stream().anyMatch(node -> node.id().equals(id))) return;
        tree.nodes.add(new TreeNode(id,
                boundedInt(element, "x", width / 2, 0, width),
                boundedInt(element, "y", 40, 0, height),
                boundedInt(element, "layer", fallbackLayer, 1, 16),
                attribute(element, "icon", "ENCHANTED_BOOK")));
    }

    private static String safeId(String value) {
        String id = value == null ? "" : value.trim();
        return id.matches("[a-zA-Z0-9_-]+") ? id : null;
    }

    private static final class TreeBuilder {
        final String id;
        final String name;
        final String icon;
        final List<TreeNode> nodes = new ArrayList<>();

        TreeBuilder(String id, String name, String icon) {
            this.id = id;
            this.name = name;
            this.icon = icon;
        }
    }

    private static int boundedInt(Element element, String attribute, int fallback,
                                  int minimum, int maximum) {
        try {
            int value = Integer.parseInt(element.getAttribute(attribute));
            return Math.max(minimum, Math.min(maximum, value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static String attribute(Element element, String name, String fallback) {
        String value = element.getAttribute(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static Element child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) {
                return element;
            }
        }
        return null;
    }
}
