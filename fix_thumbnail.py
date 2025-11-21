import re

# Read the file
with open('app/src/main/java/com/catis/biodb/GenericDatabaseHelper.java', 'r') as f:
    content = f.read()

# Find and replace the specific section
old_pattern = r'String thumbnailColumn = config\.getColumn\("thumbnail"\).*?Log\.d\(TAG, "Cursor found record, thumbnail column index: " \+ thumbnailIndex\);'

new_code = '''cursor = database.query(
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
                }'''

content = re.sub(old_pattern, new_code, content, flags=re.DOTALL)

# Write back
with open('app/src/main/java/com/catis/biodb/GenericDatabaseHelper.java', 'w') as f:
    f.write(content)

print('Fixed!')
