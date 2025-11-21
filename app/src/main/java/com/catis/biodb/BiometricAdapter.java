package com.catis.biodb;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class BiometricAdapter extends RecyclerView.Adapter<BiometricAdapter.ViewHolder> {

    private List<BiometricRecord> records;
    private DatabaseHelper databaseHelper;
    
    // LRU cache for bitmaps: 50MB max
    private LruCache<Integer, Bitmap> bitmapCache;

    public BiometricAdapter(DatabaseHelper databaseHelper) {
        this.records = new ArrayList<>();
        this.databaseHelper = databaseHelper;
        
        // Get max available memory in KB
        final int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024);
        // Use 1/8th of available memory or 50MB, whichever is smaller
        final int cacheSize = Math.min(maxMemory / 8, 50 * 1024);
        
        bitmapCache = new LruCache<Integer, Bitmap>(cacheSize) {
            @Override
            protected int sizeOf(Integer key, Bitmap bitmap) {
                // Size in KB
                return bitmap.getByteCount() / 1024;
            }
        };
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_biometric, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BiometricRecord record = records.get(position);

        holder.checkBox.setOnCheckedChangeListener(null);
        holder.checkBox.setChecked(record.isSelected());

        holder.textId.setText(String.valueOf(record.getId()));
        holder.textSubjectId.setText(record.getSubjectId() != null ? record.getSubjectId() : "");

        // Check cache first
        Bitmap cachedBitmap = bitmapCache.get(record.getId());
        if (cachedBitmap != null) {
            holder.imageThumbnail.setImageBitmap(cachedBitmap);
            holder.imageThumbnail.setVisibility(View.VISIBLE);
        } else {
            // Load thumbnail on-demand in background
            holder.imageThumbnail.setImageResource(R.drawable.ic_placeholder);
            holder.imageThumbnail.setVisibility(View.VISIBLE);
            
            // Load asynchronously
            final int recordId = record.getId();
            new Thread(() -> {
                try {
                    android.util.Log.d("BiometricAdapter", "Loading thumbnail for record ID: " + recordId);
                    byte[] thumbnailData = databaseHelper.getThumbnailForRecord(recordId);
                    
                    if (thumbnailData == null) {
                        android.util.Log.w("BiometricAdapter", "No thumbnail data for record ID: " + recordId);
                        return;
                    }
                    
                    if (thumbnailData.length == 0) {
                        android.util.Log.w("BiometricAdapter", "Empty thumbnail data for record ID: " + recordId);
                        return;
                    }
                    
                    android.util.Log.d("BiometricAdapter", "Decoding thumbnail, size: " + thumbnailData.length + " bytes");
                    Bitmap bitmap = BitmapFactory.decodeByteArray(thumbnailData, 0, thumbnailData.length);
                    
                    if (bitmap == null) {
                        android.util.Log.e("BiometricAdapter", "Failed to decode bitmap for record ID: " + recordId);
                        return;
                    }
                    
                    android.util.Log.d("BiometricAdapter", "Bitmap decoded successfully: " + bitmap.getWidth() + "x" + bitmap.getHeight());
                    
                    // Cache it
                    bitmapCache.put(recordId, bitmap);
                    
                    // Update UI on main thread
                    holder.itemView.post(() -> {
                        // Check if this view is still showing the same record
                        if (holder.getAdapterPosition() == position) {
                            holder.imageThumbnail.setImageBitmap(bitmap);
                            android.util.Log.d("BiometricAdapter", "Thumbnail displayed for record ID: " + recordId);
                        } else {
                            android.util.Log.d("BiometricAdapter", "View recycled, skipping update for record ID: " + recordId);
                        }
                    });
                } catch (Exception e) {
                    android.util.Log.e("BiometricAdapter", "Error loading thumbnail for record ID: " + recordId, e);
                }
            }).start();
        }

        holder.checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            record.setSelected(isChecked);
        });
    }
    }

    @Override
    public int getItemCount() {
        return records.size();
    }

    public void setRecords(List<BiometricRecord> records) {
        this.records = records != null ? records : new ArrayList<>();
        bitmapCache.evictAll(); // Clear cache when loading new data
        notifyDataSetChanged();
    }

    public void clearRecords() {
        this.records.clear();
        bitmapCache.evictAll();
        notifyDataSetChanged();
    }

    public void addRecords(List<BiometricRecord> newRecords) {
        if (newRecords != null && !newRecords.isEmpty()) {
            int startPosition = this.records.size();
            this.records.addAll(newRecords);
            notifyItemRangeInserted(startPosition, newRecords.size());
        }
    }

    public void removeRecords(List<BiometricRecord> recordsToRemove) {
        this.records.removeAll(recordsToRemove);
        // Remove from cache
        for (BiometricRecord record : recordsToRemove) {
            bitmapCache.remove(record.getId());
        }
        notifyDataSetChanged();
    }

    public List<BiometricRecord> getSelectedRecords() {
        List<BiometricRecord> selectedRecords = new ArrayList<>();
        for (BiometricRecord record : records) {
            if (record.isSelected()) {
                selectedRecords.add(record);
            }
        }
        return selectedRecords;
    }

    public void clearSelection() {
        for (BiometricRecord record : records) {
            record.setSelected(false);
        }
        notifyDataSetChanged();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        CheckBox checkBox;
        TextView textId;
        ImageView imageThumbnail;
        TextView textSubjectId;

        ViewHolder(View itemView) {
            super(itemView);
            checkBox = itemView.findViewById(R.id.checkBox);
            textId = itemView.findViewById(R.id.textId);
            imageThumbnail = itemView.findViewById(R.id.imageThumbnail);
            textSubjectId = itemView.findViewById(R.id.textSubjectId);
        }
    }
}
