package com.thatguycy.worlddynamicsengine.api.war;

import java.util.List;
import java.util.OptionalDouble;
import org.bukkit.plugin.Plugin;

/**
 * Registers external war scoring formats and resolves the format selected in
 * {@code config/political/war.yml}.
 *
 * <p>Registration and score queries must be made on the server's main thread.
 * The built-in {@code default} format is always available and cannot be
 * replaced or unregistered.</p>
 */
public interface WarScoringRegistry {
    /**
     * Registers a scoring format owned by an external plugin.
     *
     * @param owner plugin providing the format
     * @param provider scoring format implementation
     * @return true when the format ID was valid and not already registered
     */
    boolean register(Plugin owner, WarScoringProvider provider);

    /**
     * Unregisters a format only when called by its original owner.
     *
     * @param owner original provider plugin
     * @param formatId format identifier
     * @return true when the format was removed
     */
    boolean unregister(Plugin owner, String formatId);

    /**
     * Lists the built-in format and all registered external format IDs.
     *
     * @return immutable snapshot of available IDs
     */
    List<String> registeredFormatIds();

    /**
     * Returns the configured format ID. An unavailable external ID is retained
     * here so an integration may register after WDER enables.
     *
     * @return configured format ID, defaulting to {@code default}
     */
    String selectedFormatId();

    /**
     * Calculates a difference using the configured format.
     *
     * @param firstSide first side or beneficiary
     * @param secondSide opposing side or conceding party
     * @return first-side score minus second-side score, or empty if the selected
     *         format has no matching war
     */
    OptionalDouble scoreDifference(String firstSide, String secondSide);
}
