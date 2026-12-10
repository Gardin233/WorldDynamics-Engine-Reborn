package com.thatguycy.worlddynamicsengine.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HealthCommandTest {
    @Test
    void colorizesTheBodyConditionDivider() {
        assertEquals("\u00A76----------身体状况--------",
                HealthCommand.colorize("&6----------身体状况--------"));
    }
}
