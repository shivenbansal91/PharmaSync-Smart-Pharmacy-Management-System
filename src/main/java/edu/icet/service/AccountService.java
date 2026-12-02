package edu.icet.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class AccountService {
    public record Account(String username, boolean manager) {
        public String name() {
            return manager ? "Store manager" : "Cashier";
        }
    }

    private static final String MANAGER = "manager";
    private static final String CASHIER = "cashier";
    private static final String PENDING = "pending";
    private static final int ITERATIONS = 210_000;

    private final Path file;
    private final Properties users = new Properties();
    private final SecureRandom random = new SecureRandom();

    public AccountService(Path stockFile) throws IOException {
        Path stock = stockFile.toAbsolutePath();
        file = stock.resolveSibling(stock.getFileName() + ".staff.properties");
        Path previous = stock.resolveSibling(stock.getFileName() + ".accounts.properties");
        Path source = Files.exists(file) ? file : previous;
        if (Files.exists(source)) {
            try (var input = Files.newInputStream(source)) {
                users.load(input);
            }
        }
    }

    public boolean needsSetup() {
        return users.isEmpty();
    }

    public Account createManager(String username, String password) {
        if (!needsSetup()) {
            throw new IllegalArgumentException("A store manager account is already set up.");
        }
        return new Account(create(username, password, MANAGER), true);
    }

    public Account createCashier(Account manager, String username, String password) {
        requireManager(manager);
        return new Account(create(username, password, CASHIER), false);
    }

    public String registerCashier(String username, String password) {
        if (needsSetup()) {
            throw new IllegalArgumentException("Set up the store manager account before registering cashiers.");
        }
        return create(username, password, PENDING);
    }

    public List<String> pendingCashiers(Account manager) {
        requireManager(manager);
        return users.stringPropertyNames().stream()
                .filter(username -> users.getProperty(username).startsWith(PENDING + ":"))
                .sorted()
                .toList();
    }

    public void reviewCashier(Account manager, String username, boolean approve) {
        requireManager(manager);
        String entry = users.getProperty(username, "");
        if (!entry.startsWith(PENDING + ":")) {
            throw new IllegalArgumentException("This registration request has already been reviewed.");
        }
        update(username, approve ? CASHIER + entry.substring(PENDING.length()) : null);
    }

    public Account authenticate(String username, String password) {
        String key = normalize(username);
        String entry = users.getProperty(key);
        if (entry == null || password.isEmpty() || password.length() > 128) {
            return null;
        }
        String[] fields = entry.split(":", -1);
        var base64 = Base64.getDecoder();
        byte[] expected = base64.decode(fields[2]);
        byte[] actual = derive(password, base64.decode(fields[1]));
        if (!MessageDigest.isEqual(expected, actual)) {
            return null;
        }
        return switch (fields[0]) {
            case MANAGER -> new Account(key, true);
            case CASHIER -> new Account(key, false);
            case PENDING -> throw new IllegalArgumentException("Your registration is waiting for manager approval.");
            default -> null;
        };
    }

    public Account authenticate(String username, String password, boolean managerSignIn) {
        Account account = authenticate(username, password);
        if (account != null && account.manager() != managerSignIn) {
            String role = account.manager() ? "Manager" : "Cashier";
            throw new IllegalArgumentException("Select " + role + " to sign in with this account.");
        }
        return account;
    }

    private static void requireManager(Account manager) {
        if (manager == null || !manager.manager()) {
            throw new IllegalArgumentException("Only a store manager can manage cashier accounts.");
        }
    }

    private String create(String username, String password, String role) {
        String key = normalize(username);
        if (!key.matches("[a-z0-9][a-z0-9._-]{2,29}")) {
            throw new IllegalArgumentException("Use 3–30 letters, numbers, dots, hyphens or underscores for the username.");
        }
        if (password.length() < 8 || password.length() > 128 || password.isBlank()) {
            throw new IllegalArgumentException("Use a password of 8–128 characters.");
        }
        if (users.containsKey(key)) {
            throw new IllegalArgumentException("This username is already in use.");
        }
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        var base64 = Base64.getEncoder();
        update(key, role + ":" + base64.encodeToString(salt) + ":" + base64.encodeToString(derive(password, salt)));
        return key;
    }

    private void update(String username, String value) {
        var updated = new Properties();
        updated.putAll(users);
        if (value == null) {
            updated.remove(username);
        } else {
            updated.setProperty(username, value);
        }
        persist(updated);
        users.clear();
        users.putAll(updated);
    }

    private void persist(Properties updated) {
        try {
            Path staged = Files.createTempFile(file.getParent(), "accounts-", ".tmp");
            try {
                try (var output = Files.newOutputStream(staged)) {
                    updated.store(output, "PharmaSync staff accounts");
                }
                Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(staged);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("The account could not be saved. Check access to the PharmaSync data folder.", e);
        }
    }

    private static byte[] derive(String password, byte[] salt) {
        var spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password verification is unavailable.", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String normalize(String user) {
        return user.strip().toLowerCase(Locale.ROOT);
    }
}
