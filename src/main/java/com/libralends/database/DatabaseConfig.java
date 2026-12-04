package com.libralends.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Properties;

public final class DatabaseConfig {

    private static final String CONFIG_PROPERTY = "libralends.config";
    private static final String CONFIG_FILE = "database.properties";

    private final Properties properties = new Properties();

    public DatabaseConfig() throws IOException {
        Path configPath = findConfigPath();
        String readError = "Could not read database configuration at " + configPath.toAbsolutePath()
                + ". Check that it is a readable properties file.";
        if (!Files.isRegularFile(configPath)) {
            throw new IOException(readError);
        }
        try (InputStream input = Files.newInputStream(configPath)) {
            properties.load(input);
        } catch (IOException | IllegalArgumentException exception) {
            throw new IOException(readError, exception);
        }
    }

    private static Path findConfigPath() throws IOException {
        String explicitPath = System.getProperty(CONFIG_PROPERTY);
        if (explicitPath != null) {
            if (explicitPath.isBlank()) {
                throw new IOException("Set -Dlibralends.config to the path of a database properties file.");
            }
            try {
                return Path.of(explicitPath);
            } catch (InvalidPathException exception) {
                throw new IOException("Invalid path in -Dlibralends.config. Enter a valid file path.", exception);
            }
        }

        Path workingConfig = Path.of(CONFIG_FILE);
        // Fall back to the home directory only when the working-directory file is absent.
        if (!Files.notExists(workingConfig)) {
            return workingConfig;
        }

        Path homeConfig = Path.of(System.getProperty("user.home"), ".libralends", CONFIG_FILE);
        if (!Files.notExists(homeConfig)) {
            return homeConfig;
        }

        throw new IOException("Database configuration is missing. Place database.properties in the working "
                + "directory or in .libralends in your home directory, or set -Dlibralends.config.");
    }

    public String getUrl() {
        return properties.getProperty("db.url");
    }

    public String getUsername() {
        return properties.getProperty("db.username");
    }

    public String getPassword() {
        return properties.getProperty("db.password");
    }
}
