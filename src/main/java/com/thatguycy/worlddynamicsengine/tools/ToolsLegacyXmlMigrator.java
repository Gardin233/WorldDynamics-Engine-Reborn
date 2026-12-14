package com.thatguycy.worlddynamicsengine.tools;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.logging.Logger;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.bukkit.configuration.file.FileConfiguration;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Imports settings from the retired config/tools.xml file into config/tools.yml. */
public final class ToolsLegacyXmlMigrator {
    private static final String TOWN_SPAWN_PATH = "town-spawn.require-prior-visit";
    private static final String FILTER_ENABLED_PATH = "enchantment-book-filter.enabled";
    private static final String BLOCKED_ENCHANTMENTS_PATH =
            "enchantment-book-filter.blocked-enchantments";

    private ToolsLegacyXmlMigrator() {}

    public static boolean migrate(File xmlFile, FileConfiguration yaml,
                                  boolean overwriteYamlDefaults, Logger logger) {
        if (xmlFile == null || !xmlFile.isFile() || yaml == null) return false;
        try {
            Document document = newDocumentBuilderFactory().newDocumentBuilder().parse(xmlFile);
            Element root = document.getDocumentElement();
            if (root == null || !"tools".equals(root.getTagName())) {
                throw new IllegalArgumentException("Expected a <tools> root element.");
            }

            boolean changed = false;
            Element townSpawn = child(root, "townSpawn");
            Boolean requireVisit = readBoolean(townSpawn, "requirePriorVisit");
            if (requireVisit != null) {
                changed |= setIfAllowed(yaml, TOWN_SPAWN_PATH, requireVisit, overwriteYamlDefaults);
            }

            Element filter = child(root, "enchantmentBookFilter");
            Boolean filterEnabled = readBoolean(filter, "enabled");
            if (filterEnabled != null) {
                changed |= setIfAllowed(
                        yaml, FILTER_ENABLED_PATH, filterEnabled, overwriteYamlDefaults);
            }
            Element blockedList = child(filter, "blockedEnchantments");
            if (blockedList != null) {
                List<String> blocked = readEnchantments(blockedList);
                changed |= setIfAllowed(
                        yaml, BLOCKED_ENCHANTMENTS_PATH, blocked, overwriteYamlDefaults);
            }
            return changed;
        } catch (Exception exception) {
            if (logger != null) {
                logger.warning("Could not migrate config/tools.xml into config/tools.yml: "
                        + exception.getMessage());
            }
            return false;
        }
    }

    private static boolean setIfAllowed(FileConfiguration yaml, String path, Object value,
                                        boolean overwriteYamlDefaults) {
        if (yaml.contains(path) && !overwriteYamlDefaults) return false;
        yaml.set(path, value);
        return true;
    }

    private static List<String> readEnchantments(Element blockedList) {
        var blocked = new LinkedHashSet<String>();
        for (Node node = blockedList.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element element)
                    || !"enchantment".equals(element.getTagName())) {
                continue;
            }
            String enchantment = ToolsConfiguration.normalizeEnchantmentId(
                    element.getTextContent());
            if (!enchantment.isBlank()) blocked.add(enchantment);
        }
        return new ArrayList<>(blocked);
    }

    private static Boolean readBoolean(Element parent, String name) {
        Element element = child(parent, name);
        if (element == null) return null;
        String value = element.getTextContent().trim();
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return null;
    }

    private static Element child(Element parent, String name) {
        if (parent == null) return null;
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) {
                return element;
            }
        }
        return null;
    }

    private static DocumentBuilderFactory newDocumentBuilderFactory() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
    }
}
