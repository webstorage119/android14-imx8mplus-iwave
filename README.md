# BioDB - Biometric Database Viewer

Android application for viewing and managing SQLite biometric databases.

## Features

- **Open Database**: Select and open SQLite database files (.db) from storage
- **Close Database**: Close the currently opened database
- **Clear Database**: Delete all records from the database (with confirmation)
- **Delete Selected**: Delete specific records selected via checkboxes (with confirmation)
- **Search**: Search records by ID or SubjectID with keyword filtering
- **List View**: Display up to 50,000 records efficiently using RecyclerView

## Database Schema

The app expects a SQLite database with the following schema:

```sql
CREATE TABLE subjects (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    template BLOB,
    subjectid TEXT,
    galleryid TEXT,
    thumbnail BLOB
);
```

## UI Layout

### Row 1 - Action Buttons (Horizontal)
- **Open** - Opens file picker to select database file
- **Close** - Closes current database
- **Clear** - Clears all records (with confirmation)
- **Delete** - Deletes selected records (with confirmation)

### Row 2 - Search (Horizontal)
- **Keyword Input** - EditText for entering search keyword
- **Search Type** - ComboBox (ID / SubjectID)
- **Search Button** - Execute search

### List View (RecyclerView)
- **Column 1**: Checkbox (for selection)
- **Column 2**: ID (INTEGER)
- **Column 3**: Thumbnail (BLOB decoded as image)
- **Column 4**: SubjectID (TEXT)

## Technical Details

- **Package**: com.catis.biodb
- **Min SDK**: 21 (Android 5.0 Lollipop)
- **Target SDK**: 26 (Android 8.0 Oreo)
- **Language**: Java
- **Architecture**: SQLite database viewer with RecyclerView adapter
- **Performance**: Optimized for 50,000+ records

## Building the Project

### Prerequisites
- Android Studio (latest version)
- JDK 8 or higher
- Android SDK 26

### Build Steps

1. Open Android Studio
2. Select "Open an Existing Project"
3. Navigate to `C:\my\work\biodb`
4. Wait for Gradle sync to complete
5. Build > Make Project
6. Run > Run 'app'

### Command Line Build

```bash
cd C:\my\work\biodb
gradlew.bat assembleDebug
```

Output APK: `app\build\outputs\apk\debug\app-debug.apk`

## Permissions Required

- `READ_EXTERNAL_STORAGE` - To access database files
- `WRITE_EXTERNAL_STORAGE` - To modify database files

## Usage

1. **Launch App** - Opens with all buttons except "Open" disabled
2. **Tap "Open"** - File picker appears, select a .db file
3. **Database Loaded** - All records displayed in list view
4. **Search** - Enter keyword, select ID or SubjectID, tap Search
5. **Select Records** - Check checkboxes for records to delete
6. **Delete** - Tap Delete button, confirm deletion
7. **Clear** - Tap Clear button to remove all records (with confirmation)
8. **Close** - Tap Close to close database and clear list

## Notes

- After clearing database, list view automatically refreshes to empty state
- Thumbnail images are stored as BLOB and decoded to Bitmap for display
- If thumbnail is missing or invalid, a placeholder icon is shown
- Search with empty keyword shows all records
- All delete operations require confirmation dialog

## Future Migration

This project is designed to be converted to an Android Archive (AAR) library for integration into other applications.

## License

Internal use only - CATIS
