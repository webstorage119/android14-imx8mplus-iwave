package com.catis.biodb;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration class for database schema.
 * Makes it easy to adapt to different database structures.
 */
public class DatabaseConfig {
    private String tableName;
    private String idColumn;
    private Map<String, ColumnConfig> columns;
    private Map<String, String[]> columnAliases;

    public DatabaseConfig() {
        this.columns = new HashMap<>();
        this.columnAliases = new HashMap<>();
    }

    public static class ColumnConfig {
        public final String name;
        public final ColumnType type;
        public final boolean required;

        public ColumnConfig(String name, ColumnType type, boolean required) {
            this.name = name;
            this.type = type;
            this.required = required;
        }
    }

    public enum ColumnType {
        INTEGER,
        TEXT,
        BLOB
    }

    // Builder pattern for easy configuration
    public static class Builder {
        private DatabaseConfig config;

        public Builder() {
            config = new DatabaseConfig();
        }

        public Builder tableName(String tableName) {
            config.tableName = tableName;
            return this;
        }

        public Builder idColumn(String idColumn) {
            config.idColumn = idColumn;
            return this;
        }

        public Builder addColumn(String key, String columnName, ColumnType type, boolean required) {
            config.columns.put(key, new ColumnConfig(columnName, type, required));
            return this;
        }

        public Builder addColumnAliases(String key, String... aliases) {
            config.columnAliases.put(key, aliases);
            return this;
        }

        public DatabaseConfig build() {
            // Set defaults if not specified
            if (config.idColumn == null) {
                config.idColumn = "id";
            }
            return config;
        }
    }

    // Getters
    public String getTableName() {
        return tableName;
    }

    public String getIdColumn() {
        return idColumn;
    }

    public ColumnConfig getColumn(String key) {
        return columns.get(key);
    }

    public String[] getColumnAliases(String key) {
        return columnAliases.get(key);
    }

    public boolean hasColumn(String key) {
        return columns.containsKey(key);
    }

    /**
     * Creates a default configuration for biometric databases.
     */
    public static DatabaseConfig createBiometricConfig() {
        return new Builder()
                .tableName("subjects")
                .idColumn("id")
                .addColumn("id", "id", ColumnType.INTEGER, true)
                .addColumnAliases("id", "ID", "_id", "Id")
                .addColumn("subjectid", "subjectid", ColumnType.TEXT, false)
                .addColumnAliases("subjectid", "subjectId", "SubjectId", "SUBJECTID")
                .addColumn("galleryid", "galleryid", ColumnType.TEXT, false)
                .addColumnAliases("galleryid", "galleryId", "GalleryId", "GALLERYID")
                .addColumn("template", "template", ColumnType.BLOB, false)
                .addColumnAliases("template", "Template", "TEMPLATE")
                .addColumn("thumbnail", "thumbnail", ColumnType.BLOB, false)
                .addColumnAliases("thumbnail", "Thumbnail", "THUMBNAIL")
                .build();
    }

    /**
     * Example: Creates a generic user database configuration.
     * You can create similar methods for other database types.
     */
    public static DatabaseConfig createUserDatabaseConfig() {
        return new Builder()
                .tableName("users")
                .idColumn("user_id")
                .addColumn("id", "user_id", ColumnType.INTEGER, true)
                .addColumnAliases("id", "userId", "ID")
                .addColumn("name", "username", ColumnType.TEXT, false)
                .addColumnAliases("name", "user_name", "UserName")
                .addColumn("email", "email", ColumnType.TEXT, false)
                .addColumn("avatar", "avatar", ColumnType.BLOB, false)
                .build();
    }
}
