package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DiplomacyDraftTest {
    @Test
    void preservesDraftFieldsAcrossSerialization() {
        DiplomacyDraft draft = new DiplomacyDraft(Map.of(
                "ownerUuid", "owner",
                "targetNationUuid", "target",
                "type", "NOTICE",
                "body", "saved body"));

        DiplomacyDraft restored = DiplomacyDraft.deserialize(draft.serialize());

        assertEquals("owner", restored.value("ownerUuid"));
        assertEquals("target", restored.value("targetNationUuid"));
        assertEquals("NOTICE", restored.value("type"));
        assertEquals("saved body", restored.value("body"));
    }
}
