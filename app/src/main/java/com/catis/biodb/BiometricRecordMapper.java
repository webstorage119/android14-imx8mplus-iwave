package com.catis.biodb;

import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

/**
 * Mapper for biometric database records.
 */
public class BiometricRecordMapper implements RecordMapper<BiometricRecord> {
    private static final String TAG = "BiometricRecordMapper";

    @Override
    public BiometricRecord mapRow(Cursor cursor, DatabaseConfig config) {
        BiometricRecord record = new BiometricRecord();

        // Map ID
        int id = getColumnValue(cursor, config, "id", -1);
        record.setId(id);

        // Map subject ID
        String subjectId = getColumnValue(cursor, config, "subjectid", (String) null);
        record.setSubjectId(subjectId);

        // Map gallery ID
        String galleryId = getColumnValue(cursor, config, "galleryid", (String) null);
        record.setGalleryId(galleryId);

        // Map template
        byte[] template = getColumnValue(cursor, config, "template", (byte[]) null);
        record.setTemplate(template);

        // Map thumbnail
        byte[] thumbnail = getColumnValue(cursor, config, "thumbnail", (byte[]) null);
        record.setThumbnail(thumbnail);

        // Decode thumbnail bitmap
        if (thumbnail != null && thumbnail.length > 0) {
            try {
                Bitmap bitmap = BitmapFactory.decodeByteArray(thumbnail, 0, thumbnail.length);
                if (bitmap != null) {
                    record.setThumbnailBitmap(bitmap);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error decoding thumbnail for id " + id, e);
            }
        }

        return record;
    }

    @Override
    public String getDisplayName(BiometricRecord record) {
        return record.getSubjectId() != null ? record.getSubjectId() : String.valueOf(record.getId());
    }

    @Override
    public int getId(BiometricRecord record) {
        return record.getId();
    }

    @Override
    public void setSelected(BiometricRecord record, boolean selected) {
        record.setSelected(selected);
    }

    @Override
    public boolean isSelected(BiometricRecord record) {
        return record.isSelected();
    }

    // Helper methods to get column values with fallback to aliases
    private int getColumnValue(Cursor cursor, DatabaseConfig config, String key, int defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        if (index >= 0) {
            return cursor.getInt(index);
        }
        return defaultValue;
    }

    private String getColumnValue(Cursor cursor, DatabaseConfig config, String key, String defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        if (index >= 0) {
            return cursor.getString(index);
        }
        return defaultValue;
    }

    private byte[] getColumnValue(Cursor cursor, DatabaseConfig config, String key, byte[] defaultValue) {
        int index = findColumnIndex(cursor, config, key);
        if (index >= 0) {
            return cursor.getBlob(index);
        }
        return defaultValue;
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
