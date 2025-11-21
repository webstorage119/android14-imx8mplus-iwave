package com.catis.biodb;

import android.Manifest;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_CODE_OPEN_FILE = 1001;
    private static final int REQUEST_CODE_PERMISSION = 1002;

    private Button btnOpen, btnClose, btnClear, btnDelete, btnSearch, btnFirst, btnPrev, btnNext, btnLast;
    private EditText editKeyword;
    private Spinner spinnerSearchType;
    private RecyclerView recyclerView;
    private android.widget.LinearLayout rootLayout;

    private DatabaseHelper databaseHelper;
    private BiometricAdapter adapter;
    private ProgressDialog progressDialog;
    private Handler mainHandler;
    private volatile boolean cancelLoading = false;
    private long progressStartTime = 0;

    private Uri currentDatabaseUri = null;
    private boolean isDatabaseWritable = false;
    private String currentDatabasePath = null;
    private boolean hasUnsavedChanges = false;
    private static final int PAGE_SIZE = 5000; // Load 5000 records at a time
    private int currentOffset = 0;
    private int totalRecords = 0;
    private boolean isLoadingMore = false;
    // Callback interface for file copy progress
    private interface CopyProgressCallback {
        void onProgress(long bytesWritten, long totalBytes);
        boolean isCancelled();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        databaseHelper = new DatabaseHelper();
        mainHandler = new Handler(Looper.getMainLooper());

        initViews();
        setupRecyclerView();
        setupSpinner();
        setupButtons();

        checkPermissions();
    }

    private void initViews() {
        rootLayout = findViewById(R.id.rootLayout);
        btnOpen = findViewById(R.id.btnOpen);
        btnClose = findViewById(R.id.btnClose);
        btnClear = findViewById(R.id.btnClear);
        btnDelete = findViewById(R.id.btnDelete);
        btnSearch = findViewById(R.id.btnSearch);
        btnFirst = findViewById(R.id.btnFirst);
        btnPrev = findViewById(R.id.btnPrev);
        btnNext = findViewById(R.id.btnNext);
        btnLast = findViewById(R.id.btnLast);
        editKeyword = findViewById(R.id.editKeyword);
        
        // Press Enter to search and hide keyboard
        editKeyword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                (event != null && event.getAction() == android.view.KeyEvent.ACTION_DOWN &&
                 event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER)) {
                // Hide keyboard
                android.view.inputmethod.InputMethodManager imm = 
                    (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(editKeyword.getWindowToken(), 0);
                }
                // Trigger search
                searchRecords();
                return true;
            }
            return false;
        });
        spinnerSearchType = findViewById(R.id.spinnerSearchType);
        recyclerView = findViewById(R.id.recyclerView);
        
        // Hide keyboard when touching outside EditText
        rootLayout.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                android.view.View focusedView = getCurrentFocus();
                if (focusedView instanceof EditText) {
                    android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                    if (imm != null) {
                        imm.hideSoftInputFromWindow(focusedView.getWindowToken(), 0);
                    }
                    focusedView.clearFocus();
                }
            }
            return false;
        });
    }

    private void setupRecyclerView() {
        adapter = new BiometricAdapter(databaseHelper);
        final LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(adapter);
        
        // Add scroll listener for pagination
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                super.onScrolled(recyclerView, dx, dy);
                
                // Check if we're scrolling down
                if (dy > 0) {
                    int visibleItemCount = layoutManager.getChildCount();
                    int totalItemCount = layoutManager.getItemCount();
                    int firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition();
                    
                    // Load more when we're within 10 items of the end
                    if (!isLoadingMore && currentOffset < totalRecords) {
                        if ((visibleItemCount + firstVisibleItemPosition) >= totalItemCount - 10) {
                            loadMoreRecords();
                        }
                    }
                }
            }
        });
    }

    private void setupSpinner() {
        ArrayAdapter<CharSequence> spinnerAdapter = ArrayAdapter.createFromResource(
                this,
                R.array.search_types,
                android.R.layout.simple_spinner_item
        );
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSearchType.setAdapter(spinnerAdapter);
    }

    private void setupButtons() {
        btnOpen.setOnClickListener(v -> openDatabaseFile());
        btnClose.setOnClickListener(v -> closeDatabase());
        btnClear.setOnClickListener(v -> clearDatabase());
        btnDelete.setOnClickListener(v -> deleteSelected());
        btnSearch.setOnClickListener(v -> {
            // Hide keyboard
            android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(editKeyword.getWindowToken(), 0);
            }
            // Trigger search
            searchRecords();
        });
        btnFirst.setOnClickListener(v -> scrollToFirst());
        btnPrev.setOnClickListener(v -> scrollToPrev());
        btnNext.setOnClickListener(v -> scrollToNext());
        btnLast.setOnClickListener(v -> scrollToLast());

        updateButtonStates();
    }

    private void checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        REQUEST_CODE_PERMISSION);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Permission granted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Permission denied. Cannot open database files.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openDatabaseFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        try {
            startActivityForResult(Intent.createChooser(intent, "Select Database File"), REQUEST_CODE_OPEN_FILE);
        } catch (android.content.ActivityNotFoundException ex) {
            Toast.makeText(this, "Please install a File Manager.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_CODE_OPEN_FILE && resultCode == RESULT_OK) {
            if (data != null && data.getData() != null) {
                Uri uri = data.getData();

                // Take persistable permission
                final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                try {
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);
                } catch (SecurityException e) {
                    android.util.Log.w("MainActivity", "Could not take persistable permission", e);
                }

                loadDatabaseInBackground(uri);
            }
        }
    }

    private void loadDatabaseInBackground(Uri uri) {
        cancelLoading = false;
        progressStartTime = System.currentTimeMillis();
        currentDatabaseUri = uri;

        // Check if URI is writable
        checkDatabaseWritable(uri);

        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Loading Database");
        progressDialog.setMessage("Copying file...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setCancelable(true);
        progressDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            cancelLoading = true;
            progressDialog.dismiss();
            Toast.makeText(this, "Loading cancelled", Toast.LENGTH_SHORT).show();
        });
        progressDialog.show();

        new Thread(() -> {
            try {
                // Step 1: Get file size for progress tracking
                long totalSize = 0;
                try {
                    android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null);
                    if (cursor != null && cursor.moveToFirst()) {
                        int sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE);
                        if (sizeIndex >= 0) {
                            totalSize = cursor.getLong(sizeIndex);
                        }
                        cursor.close();
                    }
                } catch (Exception e) {
                    android.util.Log.w("MainActivity", "Could not get file size", e);
                }

                final long fileSizeForProgress = totalSize;
                android.util.Log.d("MainActivity", "File size: " + formatFileSize(fileSizeForProgress));

                // Step 2: Copy database file with progress
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        if (fileSizeForProgress > 0) {
                            progressDialog.setMessage("Copying database file... 0 B / " + formatFileSize(fileSizeForProgress));
                        } else {
                            progressDialog.setMessage("Copying database file...");
                        }
                        progressDialog.setProgress(0);
                    }
                });

                String path = copyDatabaseFromUri(uri, fileSizeForProgress, new CopyProgressCallback() {
                    @Override
                    public void onProgress(long bytesWritten, long totalBytes) {
                        int progress = totalBytes > 0 ? (int) ((bytesWritten * 100) / totalBytes) : 0;
                        mainHandler.post(() -> {
                            if (progressDialog != null && progressDialog.isShowing()) {
                                progressDialog.setProgress(progress);
                                if (totalBytes > 0) {
                                    progressDialog.setMessage("Copying database file... " +
                                        formatFileSize(bytesWritten) + " / " + formatFileSize(totalBytes));
                                } else {
                                    progressDialog.setMessage("Copying database file... " + formatFileSize(bytesWritten));
                                }
                            }
                        });
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelLoading;
                    }
                });
                currentDatabasePath = path;

                if (cancelLoading) return;

                if (path == null) {
                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.dismiss();
                        }
                        Toast.makeText(this, "Cannot access file", Toast.LENGTH_SHORT).show();
                    });
                    return;
                }

                // Step 3: Open database
                if (cancelLoading) return;

                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.setMessage("Opening database...");
                    }
                });

                if (!databaseHelper.openDatabase(path)) {
                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.dismiss();
                        }
                        Toast.makeText(this, "Failed to open database", Toast.LENGTH_SHORT).show();
                    });
                    return;
                }

                // Step 4: Get total record count
                if (cancelLoading) {
                    databaseHelper.closeDatabase();
                    return;
                }

                totalRecords = databaseHelper.getRecordCount();
                currentOffset = 0;
                
                android.util.Log.d("MainActivity", "Total records in database: " + totalRecords);

                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        String elapsed = formatElapsedTime(progressStartTime);
                        progressDialog.setMessage("Loading first " + Math.min(PAGE_SIZE, totalRecords) + " records... (" + elapsed + ")");
                    }
                });

                // Step 5: Load first page of records
                List<BiometricRecord> records = databaseHelper.getRecordsPage(PAGE_SIZE, currentOffset, new DatabaseHelper.ProgressCallback() {
                    @Override
                    public void onProgress(int current, int total) {
                        int progress = (int) ((current * 100.0) / Math.min(PAGE_SIZE, totalRecords));
                        String elapsed = formatElapsedTime(progressStartTime);
                        mainHandler.post(() -> {
                            if (progressDialog != null && progressDialog.isShowing()) {
                                progressDialog.setProgress(progress);
                                progressDialog.setMessage("Loading records... " + current + " / " + Math.min(PAGE_SIZE, totalRecords) + " (" + elapsed + ")");
                            }
                        });
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelLoading;
                    }
                });

                if (cancelLoading) {
                    return;
                }

                currentOffset = records.size();

                // Step 6: Update UI
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    adapter.setRecords(records);
                    hasUnsavedChanges = false; // Reset on new database load
                    updateButtonStates();
                    updateRowCount();
                    
                    String message;
                    if (totalRecords > PAGE_SIZE) {
                        message = "Loaded " + records.size() + " of " + totalRecords + " records (scroll to load more)";
                    } else {
                        message = "Loaded " + records.size() + " records";
                    }
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                });

            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Error loading database", e);
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    if (!cancelLoading) {
                        Toast.makeText(this, "Error loading database: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private String copyDatabaseFromUri(Uri uri, long totalBytes, CopyProgressCallback callback) {
        try {
            java.io.InputStream inputStream = getContentResolver().openInputStream(uri);
            if (inputStream == null) {
                return null;
            }

            // Copy to app's files directory
            java.io.File outputFile = new java.io.File(getFilesDir(), "temp_database.db");
            java.io.FileOutputStream outputStream = new java.io.FileOutputStream(outputFile);

            byte[] buffer = new byte[8192]; // Larger buffer for better performance
            int bytesRead;
            long bytesWritten = 0;
            long lastUpdateTime = 0;

            while ((bytesRead = inputStream.read(buffer)) != -1) {
                if (callback != null && callback.isCancelled()) {
                    outputStream.close();
                    inputStream.close();
                    outputFile.delete();
                    return null;
                }

                outputStream.write(buffer, 0, bytesRead);
                bytesWritten += bytesRead;

                // Update progress (throttled to every 50ms)
                if (callback != null) {
                    long currentTime = System.currentTimeMillis();
                    if (lastUpdateTime == 0 || currentTime - lastUpdateTime >= 50) {
                        lastUpdateTime = currentTime;
                        callback.onProgress(bytesWritten, totalBytes);
                    }
                }
            }

            // Final progress update
            if (callback != null && totalBytes > 0) {
                callback.onProgress(totalBytes, totalBytes);
            }

            outputStream.close();
            inputStream.close();

            return outputFile.getAbsolutePath();
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "Error copying database: " + e.getMessage(), e);
            return null;
        }
    }

    private void closeDatabase() {
        if (!databaseHelper.isOpen()) {
            return;
        }

        // Only save if there are actual unsaved changes
        if (hasUnsavedChanges && isDatabaseWritable && currentDatabaseUri != null && currentDatabasePath != null) {
            saveAndCloseDatabase();
        } else {
            // No changes or read-only - just close
            databaseHelper.closeDatabase();
            adapter.clearRecords();
            updateButtonStates();
            updateRowCount();
            hasUnsavedChanges = false;
            Toast.makeText(this, "Database closed", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveAndCloseDatabase() {
        new Thread(() -> {
            long saveStartTime = System.currentTimeMillis();
            final ProgressDialog[] saveDialogHolder = new ProgressDialog[1];

            try {
                // Close the database temporarily to ensure all changes are flushed
                databaseHelper.closeDatabase();

                // Get file size for progress tracking
                java.io.File tempFile = new java.io.File(currentDatabasePath);
                final long totalSize = tempFile.length();
                final long[] bytesWritten = {0};
                final long[] lastUpdateTime = {0}; // Start at 0 to allow immediate updates

                android.util.Log.d("MainActivity", "Starting save, file size: " + formatFileSize(totalSize));

                // Show dialog after 200ms (reduced from 1 second for faster visibility)
                mainHandler.postDelayed(() -> {
                    if (saveDialogHolder[0] == null) { // Only show if still saving
                        saveDialogHolder[0] = new ProgressDialog(MainActivity.this);
                        saveDialogHolder[0].setTitle("Saving Changes");
                        saveDialogHolder[0].setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
                        saveDialogHolder[0].setMax(100);
                        saveDialogHolder[0].setCancelable(false);

                        // Show current progress immediately when dialog appears
                        int currentProgress = (int) ((bytesWritten[0] * 100) / totalSize);
                        android.util.Log.d("MainActivity", "Dialog shown, initial progress: " + currentProgress + "%, bytes: " + bytesWritten[0]);

                        saveDialogHolder[0].setProgress(currentProgress);
                        saveDialogHolder[0].setMessage("Saving changes... " +
                            formatFileSize(bytesWritten[0]) + " / " + formatFileSize(totalSize));

                        saveDialogHolder[0].show();
                    }
                }, 200); // Reduced from 1000ms to 200ms

                // Copy temp database back to original URI
                java.io.FileInputStream inputStream = new java.io.FileInputStream(currentDatabasePath);
                java.io.OutputStream outputStream = getContentResolver().openOutputStream(currentDatabaseUri);

                if (outputStream == null) {
                    throw new Exception("Cannot write to database file");
                }

                byte[] buffer = new byte[8192]; // Larger buffer for better performance
                int bytesRead;
                int updateCount = 0;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    bytesWritten[0] += bytesRead;

                    // Update progress (throttled to every 50ms for smoother updates)
                    long currentTime = System.currentTimeMillis();
                    long timeSinceLastUpdate = currentTime - lastUpdateTime[0];

                    if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing() &&
                        (lastUpdateTime[0] == 0 || timeSinceLastUpdate >= 50)) {

                        lastUpdateTime[0] = currentTime;
                        final int progress = (int) ((bytesWritten[0] * 100) / totalSize);
                        final String progressText = formatFileSize(bytesWritten[0]) + " / " + formatFileSize(totalSize);
                        updateCount++;

                        if (updateCount <= 5 || updateCount % 10 == 0) {
                            android.util.Log.d("MainActivity", "Update #" + updateCount + ": " + progress + "%, " + progressText);
                        }

                        mainHandler.post(() -> {
                            if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing()) {
                                saveDialogHolder[0].setProgress(progress);
                                saveDialogHolder[0].setMessage("Saving changes... " + progressText);
                            }
                        });
                    }
                }

                outputStream.flush();
                outputStream.close();
                inputStream.close();

                // Final progress update to show 100%
                if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing()) {
                    final String finalProgressText = formatFileSize(totalSize) + " / " + formatFileSize(totalSize);
                    mainHandler.post(() -> {
                        if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing()) {
                            saveDialogHolder[0].setProgress(100);
                            saveDialogHolder[0].setMessage("Saving changes... " + finalProgressText);
                        }
                    });
                }

                long saveTime = System.currentTimeMillis() - saveStartTime;

                // Dismiss dialog and close
                mainHandler.post(() -> {
                    if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing()) {
                        saveDialogHolder[0].dismiss();
                    }

                    // Database already closed, just update UI
                    adapter.clearRecords();
                    updateButtonStates();
                    updateRowCount();
                    hasUnsavedChanges = false;
                    Toast.makeText(this, "Database saved and closed", Toast.LENGTH_SHORT).show();
                });

                android.util.Log.d("MainActivity", "Database saved and closed in " + saveTime + "ms");

            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Error saving database", e);

                // Show error dialog
                mainHandler.post(() -> {
                    // Dismiss save dialog if showing
                    if (saveDialogHolder[0] != null && saveDialogHolder[0].isShowing()) {
                        saveDialogHolder[0].dismiss();
                    }

                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Save Error")
                            .setMessage("Failed to save changes: " + e.getMessage() + "\n\nDatabase will be closed without saving.")
                            .setPositiveButton("OK", (dialog, which) -> {
                                // Close without saving
                                adapter.clearRecords();
                                updateButtonStates();
                                updateRowCount();
                                Toast.makeText(MainActivity.this, "Database closed (not saved)", Toast.LENGTH_SHORT).show();
                            })
                            .setCancelable(false)
                            .show();
                });
            }
        }).start();
    }

    private void clearDatabase() {
        if (!databaseHelper.isOpen()) {
            Toast.makeText(this, "No database opened", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Clear Database")
                .setMessage("Are you sure you want to delete all records?")
                .setPositiveButton("Yes", (dialog, which) -> clearDatabaseInBackground())
                .setNegativeButton("No", null)
                .show();
    }

    private void clearDatabaseInBackground() {
        cancelLoading = false;
        progressStartTime = System.currentTimeMillis();

        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Clearing Database");
        progressDialog.setMessage("Deleting all records...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setProgress(0);
        progressDialog.setCancelable(true);
        progressDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            cancelLoading = true;
            progressDialog.dismiss();
            Toast.makeText(this, "Clear cancelled", Toast.LENGTH_SHORT).show();
        });
        progressDialog.show();

        new Thread(() -> {
            try {
                // Update progress message with elapsed time
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!cancelLoading && progressDialog != null && progressDialog.isShowing()) {
                            String elapsed = formatElapsedTime(progressStartTime);
                            progressDialog.setMessage("Deleting all records... (" + elapsed + ")");
                            progressDialog.setProgress(50);
                            mainHandler.postDelayed(this, 1000);
                        }
                    }
                }, 1000);

                if (databaseHelper.clearAllRecords()) {
                    if (cancelLoading) return;

                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.dismiss();
                        }
                        adapter.clearRecords();
                        updateRowCount();
                        hasUnsavedChanges = true; // Mark changes for save
                        Toast.makeText(this, "All records cleared", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.dismiss();
                        }
                        Toast.makeText(this, "Failed to clear records", Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    if (!cancelLoading) {
                        Toast.makeText(this, "Error clearing records: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void deleteSelected() {
        if (!databaseHelper.isOpen()) {
            Toast.makeText(this, "No database opened", Toast.LENGTH_SHORT).show();
            return;
        }

        List<BiometricRecord> selectedRecords = adapter.getSelectedRecords();
        if (selectedRecords.isEmpty()) {
            Toast.makeText(this, "No records selected", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Delete Records")
                .setMessage("Delete " + selectedRecords.size() + " selected record(s)?")
                .setPositiveButton("Yes", (dialog, which) -> deleteSelectedInBackground(selectedRecords))
                .setNegativeButton("No", null)
                .show();
    }

    private void deleteSelectedInBackground(List<BiometricRecord> selectedRecords) {
        cancelLoading = false;
        progressStartTime = System.currentTimeMillis();

        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Deleting Records");
        progressDialog.setMessage("Deleting " + selectedRecords.size() + " record(s)...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setProgress(0);
        progressDialog.setCancelable(true);
        progressDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            cancelLoading = true;
            progressDialog.dismiss();
            Toast.makeText(this, "Delete cancelled", Toast.LENGTH_SHORT).show();
        });
        progressDialog.show();

        new Thread(() -> {
            try {
                // Update progress message with elapsed time
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!cancelLoading && progressDialog != null && progressDialog.isShowing()) {
                            String elapsed = formatElapsedTime(progressStartTime);
                            progressDialog.setMessage("Deleting " + selectedRecords.size() + " record(s)... (" + elapsed + ")");
                            progressDialog.setProgress(50);
                            mainHandler.postDelayed(this, 1000);
                        }
                    }
                }, 1000);

                List<Integer> ids = new ArrayList<>();
                for (BiometricRecord record : selectedRecords) {
                    ids.add(record.getId());
                }

                if (cancelLoading) return;

                if (databaseHelper.deleteRecords(ids)) {
                    if (cancelLoading) return;

                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.setProgress(100);
                            progressDialog.dismiss();
                        }
                        // Just remove the deleted records from the list - no need to reload!
                        adapter.removeRecords(selectedRecords);
                        updateRowCount();
                        hasUnsavedChanges = true; // Mark changes for save
                        Toast.makeText(this, selectedRecords.size() + " record(s) deleted", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            progressDialog.dismiss();
                        }
                        Toast.makeText(this, "Failed to delete records", Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    if (!cancelLoading) {
                        Toast.makeText(this, "Error deleting records: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void searchRecords() {
        if (!databaseHelper.isOpen()) {
            Toast.makeText(this, "No database opened", Toast.LENGTH_SHORT).show();
            return;
        }

        String keyword = editKeyword.getText().toString().trim();
        String searchType = spinnerSearchType.getSelectedItem().toString().toLowerCase();

        cancelLoading = false;
        progressStartTime = System.currentTimeMillis();

        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Searching");
        progressDialog.setMessage("Searching records...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setCancelable(true);
        progressDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            cancelLoading = true;
            progressDialog.dismiss();
            Toast.makeText(this, "Search cancelled", Toast.LENGTH_SHORT).show();
        });
        progressDialog.show();

        new Thread(() -> {
            try {
                List<BiometricRecord> results;
                if (keyword.isEmpty()) {
                    results = databaseHelper.getAllRecords(new DatabaseHelper.ProgressCallback() {
                        @Override
                        public void onProgress(int current, int total) {
                            int progress = (int) ((current * 100.0) / total);
                            String elapsed = formatElapsedTime(progressStartTime);
                            mainHandler.post(() -> {
                                if (progressDialog != null && progressDialog.isShowing()) {
                                    progressDialog.setProgress(progress);
                                    progressDialog.setMessage("Loading records... " + current + " / " + total + " (" + elapsed + ")");
                                }
                            });
                        }

                        @Override
                        public boolean isCancelled() {
                            return cancelLoading;
                        }
                    });
                } else {
                    mainHandler.post(() -> {
                        if (progressDialog != null && progressDialog.isShowing()) {
                            String elapsed = formatElapsedTime(progressStartTime);
                            progressDialog.setMessage("Searching... (" + elapsed + ")");
                        }
                    });
                    results = databaseHelper.searchRecords(keyword, searchType);
                }

                if (cancelLoading) return;

                List<BiometricRecord> finalResults = results;
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    adapter.setRecords(finalResults);
                    updateButtonStates();
                    updateRowCount();
                    Toast.makeText(this, "Found " + finalResults.size() + " record(s)", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    if (!cancelLoading) {
                        Toast.makeText(this, "Error searching: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void loadAllRecordsInBackground() {
        cancelLoading = false;
        progressStartTime = System.currentTimeMillis();

        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Loading Records");
        progressDialog.setMessage("Loading records...");
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setMax(100);
        progressDialog.setCancelable(true);
        progressDialog.setButton(ProgressDialog.BUTTON_NEGATIVE, "Cancel", (dialog, which) -> {
            cancelLoading = true;
            progressDialog.dismiss();
            Toast.makeText(this, "Loading cancelled", Toast.LENGTH_SHORT).show();
        });
        progressDialog.show();

        new Thread(() -> {
            try {
                List<BiometricRecord> records = databaseHelper.getAllRecords(new DatabaseHelper.ProgressCallback() {
                    @Override
                    public void onProgress(int current, int total) {
                        int progress = (int) ((current * 100.0) / total);
                        String elapsed = formatElapsedTime(progressStartTime);
                        mainHandler.post(() -> {
                            if (progressDialog != null && progressDialog.isShowing()) {
                                progressDialog.setProgress(progress);
                                progressDialog.setMessage("Loading records... " + current + " / " + total + " (" + elapsed + ")");
                            }
                        });
                    }

                    @Override
                    public boolean isCancelled() {
                        return cancelLoading;
                    }
                });

                if (cancelLoading) return;

                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    adapter.setRecords(records);
                    updateButtonStates();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing()) {
                        progressDialog.dismiss();
                    }
                    if (!cancelLoading) {
                        Toast.makeText(this, "Error loading records: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void updateButtonStates() {
        boolean isOpen = databaseHelper.isOpen();
        boolean hasRecords = isOpen && adapter.getItemCount() > 0;

        btnClose.setEnabled(isOpen);
        btnClear.setEnabled(isOpen && isDatabaseWritable);
        btnDelete.setEnabled(isOpen && isDatabaseWritable);
        btnSearch.setEnabled(isOpen);

        // Navigation buttons - always enabled when there are records
        btnFirst.setEnabled(hasRecords);
        btnPrev.setEnabled(hasRecords);
        btnNext.setEnabled(hasRecords);
        btnLast.setEnabled(hasRecords);
    }

    private void updateRowCount() {
        if (databaseHelper.isOpen()) {
            String mode = isDatabaseWritable ? "" : " (Read-only)";
            String title;
            
            if (totalRecords > 0 && currentOffset < totalRecords) {
                // Show loaded vs total when pagination is active
                title = "BioDB - " + adapter.getItemCount() + " / " + totalRecords + " records" + mode;
            } else if (totalRecords > 0) {
                // All records loaded
                title = "BioDB - " + totalRecords + " records" + mode;
            } else {
                // Fallback to adapter count (for search results, etc.)
                title = "BioDB - " + adapter.getItemCount() + " records" + mode;
            }
            
            setTitle(title);
        } else {
            setTitle("BioDB");
        }
    }

    private String formatElapsedTime(long startTime) {
        long elapsed = (System.currentTimeMillis() - startTime) / 1000;
        long minutes = elapsed / 60;
        long seconds = elapsed % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        } else if (bytes < 1024 * 1024 * 1024) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024));
        } else {
            return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
        }
    }

    private void checkDatabaseWritable(Uri uri) {
        isDatabaseWritable = false;
        try {
            android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "rw");
            if (pfd != null) {
                isDatabaseWritable = true;
                pfd.close();
                android.util.Log.d("MainActivity", "Database is writable");
            }
        } catch (Exception e) {
            isDatabaseWritable = false;
            android.util.Log.d("MainActivity", "Database is read-only: " + e.getMessage());
        }
    }

    private void scrollToFirst() {
        if (adapter.getItemCount() > 0) {
            recyclerView.scrollToPosition(0);
        }
    }

    private void scrollToPrev() {
        LinearLayoutManager layoutManager = (LinearLayoutManager) recyclerView.getLayoutManager();
        if (layoutManager != null) {
            int firstVisible = layoutManager.findFirstVisibleItemPosition();
            int lastVisible = layoutManager.findLastVisibleItemPosition();
            int visibleCount = lastVisible - firstVisible + 1;

            // Scroll up by the number of visible items
            int targetPosition = Math.max(0, firstVisible - visibleCount);
            recyclerView.scrollToPosition(targetPosition);
        }
    }

    private void scrollToNext() {
        LinearLayoutManager layoutManager = (LinearLayoutManager) recyclerView.getLayoutManager();
        if (layoutManager != null) {
            int firstVisible = layoutManager.findFirstVisibleItemPosition();
            int lastVisible = layoutManager.findLastVisibleItemPosition();
            int visibleCount = lastVisible - firstVisible + 1;

            // Scroll down by the number of visible items
            int targetPosition = Math.min(adapter.getItemCount() - 1, lastVisible + 1);
            recyclerView.scrollToPosition(targetPosition);
        }
    }

    private void scrollToLast() {
        if (adapter.getItemCount() > 0) {
            recyclerView.scrollToPosition(adapter.getItemCount() - 1);
        }
    }

    private void loadMoreRecords() {
        if (isLoadingMore || currentOffset >= totalRecords || !databaseHelper.isOpen()) {
            return;
        }

        isLoadingMore = true;
        android.util.Log.d("MainActivity", "Loading more records from offset: " + currentOffset);

        new Thread(() -> {
            try {
                List<BiometricRecord> newRecords = databaseHelper.getRecordsPage(PAGE_SIZE, currentOffset, null);

                if (!newRecords.isEmpty()) {
                    final int loadedCount = newRecords.size();
                    currentOffset += loadedCount;

                    mainHandler.post(() -> {
                        adapter.addRecords(newRecords);
                        isLoadingMore = false;
                        updateRowCount();
                        
                        android.util.Log.d("MainActivity", "Loaded " + loadedCount + " more records. Total loaded: " + currentOffset + " / " + totalRecords);
                        
                        if (currentOffset < totalRecords) {
                            Toast.makeText(this, "Loaded " + loadedCount + " more records (" + currentOffset + " / " + totalRecords + ")", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "All " + totalRecords + " records loaded", Toast.LENGTH_SHORT).show();
                        }
                    });
                } else {
                    isLoadingMore = false;
                }
            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Error loading more records", e);
                mainHandler.post(() -> {
                    isLoadingMore = false;
                    Toast.makeText(this, "Error loading more records: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Auto-save when app goes to background
        saveDatabaseChangesSync();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (progressDialog != null && progressDialog.isShowing()) {
            progressDialog.dismiss();
        }
        // Save before destroying
        saveDatabaseChangesSync();
        if (databaseHelper != null) {
            databaseHelper.closeDatabase();
        }
    }

    private void saveDatabaseChangesSync() {
        if (!hasUnsavedChanges) {
            return; // No changes to save
        }

        if (currentDatabaseUri == null || currentDatabasePath == null || !isDatabaseWritable) {
            return;
        }

        if (!databaseHelper.isOpen()) {
            return;
        }

        try {
            android.util.Log.d("MainActivity", "Auto-saving database changes...");

            // Close the database to ensure all changes are flushed
            databaseHelper.closeDatabase();

            // Copy temp database back to original URI
            java.io.FileInputStream inputStream = new java.io.FileInputStream(currentDatabasePath);
            java.io.OutputStream outputStream = getContentResolver().openOutputStream(currentDatabaseUri);

            if (outputStream == null) {
                android.util.Log.e("MainActivity", "Cannot write to database file");
                return;
            }

            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }

            outputStream.flush();
            outputStream.close();
            inputStream.close();

            hasUnsavedChanges = false; // Clear flag after successful save
            android.util.Log.d("MainActivity", "Database auto-saved successfully");

            // Reopen the database if we're in onPause (not onDestroy)
            // We can check if activity is finishing to decide
            if (!isFinishing()) {
                databaseHelper.openDatabase(currentDatabasePath);
            }

        } catch (Exception e) {
            android.util.Log.e("MainActivity", "Error auto-saving database", e);
        }
    }
}
