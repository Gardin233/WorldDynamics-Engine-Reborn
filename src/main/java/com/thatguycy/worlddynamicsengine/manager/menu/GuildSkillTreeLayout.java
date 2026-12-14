package com.thatguycy.worlddynamicsengine.manager.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** XML-backed visual layout; skill costs, prerequisites and effects remain in guild YAML. */
final class GuildSkillTreeLayout {
    record TreeNode(String id, int x, int y, String icon) {}

    private final String title;
    private final int width;
    private final int height;
    private final Map<String, TreeNode> nodes;
    private final Map<String, Integer> layers;

    private GuildSkillTreeLayout(String title, int width, int height,
                                 Map<String, TreeNode> nodes, Map<String, Integer> layers) {
        this.title = title;
        this.width = width;
        this.height = height;
        this.nodes = Map.copyOf(nodes);
        this.layers = Map.copyOf(layers);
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

    int layer(String skillId) {
        return layers.getOrDefault(skillId, 1);
    }

    List<TreeNode> orderedNodes(List<String> skillIds) {
        List<TreeNode> ordered = new ArrayList<>();
        int nextY = nodes.values().stream().mapToInt(TreeNode::y).max().orElse(40) + 100;
        for (String id : skillIds) {
            TreeNode node = nodes.get(id);
            if (node == null) {
                node = new TreeNode(id, width / 2, nextY, "ENCHANTED_BOOK");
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
        Map<String, TreeNode> nodes = new LinkedHashMap<>();
        Map<String, Integer> layers = new LinkedHashMap<>();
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
                    for (Node current = nodeList.getFirstChild(); current != null;
                         current = current.getNextSibling()) {
                        if (!(current instanceof Element element)
                                || !"node".equals(element.getTagName())) {
                            continue;
                        }
                        String id = attribute(element, "id", "").trim();
                        if (!id.matches("[a-zA-Z0-9_-]+")) continue;
                        TreeNode parsed = new TreeNode(id,
                                boundedInt(element, "x", fallbackWidth / 2, 0, fallbackWidth),
                                boundedInt(element, "y", 40, 0, fallbackHeight),
                                attribute(element, "icon", "ENCHANTED_BOOK"));
                        if (nodes.putIfAbsent(id, parsed) == null) {
                            layers.put(id, boundedInt(element, "layer", 1, 1, 16));
                        }
                    }
                }
            } catch (Exception exception) {
                if (warning != null) {
                    warning.accept("Could not read guild skill tree layout "
                            + file.getPath() + ": " + exception.getMessage());
                }
                nodes.clear();
                layers.clear();
                fallbackTitle = "Guild Skill Tree";
                fallbackWidth = 720;
                fallbackHeight = 420;
            }
        }
        if (nodes.isEmpty()) {
            int y = Math.min(70, Math.max(0, fallbackHeight - 40));
            for (String id : skillIds) {
                nodes.put(id, new TreeNode(id, fallbackWidth / 2, y, "ENCHANTED_BOOK"));
                y = Math.min(fallbackHeight, y + 100);
            }
        }
        return new GuildSkillTreeLayout(fallbackTitle, fallbackWidth, fallbackHeight, nodes, layers);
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
