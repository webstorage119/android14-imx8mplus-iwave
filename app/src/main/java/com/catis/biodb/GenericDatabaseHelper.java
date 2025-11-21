package com.catis.biodb;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Generic database helper that works with any database schema.
 * Uses DatabaseConfig and RecordMapper for flexibility.
 *
 * @param <T> The type of record to work with
 */
public class GenericDatabaseHelper<T> {
    private static final String TAG = "GenericDatabaseHelper";

    private final DatabaseConfig config;
    private final RecordMapper<T> mapper;
    private SQLiteDatabase database;
    private String databasePath;

    public interface ProgressCallback {
        void onProgress(int current, int total);
        boolean isCancelled();
    }

    public GenericDatabaseHelper(DatabaseConfig config, RecordMapper<T> mapper) {
        this.config = config;
        this.mapper = mapper;
    }

    public boolean openDatabase(String path) {
        try {
            closeDatabase();
            database = SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE);
            databasePath = path;
            Log.d(TAG, "Database opened: " + path);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to open database: " + e.getMessage(), e);
            return false;
        }
    }

    public void closeDatabase() {
        if (database != null && database.isOpen()) {
            database.close();
            database = null;
            databasePath = null;
            Log.d(TAG, "Database closed");
        }
    }

    public boolean isOpen() {
        return database != null && database.isOpen();
    }

    public String getDatabasePath() {
        return databasePath;
    }

    public List<T> getAllRecords() {
        return getAllRecords(null);
    }

    public List<T> getAllRecords(ProgressCallback callback) {
        List<T> records = new ArrayList<>();
        if (!isOpen()) {
            return records;
        }

        Cursor cursor = null;
        try {
            cursor = database.query(
                    config.getTableName(),
                    null, // Get ALL columns
                    null, null, null, null, null
            );

            if (cursor != null && cursor.moveToFirst()) {
                logDatabaseStructure(cursor);

                int total = cursor.getCount();
                int current = 0;

                do {
                    if (callback != null && callback.isCancelled()) {
                        Log.d(TAG, "Loading cancelled at record " + current + " of " + total);
                        break;
                    }

                    T record = mapper.mapRow(cursor, config);
                    records.add(record);

                    current++;
                    if (callback != null && current % 100 == 0) {
                        callback.onProgress(current, total);
                    }
                } while (cursor.moveToNext());

                if (callback != null && !callback.isCancelled()) {
                    callback.onProgress(total, total);
                }
            }

            Log.d(TAG, "Loaded " + records.size() + " records");
        } catch (Exception e) {
            Log.e(TAG, "Error loading records: " + e.getMessage(), e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        return records;
    }

    public List<T> getRecordsPage(int limit, int offset, ProgressCallback callback) {
        List<T> records = new ArrayList<>();
        if (!isOpen()) {
            return records;
        }

        Cursor cursor = null;
        try {
            // Only select lightweight columns - exclude BLOB columns (template, thumbnail)
            String[] columns = new String[]{
                config.getIdColumn(),
                config.getColumn("subjectid") != null ? config.getColumn("subjectid").name : "subjectid",
                config.getColumn("galleryid") != null ? config.getColumn("galleryid").name : "galleryid"
            };
            
            cursor = database.query(
                    config.getTableName(),
                    columns, // Only lightweight columns - NO BLOBs!
                    null, null, null, null,
                    config.getIdColumn() + " ASC",
                    offset + "," + limit
            );

            if (cursor != null && cursor.moveToFirst()) {
                int total = cursor.getCount();
                int current = 0;

                do {
                    if (callback != null && callback.isCancelled()) {
                        Log.d(TAG, "Loading cancelled at record " + current + " of " + total);
                        break;
                    }

                    T record = mapper.mapRow(cursor, config);
                    records.add(record);

                    current++;
                    if (callback != null && current % 100 == 0) {
                        callback.onProgress(offset + current, offset + total);
                    }
                } while (cursor.moveToNext());

                if (callback != null && !callback.isCancelled()) {
                    callback.onProgress(offset + total, offset + total);
                }
            }

            Log.d(TAG, "Loaded " + records.size() + " lightweight records (offset: " + offset + ", limit: " + limit + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error loading records page: " + e.getMessage(), e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        return records;
    }

    // Load thumbnail for a specific record on-demand
    public byte[] getThumbnailForRecord(int recordId) {
        if (!isOpen()) {
            Log.w(TAG, "Database not open, cannot load thumbnail for record " + recordId);
            return null;
        }

        Cursor cursor = null;
        try {
            cursor = database.query(
                    config.getTableName(),
                    null, // Get all columns to check aliases
                    config.getIdColumn() + " = ?",
                    new String[]{String.valueOf(recordId)},
                    null, null, null
            );

            if (cursor != null && cursor.moveToFirst()) {
                // Get primary column name and aliases
                String primaryColumn = config.getColumn("thumbnail") != null ?
                    config.getColumn("thumbnail").name : "thumbnail";
                String[] aliases = config.getColumnAliases("thumbnail");

                // Try primary column name first
                int thumbnailIndex = cursor.getColumnIndex(primaryColumn);

                // If not found, try aliases
                if (thumbnailIndex < 0 && aliases != null) {
                    for (String alias : aliases) {
                        thumbnailIndex = cursor.getColumnIndex(alias);
                        if (thumbnailIndex >= 0) {
                            Log.d(TAG, "Found thumbnail column using alias: " + alias + " for record " + recordId);
                            break;
                        }
                    }
                }
                
                if (thumbnailIndex >= 0) {
                    byte[] data = cursor.getBlob(thumbnailIndex);
                    Log.d(TAG, "Loaded thumbnail for record " + recordId + ", size: " + (data != null ? data.length : 0) + " bytes");
                    return data;
                } else {
                    Log.w(TAG, "Thumbnail column not found in cursor for record " + recordId);
                }
            } else {
                Log.w(TAG, "No record found with ID: " + recordId);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading thumbnail for record " + recordId + ": " + e.getMessage(), e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        
        return null;
    }

    public List<T> searchRecords(String keyword, String searchField) {
        List<T> records = new ArrayList<>();
        if (!isOpen() || keyword == null || keyword.isEmpty()) {
            return getAllRecords();
        }

        // Get the actual column name from config
        DatabaseConfig.ColumnConfig column = config.getColumn(searchField);
        if (column == null) {
            Log.w(TAG, "Search field '" + searchField + "' not found in config");
            return records;
        }

        Cursor cursor = null;
        try {
            String selection = column.name + " LIKE ?";
            String[] selectionArgs = new String[]{"%" + keyword + "%"};

            cursor = database.query(
                    config.getTableName(),
                    null,
                    selection, selectionArgs, null, null, config.getIdColumn() + " ASC"
            );

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    T record = mapper.mapRow(cursor, config);
                    records.add(record);
                } while (cursor.moveToNext());
            }

            Log.d(TAG, "Search found " + records.size() + " records for '" + keyword + "' in " + searchField);
        } catch (Exception e) {
            Log.e(TAG, "Error searching records: " + e.getMessage(), e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        return records;
    }

    public boolean deleteRecords(List<Integer> ids) {
        if (!isOpen() || ids == null || ids.isEmpty()) {
            return false;
        }

        try {
            database.beginTransaction();
            for (Integer id : ids) {
                database.delete(config.getTableName(), config.getIdColumn() + " = ?", new String[]{String.valueOf(id)});
            }
            database.setTransactionSuccessful();
            Log.d(TAG, "Deleted " + ids.size() + " records");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error deleting records: " + e.getMessage(), e);
            return false;
        } finally {
            database.endTransaction();
        }
    }

    public boolean clearAllRecords() {
        if (!isOpen()) {
            return false;
        }

        try {
            int deletedCount = database.delete(config.getTableName(), null, null);
            Log.d(TAG, "Cleared all records: " + deletedCount);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error clearing records: " + e.getMessage(), e);
            return false;
        }
    }

    public int getRecordCount() {
        if (!isOpen()) {
            return 0;
        }

        Cursor cursor = null;
        try {
            cursor = database.rawQuery("SELECT COUNT(*) FROM " + config.getTableName(), null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error counting records: " + e.getMessage(), e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return 0;
    }

    private void logDatabaseStructure(Cursor cursor) {
        String[] columnNames = cursor.getColumnNames();
        Log.d(TAG, "=== DATABASE STRUCTURE ===");
        Log.d(TAG, "Table: " + config.getTableName());
        Log.d(TAG, "Total records: " + cursor.getCount());
        Log.d(TAG, "Columns: " + java.util.Arrays.toString(columnNames));
        Log.d(TAG, "Column count: " + columnNames.length);
        for (int i = 0; i < columnNames.length; i++) {
            Log.d(TAG, "  Column " + i + ": " + columnNames[i]);
        }
        Log.d(TAG, "=========================");
    }
}

