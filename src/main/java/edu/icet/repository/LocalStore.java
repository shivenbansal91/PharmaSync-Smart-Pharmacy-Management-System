package edu.icet.repository;

import edu.icet.model.PharmacyData;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

public final class LocalStore implements AutoCloseable {
    private final Path file;
    private final FileChannel lockChannel;
    private final FileLock lock;

    public LocalStore(Path file) throws IOException {
        this.file = file.toAbsolutePath();
        Files.createDirectories(this.file.getParent());
        lockChannel = FileChannel.open(this.file.resolveSibling(this.file.getFileName() + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            lock = lockChannel.tryLock();
            if (lock == null) {
                throw new IOException("PharmaSync is already open with this data file.");
            }
        } catch (OverlappingFileLockException e) {
            lockChannel.close();
            throw new IOException("PharmaSync is already open with this data file.", e);
        } catch (IOException e) {
            lockChannel.close();
            throw e;
        }
    }

    public PharmacyData load() throws IOException {
        if (Files.notExists(file)) {
            return null;
        }
        try (ObjectInputStream input = new ObjectInputStream(Files.newInputStream(file))) {
            input.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "maxdepth=24;maxrefs=2000000;edu.icet.model.*;java.base/*;!*"));
            if (input.readInt() != 1 || !(input.readObject() instanceof PharmacyData data)) {
                throw new IOException("This PharmaSync data file has an unsupported format.");
            }
            return data;
        } catch (ClassNotFoundException | RuntimeException e) {
            throw new IOException("Unable to read the PharmaSync data file.", e);
        }
    }

    public void save(PharmacyData data) throws IOException {
        Path pending = Files.createTempFile(file.getParent(), "pharmasync-", ".tmp");
        try {
            try (var stream = new FileOutputStream(pending.toFile());
                 var output = new ObjectOutputStream(stream)) {
                output.writeInt(1);
                output.writeObject(data);
                output.flush();
                stream.getFD().sync();
            }
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    @Override
    public void close() throws IOException {
        try (lockChannel) {
            lock.release();
        }
    }
}
