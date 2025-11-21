# BioDB - Modular Architecture Documentation

## Overview

BioDB has been refactored to support multiple database types through a modular, configurable architecture. This makes it easy to adapt the app to work with any SQLite database structure.

## Architecture Components

### 1. DatabaseConfig
Defines the database schema configuration including table name, columns, and column aliases.

**Key Features:**
- Builder pattern for easy configuration
- Column type definitions (INTEGER, TEXT, BLOB)
- Column alias support for flexible column name matching
- Pre-configured defaults for common use cases

**Example:**
```java
DatabaseConfig config = new DatabaseConfig.Builder()
    .tableName("users")
    .idColumn("user_id")
    .addColumn("id", "user_id", ColumnType.INTEGER, true)
    .addColumn("name", "username", ColumnType.TEXT, false)
    .addColumnAliases("name", "user_name", "UserName")
    .addColumn("email", "email", ColumnType.TEXT, false)
    .addColumn("avatar", "avatar", ColumnType.BLOB, false)
    .build();
```

### 2. RecordMapper<T>
Generic interface for mapping database rows to Java objects.

**Methods:**
- `mapRow(Cursor, DatabaseConfig)`: Maps a cursor row to an object
- `getDisplayName(T)`: Gets the display name for UI
- `getId(T)`: Gets the record ID
- `setSelected(T, boolean)`: Sets selection state
- `isSelected(T)`: Gets selection state

**Example Implementation:**
```java
public class UserMapper implements RecordMapper<User> {
    @Override
    public User mapRow(Cursor cursor, DatabaseConfig config) {
        User user = new User();
        user.setId(getColumnValue(cursor, config, "id", -1));
        user.setName(getColumnValue(cursor, config, "name", ""));
        user.setEmail(getColumnValue(cursor, config, "email", ""));
        return user;
    }

    @Override
    public String getDisplayName(User user) {
        return user.getName();
    }

    @Override
    public int getId(User user) {
        return user.getId();
    }

    // ... other methods
}
```

### 3. GenericDatabaseHelper<T>
Type-safe generic helper for database operations.

**Features:**
- Works with any database schema through DatabaseConfig
- Type-safe operations through generics
- Progress callback support
- Automatic column alias resolution
- Comprehensive error logging

**Usage:**
```java
// Create config and mapper
DatabaseConfig config = DatabaseConfig.createUserDatabaseConfig();
RecordMapper<User> mapper = new UserMapper();

// Create helper
GenericDatabaseHelper<User> helper =
    new GenericDatabaseHelper<>(config, mapper);

// Use helper
helper.openDatabase(path);
List<User> users = helper.getAllRecords();
```

### 4. BiometricRecordMapper
Pre-built implementation for biometric databases.

**Handles:**
- ID mapping with alias support
- Subject ID mapping
- Gallery ID mapping
- Template BLOB data
- Thumbnail BLOB data with automatic Bitmap decoding

## How to Adapt to a New Database

### Step 1: Create a Data Model
```java
public class Product {
    private int id;
    private String name;
    private String description;
    private double price;
    private byte[] image;
    private boolean selected;

    // Getters and setters...
}
```

### Step 2: Create a DatabaseConfig
```java
public static DatabaseConfig createProductConfig() {
    return new DatabaseConfig.Builder()
        .tableName("products")
        .idColumn("product_id")
        .addColumn("id", "product_id", ColumnType.INTEGER, true)
        .addColumnAliases("id", "ProductID", "ID")
        .addColumn("name", "product_name", ColumnType.TEXT, true)
        .addColumnAliases("name", "ProductName", "Name")
        .addColumn("description", "desc", ColumnType.TEXT, false)
        .addColumnAliases("description", "Description", "DESCRIPTION")
        .addColumn("price", "price", ColumnType.REAL, false)
        .addColumn("image", "product_image", ColumnType.BLOB, false)
        .build();
}
```

### Step 3: Create a RecordMapper
```java
public class ProductMapper implements RecordMapper<Product> {
    @Override
    public Product mapRow(Cursor cursor, DatabaseConfig config) {
        Product product = new Product();

        // Map columns using helper method
        product.setId(getColumnValue(cursor, config, "id", -1));
        product.setName(getColumnValue(cursor, config, "name", ""));
        product.setDescription(getColumnValue(cursor, config, "description", ""));
        product.setPrice(getColumnValue(cursor, config, "price", 0.0));
        product.setImage(getColumnValue(cursor, config, "image", null));

        return product;
    }

    @Override
    public String getDisplayName(Product product) {
        return product.getName();
    }

    @Override
    public int getId(Product product) {
        return product.getId();
    }

    @Override
    public void setSelected(Product product, boolean selected) {
        product.setSelected(selected);
    }

    @Override
    public boolean isSelected(Product product) {
        return product.isSelected();
    }

    // Helper method for column value extraction
    private int getColumnValue(Cursor cursor, DatabaseConfig config, String key, int defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        return index >= 0 ? cursor.getInt(index) : defaultValue;
    }

    private String getColumnValue(Cursor cursor, DatabaseConfig config, String key, String defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        return index >= 0 ? cursor.getString(index) : defaultValue;
    }

    private byte[] getColumnValue(Cursor cursor, DatabaseConfig config, String key, byte[] defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        return index >= 0 ? cursor.getBlob(index) : defaultValue;
    }

    private int findColumnIndex(Cursor cursor, DatabaseConfig config, String key) {
        // Try primary column name
        DatabaseConfig.ColumnConfig column = config.getColumn(key);
        if (column != null) {
            int index = cursor.getColumnIndex(column.name);
            if (index >= 0) return index;
        }

        // Try aliases
        String[] aliases = config.getColumnAliases(key);
        if (aliases != null) {
            for (String alias : aliases) {
                int index = cursor.getColumnIndex(alias);
                if (index >= 0) return index;
            }
        }

        return -1;
    }
}
```

### Step 4: Create a Custom Helper (Optional)
```java
public class ProductDatabaseHelper {
    private final GenericDatabaseHelper<Product> genericHelper;

    public ProductDatabaseHelper() {
        DatabaseConfig config = DatabaseConfig.createProductConfig();
        this.genericHelper = new GenericDatabaseHelper<>(config, new ProductMapper());
    }

    // Delegate methods...
    public boolean openDatabase(String path) {
        return genericHelper.openDatabase(path);
    }

    public List<Product> getAllProducts() {
        return genericHelper.getAllRecords();
    }

    // Custom methods specific to products...
    public List<Product> searchByPriceRange(double min, double max) {
        // Custom search logic
    }
}
```

### Step 5: Update MainActivity
```java
// In MainActivity onCreate():
private ProductDatabaseHelper databaseHelper;

@Override
protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);

    // Use your custom helper
    databaseHelper = new ProductDatabaseHelper();

    // Rest of initialization...
}
```

## Benefits of This Architecture

### 1. **Flexibility**
- Easy to adapt to any database structure
- Column name variations handled automatically
- No code changes needed for different schemas

### 2. **Maintainability**
- Clear separation of concerns
- Configuration separate from logic
- Easy to understand and modify

### 3. **Reusability**
- GenericDatabaseHelper works with any type
- RecordMapper interface promotes consistency
- DatabaseConfig can be shared across projects

### 4. **Type Safety**
- Generic types prevent casting errors
- Compile-time type checking
- Better IDE support and autocomplete

### 5. **Testability**
- Easy to mock interfaces
- Config can be swapped for testing
- Clear dependencies

## Migration Guide

### From Old Architecture
**Old way:**
```java
// Hard-coded table and columns
DatabaseHelper helper = new DatabaseHelper();
helper.openDatabase(path);
List<BiometricRecord> records = helper.getAllRecords();
```

**New way (backward compatible):**
```java
// Still works! Uses default biometric config internally
DatabaseHelper helper = new DatabaseHelper();
helper.openDatabase(path);
List<BiometricRecord> records = helper.getAllRecords();
```

**New way (explicit config):**
```java
// Custom configuration
DatabaseConfig config = DatabaseConfig.createBiometricConfig();
DatabaseHelper helper = new DatabaseHelper(config);
helper.openDatabase(path);
List<BiometricRecord> records = helper.getAllRecords();
```

**New way (fully generic):**
```java
// Complete control
DatabaseConfig config = new DatabaseConfig.Builder()
    .tableName("my_table")
    // ... configure
    .build();

GenericDatabaseHelper<MyRecord> helper =
    new GenericDatabaseHelper<>(config, new MyRecordMapper());

helper.openDatabase(path);
List<MyRecord> records = helper.getAllRecords();
```

## Best Practices

1. **Use Builder Pattern**: Always use `DatabaseConfig.Builder` for configuration
2. **Add Aliases**: Include common column name variations as aliases
3. **Document Schema**: Keep database schema documentation up to date
4. **Test Mappings**: Verify RecordMapper with different data types
5. **Handle Nulls**: Always provide default values in getColumnValue methods
6. **Log Errors**: Use comprehensive logging in custom mappers
7. **Reuse Configs**: Create static factory methods for common configurations

## Performance Considerations

- **Column Resolution**: Alias lookup is fast (O(n) where n = number of aliases)
- **Memory**: GenericDatabaseHelper doesn't cache data unnecessarily
- **Threading**: All database operations should still be done on background threads
- **Cursor Management**: Cursors are properly closed in finally blocks

## Future Enhancements

Potential additions to the architecture:

1. **Annotation-based mapping**: Use annotations instead of manual mapping
2. **JSON configuration**: Load DatabaseConfig from JSON files
3. **Schema validation**: Verify database matches configuration
4. **Migration support**: Handle schema version changes
5. **Query builder**: Type-safe SQL query construction
6. **Caching layer**: Optional in-memory cache for frequently accessed data

## Examples Directory

See `examples/` directory for complete working examples:
- `UserDatabaseExample.java`: Simple user database
- `ProductCatalogExample.java`: E-commerce product catalog
- `CustomSchemaExample.java`: Complex custom schema with relationships

## Support

For questions or issues with the modular architecture, please refer to:
- This documentation
- Code comments in source files
- Example implementations
- GitHub issues
