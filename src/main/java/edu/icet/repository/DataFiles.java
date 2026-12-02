package edu.icet.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class DataFiles {
    private static final String STOCK_NAME = "pharmacy.bin";
    private static final String ACCOUNT_NAME = STOCK_NAME + ".accounts.properties";

    private DataFiles() {}

    public static Path resolve() throws IOException {
        String override = System.getProperty("pharmasync.data", System.getProperty("careware.data"));
        if (override != null) {
            return Path.of(override);
        }
        Path home = Path.of(System.getProperty("user.home"));
        Path directory = home.resolve(".pharmasync");
        Path previous = home.resolve(".careware");
        if (Files.notExists(directory) && Files.isRegularFile(previous.resolve(STOCK_NAME))) {
            importPrevious(previous, directory);
        }
        return directory.resolve(STOCK_NAME);
    }

    private static void importPrevious(Path previous, Path destination) throws IOException {
        try (var store = new LocalStore(previous.resolve(STOCK_NAME))) {
            if (Files.exists(destination)) {
                return;
            }
            if (store.load() == null) {
                throw new IOException("The previous inventory file disappeared before it could be copied.");
            }
            Path staged = Files.createTempDirectory(destination.getParent(), ".pharmasync-import-");
            try {
                Files.copy(previous.resolve(STOCK_NAME), staged.resolve(STOCK_NAME));
                Path accounts = previous.resolve(ACCOUNT_NAME);
                if (Files.exists(accounts)) {
                    Files.copy(accounts, staged.resolve(ACCOUNT_NAME));
                }
                Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(staged.resolve(ACCOUNT_NAME));
                Files.deleteIfExists(staged.resolve(STOCK_NAME));
                Files.deleteIfExists(staged);
            }
        }
    }
}
