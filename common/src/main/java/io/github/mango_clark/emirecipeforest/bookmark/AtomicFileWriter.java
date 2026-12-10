package io.github.mango_clark.emirecipeforest.bookmark;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Writes EMI's persistent data without truncating the previous copy. */
public final class AtomicFileWriter extends FileWriter {
    private final Path temporary;
    private final Path destination;

    public AtomicFileWriter(File destination) throws IOException {
        this(destination.toPath().toAbsolutePath(), true);
    }

    private AtomicFileWriter(Path destination, boolean ignored) throws IOException {
        this(destination, Files.createTempFile(destination.getParent(), ".emi-", ".tmp"));
    }

    private AtomicFileWriter(Path destination, Path temporary) throws IOException {
        super(temporary.toFile());
        this.destination = destination;
        this.temporary = temporary;
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
