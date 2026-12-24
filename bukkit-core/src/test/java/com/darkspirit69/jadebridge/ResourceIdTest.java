package com.darkspirit69.jadebridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class ResourceIdTest {
    @Test
    void parsesDefaultAndExplicitNamespacesLikeMinecraftIdentifiers() {
        assertEquals(ResourceId.of("minecraft", "entity_health"), ResourceId.parse("entity_health"));
        assertEquals(ResourceId.of("minecraft", "entity_health"), ResourceId.parse(":entity_health"));
        assertEquals(ResourceId.of("jade", "object_name"), ResourceId.parse("jade:object_name"));
        assertEquals("jade:object_name", ResourceId.parse("jade:object_name").toString());
    }

    @Test
    void rejectsInvalidNamespacesPathsAndOrderingIsDeterministic() {
        for (String invalid : List.of("", "Bad:path", "jade:Bad", "jade:has space", "jade:a:b", "jade:")) {
            assertThrows(IllegalArgumentException.class, () -> ResourceId.parse(invalid));
        }
        List<ResourceId> sorted = List.of(ResourceId.parse("jade:z"), ResourceId.parse("minecraft:a"),
                ResourceId.parse("jade:a")).stream().sorted().toList();
        assertEquals(List.of(ResourceId.parse("jade:a"), ResourceId.parse("jade:z"),
                ResourceId.parse("minecraft:a")), sorted);
    }
}
