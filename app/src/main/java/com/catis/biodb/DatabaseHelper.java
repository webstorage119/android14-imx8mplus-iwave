package com.catis.biodb;

import java.util.ArrayList;
import java.util.List;

/**
 * Database helper for biometric records.
 * Now uses GenericDatabaseHelper internally for better modularity.
 */
public class DatabaseHelper {
    private final GenericDatabaseHelper<BiometricRecord> genericHelper;

    public interface ProgressCallback {
        void onProgress(int current, int total);
        boolean isCancelled();
    }

    public DatabaseHelper() {
        this(DatabaseConfig.createBiometricConfig());
    }

    public DatabaseHelper(DatabaseConfig config) {
        this.genericHelper = new GenericDatabaseHelper<>(config, new BiometricRecordMapper());
    }

    public boolean openDatabase(String path) {
        return genericHelper.openDatabase(path);
    }

    public void closeDatabase() {
        genericHelper.closeDatabase();
    }

    public boolean isOpen() {
        return genericHelper.isOpen();
    }

    public String getDatabasePath() {
        return genericHelper.getDatabasePath();
    }

    public List<BiometricRecord> getAllRecords() {
        return getAllRecords(null);
    }

    public List<BiometricRecord> getAllRecords(ProgressCallback callback) {
        // Adapt ProgressCallback to GenericDatabaseHelper.ProgressCallback
        GenericDatabaseHelper.ProgressCallback adaptedCallback = null;
        if (callback != null) {
            adaptedCallback = new GenericDatabaseHelper.ProgressCallback() {
                @Override
                public void onProgress(int current, int total) {
                    callback.onProgress(current, total);
                }

                @Override
                public boolean isCancelled() {
                    return callback.isCancelled();
                }
            };
        }
        return genericHelper.getAllRecords(adaptedCallback);
    }

    public List<BiometricRecord> getRecordsPage(int limit, int offset, ProgressCallback callback) {
        // Adapt ProgressCallback to GenericDatabaseHelper.ProgressCallback
        GenericDatabaseHelper.ProgressCallback adaptedCallback = null;
        if (callback != null) {
            adaptedCallback = new GenericDatabaseHelper.ProgressCallback() {
                @Override
                public void onProgress(int current, int total) {
                    callback.onProgress(current, total);
                }

                @Override
                public boolean isCancelled() {
                    return callback.isCancelled();
                }
            };
        }
        return genericHelper.getRecordsPage(limit, offset, adaptedCallback);
    }

    public byte[] getThumbnailForRecord(int recordId) {
        return genericHelper.getThumbnailForRecord(recordId);
    }

    public List<BiometricRecord> searchRecords(String keyword, String searchType) {
        return genericHelper.searchRecords(keyword, searchType);
    }

    public boolean deleteRecords(List<Integer> ids) {
        return genericHelper.deleteRecords(ids);
    }

    public boolean clearAllRecords() {
        return genericHelper.clearAllRecords();
    }

    public int getRecordCount() {
        return genericHelper.getRecordCount();
    }
}
