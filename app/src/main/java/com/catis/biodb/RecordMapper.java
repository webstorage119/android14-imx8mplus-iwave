package com.catis.biodb;

import android.database.Cursor;

/**
 * Generic interface for mapping database rows to objects.
 * Implement this interface for different data types.
 *
 * @param <T> The type of object to map to
 */
public interface RecordMapper<T> {
    /**
     * Maps a cursor row to an object.
     *
     * @param cursor The database cursor positioned at a row
     * @param config The database configuration
     * @return The mapped object
     */
    T mapRow(Cursor cursor, DatabaseConfig config);

    /**
     * Gets the display name for a record (used in UI).
     *
     * @param record The record
     * @return Display name string
     */
    String getDisplayName(T record);

    /**
     * Gets the ID of a record.
     *
     * @param record The record
     * @return The record ID
     */
    int getId(T record);

    /**
     * Sets the selection state of a record.
     *
     * @param record The record
     * @param selected Whether the record is selected
     */
    void setSelected(T record, boolean selected);

    /**
     * Gets the selection state of a record.
     *
     * @param record The record
     * @return Whether the record is selected
     */
    boolean isSelected(T record);
}
