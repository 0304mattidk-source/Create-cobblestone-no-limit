package dk.matti.nolimit;

import java.io.IOException;
import java.nio.file.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GeneratorTest {
    @Test void dedicatedRequiresOp() {
        assertFalse(Access.canAdd(true, false, false));
        assertFalse(Access.canAdd(true, true, false));
        assertTrue(Access.canAdd(true, false, true));
    }

    @Test void localOwnerAndLan() {
        assertTrue(Access.canAdd(false, true, false));
        assertFalse(Access.canAdd(false, false, false));
        assertTrue(Access.canAdd(false, false, true));
    }

    @Test void persistentAndWorldSpecific(@TempDir Path temp) throws IOException {
        Path first = Files.createDirectory(temp.resolve("first"));
        var store = new WorldStore(first);
        store.save("minecraft:dirt");
        store.save("minecraft:dirt");
        store.save("create:andesite_casing");
        assertEquals(Set.of("minecraft:dirt", "create:andesite_casing"), new WorldStore(first).entries());
        assertTrue(new WorldStore(temp).entries().isEmpty());
    }

    @Test void failedWriteLeavesStateUnchanged(@TempDir Path temp) throws IOException {
        var store = new WorldStore(temp.resolve("missing"));
        assertThrows(IOException.class, () -> store.save("minecraft:dirt"));
        assertTrue(store.entries().isEmpty());
    }

    @Test void removalPreservesOtherTypes(@TempDir Path temp) throws IOException {
        var store = new WorldStore(temp);
        store.save("minecraft:oak_log");
        store.save("minecraft:oak_planks");
        assertFalse(store.remove("minecraft:cobblestone"));
        assertTrue(store.remove("minecraft:oak_log"));
        assertFalse(store.remove("minecraft:oak_log"));
        assertEquals(Set.of("minecraft:oak_planks"), new WorldStore(temp).entries());
        assertTrue(store.remove("minecraft:oak_planks"));
        assertTrue(new WorldStore(temp).entries().isEmpty());
    }
}
