package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import io.github.mango_clark.emirecipeforest.bookmark.AtomicFileWriter;

class AtomicFileWriterTest {
    @TempDir Path directory;

    @Test
    void preservesExistingDataUntilWriterCloses() throws Exception {
        Path file = directory.resolve("emi.json");
        Files.writeString(file, "old favorites");
        try (var writer = new AtomicFileWriter(file.toFile())) {
            writer.write("new favorites");
            writer.flush();
            assertEquals("old favorites", Files.readString(file));
        }
        assertEquals("new favorites", Files.readString(file));
    }

    @Test
    void failedReplacementPreservesDestination() throws Exception {
        Path destination = Files.createDirectory(directory.resolve("emi.json"));
        Files.writeString(destination.resolve("existing"), "keep");
        var writer = new AtomicFileWriter(destination.toFile());
        writer.write("new favorites");
        assertThrows(java.io.IOException.class, writer::close);
        assertEquals("keep", Files.readString(destination.resolve("existing")));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }
}
