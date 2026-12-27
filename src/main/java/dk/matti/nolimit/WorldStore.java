package dk.matti.nolimit;

import java.io.IOException;
import java.nio.file.*;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

final class WorldStore {
    private final Path file;
    private final Set<String> saved = new LinkedHashSet<>();

    WorldStore(Path root) throws IOException {
        file = root.resolve(NoLimit.ID + ".txt");
        if (!Files.notExists(file)) saved.addAll(Files.readAllLines(file));
    }

    Set<String> entries() {
        return Collections.unmodifiableSet(saved);
    }

    void save(String id) throws IOException {
        var next = new LinkedHashSet<>(saved);
        next.add(id);
        write(next);
    }

    boolean remove(String id) throws IOException {
        var next = new LinkedHashSet<>(saved);
        if (!next.remove(id)) return false;
        write(next);
        return true;
    }

    private void write(Set<String> next) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), "generator-", ".tmp");
        try {
            Files.write(temp, next);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        saved.clear();
        saved.addAll(next);
    }
}
