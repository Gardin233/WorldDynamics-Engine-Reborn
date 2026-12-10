package com.thatguycy.worlddynamicsengine.api.war;

import java.util.OptionalDouble;

/**
 * Converts a plugin's active war state into a directional score difference.
 *
 * <p>The returned value is the first side's score minus the second side's score.
 * Return an empty value when the sides are not participating in a war handled by
 * this provider.</p>
 */
public interface WarScoringProvider {
    /**
     * Stable lowercase identifier used by {@code config/political/war.yml}.
     *
     * @return an ID containing lowercase letters, digits, underscores, or hyphens
     */
    String id();

    /**
     * Calculates the score difference from the first side's perspective.
     *
     * <p>When called by WDER, side IDs are Towny nation names. Providers may
     * also be queried directly with any stable side IDs understood by their
     * owning plugin.</p>
     *
     * @param firstSide first side or beneficiary
     * @param secondSide opposing side or conceding party
     * @return first-side score minus second-side score, or empty if no matching war exists
     */
    OptionalDouble scoreDifference(String firstSide, String secondSide);
}
