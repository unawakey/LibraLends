package com.libralends.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class DatabaseConfig {

    private final Properties properties = new Properties();

    public DatabaseConfig() throws IOException {
        try (InputStream input = Files.newInputStream(Path.of("database.properties"))) {
            properties.load(input);
        }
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
