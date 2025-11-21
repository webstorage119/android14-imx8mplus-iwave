package com.catis.biodb;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper {
    private static final String TAG = "DatabaseHelper";
    private static final String TABLE_NAME = "subjects";

    private SQLiteDatabase database;
    private String databasePath;

    public interface ProgressCallback {
        void onProgress(int current, int total);
        boolean isCancelled();
    }

    public DatabaseHelper() {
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

    public List<BiometricRecord> getAllRecords() {
        return getAllRecords(null);
    }

    public List<BiometricRecord> getAllRecords(ProgressCallback callback) {
        List<BiometricRecord> records = new ArrayList<>();
        if (!isOpen()) {
            return records;
        }

        Cursor cursor = null;
        try {
            cursor = database.query(
                    TABLE_NAME,
                    null, // Get ALL columns to see what's available
                    null, null, null, null, null
            );

            if (cursor != null && cursor.moveToFirst()) {
                // Log all column names
                String[] columnNames = cursor.getColumnNames();
                Log.d(TAG, "=== DATABASE STRUCTURE ===");
                Log.d(TAG, "Table: " + TABLE_NAME);
                Log.d(TAG, "Total records: " + cursor.getCount());
                Log.d(TAG, "Columns: " + java.util.Arrays.toString(columnNames));
                Log.d(TAG, "Column count: " + columnNames.length);
                for (int i = 0; i < columnNames.length; i++) {
                    Log.d(TAG, "  Column " + i + ": " + columnNames[i]);
                }
                Log.d(TAG, "=========================");

                int total = cursor.getCount();
                int current = 0;

                do {
                    // Check if cancelled
                    if (callback != null && callback.isCancelled()) {
                        Log.d(TAG, "Loading cancelled at record " + current + " of " + total);
                        break;
                    }

                    BiometricRecord record = createRecordFromCursor(cursor);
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

    public List<BiometricRecord> searchRecords(String keyword, String searchType) {
        List<BiometricRecord> records = new ArrayList<>();
        if (!isOpen() || keyword == null || keyword.isEmpty()) {
            return getAllRecords();
        }

        Cursor cursor = null;
        try {
            String selection = searchType + " LIKE ?";
            String[] selectionArgs = new String[]{"%" + keyword + "%"};

            cursor = database.query(
                    TABLE_NAME,
                    new String[]{"id", "subjectid", "galleryid", "template", "thumbnail"},
                    selection, selectionArgs, null, null, "id ASC"
            );

            if (cursor != null && cursor.moveToFirst()) {
                do {
                    BiometricRecord record = createRecordFromCursor(cursor);
                    records.add(record);
                } while (cursor.moveToNext());
            }

            Log.d(TAG, "Search found " + records.size() + " records for '" + keyword + "' in " + searchType);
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
                database.delete(TABLE_NAME, "id = ?", new String[]{String.valueOf(id)});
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
            int deletedCount = database.delete(TABLE_NAME, null, null);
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
            cursor = database.rawQuery("SELECT COUNT(*) FROM " + TABLE_NAME, null);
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

    private BiometricRecord createRecordFromCursor(Cursor cursor) {
        BiometricRecord record = new BiometricRecord();

        // Try different possible column names for ID
        int idIndex = cursor.getColumnIndex("id");
        if (idIndex < 0) idIndex = cursor.getColumnIndex("ID");
        if (idIndex < 0) idIndex = cursor.getColumnIndex("_id");
        if (idIndex < 0) idIndex = cursor.getColumnIndex("Id");

        // Try different possible column names for subjectid
        int subjectIdIndex = cursor.getColumnIndex("subjectid");
        if (subjectIdIndex < 0) subjectIdIndex = cursor.getColumnIndex("subjectId");
        if (subjectIdIndex < 0) subjectIdIndex = cursor.getColumnIndex("SubjectId");
        if (subjectIdIndex < 0) subjectIdIndex = cursor.getColumnIndex("SUBJECTID");

        // Try different possible column names for galleryid
        int galleryIdIndex = cursor.getColumnIndex("galleryid");
        if (galleryIdIndex < 0) galleryIdIndex = cursor.getColumnIndex("galleryId");
        if (galleryIdIndex < 0) galleryIdIndex = cursor.getColumnIndex("GalleryId");
        if (galleryIdIndex < 0) galleryIdIndex = cursor.getColumnIndex("GALLERYID");

        // Try different possible column names for template
        int templateIndex = cursor.getColumnIndex("template");
        if (templateIndex < 0) templateIndex = cursor.getColumnIndex("Template");
        if (templateIndex < 0) templateIndex = cursor.getColumnIndex("TEMPLATE");

        // Try different possible column names for thumbnail
        int thumbnailIndex = cursor.getColumnIndex("thumbnail");
        if (thumbnailIndex < 0) thumbnailIndex = cursor.getColumnIndex("Thumbnail");
        if (thumbnailIndex < 0) thumbnailIndex = cursor.getColumnIndex("THUMBNAIL");

        if (idIndex >= 0) {
            int id = cursor.getInt(idIndex);
            record.setId(id);
            Log.d(TAG, "Record ID: " + id);
        } else {
            Log.w(TAG, "Column 'id' not found in cursor - available columns: " + java.util.Arrays.toString(cursor.getColumnNames()));
        }

        if (subjectIdIndex >= 0) {
            String subjectId = cursor.getString(subjectIdIndex);
            record.setSubjectId(subjectId);
            Log.d(TAG, "SubjectID: " + subjectId);
        } else {
            Log.w(TAG, "Column 'subjectid' not found in cursor");
        }

        if (galleryIdIndex >= 0) {
            record.setGalleryId(cursor.getString(galleryIdIndex));
        }

        if (templateIndex >= 0) {
            record.setTemplate(cursor.getBlob(templateIndex));
        }

        if (thumbnailIndex >= 0) {
            byte[] thumbnailBytes = cursor.getBlob(thumbnailIndex);
            record.setThumbnail(thumbnailBytes);

            if (thumbnailBytes != null && thumbnailBytes.length > 0) {
                Log.d(TAG, "Thumbnail bytes length: " + thumbnailBytes.length);
                try {
                    Bitmap bitmap = BitmapFactory.decodeByteArray(thumbnailBytes, 0, thumbnailBytes.length);
                    if (bitmap != null) {
                        record.setThumbnailBitmap(bitmap);
                        Log.d(TAG, "Thumbnail bitmap: " + bitmap.getWidth() + "x" + bitmap.getHeight());
                    } else {
                        Log.w(TAG, "Failed to decode thumbnail bitmap for id " + record.getId());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error decoding thumbnail for id " + record.getId(), e);
                }
            } else {
                Log.w(TAG, "No thumbnail data for id " + record.getId());
            }
        } else {
            Log.w(TAG, "Column 'thumbnail' not found in cursor");
        }

        return record;
    }
}
