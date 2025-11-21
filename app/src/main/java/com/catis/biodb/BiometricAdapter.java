package com.catis.biodb;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
    private List<BiometricRecord> allRecords;

    public BiometricAdapter() {
        this.records = new ArrayList<>();
        this.allRecords = new ArrayList<>();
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

        // Lazy decode thumbnail bitmap
        Bitmap thumbnail = record.getThumbnailBitmap();
        if (thumbnail == null && record.getThumbnail() != null && record.getThumbnail().length > 0) {
            // Decode thumbnail on-demand
            try {
                thumbnail = BitmapFactory.decodeByteArray(record.getThumbnail(), 0, record.getThumbnail().length);
                if (thumbnail != null) {
                    record.setThumbnailBitmap(thumbnail); // Cache it
                }
            } catch (Exception e) {
                // Failed to decode, will show placeholder
            }
        }

        if (thumbnail != null) {
            holder.imageThumbnail.setImageBitmap(thumbnail);
            holder.imageThumbnail.setVisibility(View.VISIBLE);
        } else {
            holder.imageThumbnail.setImageResource(R.drawable.ic_placeholder);
            holder.imageThumbnail.setVisibility(View.VISIBLE);
        }

        holder.checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            record.setSelected(isChecked);
        });
    }

    @Override
    public int getItemCount() {
        return records.size();
    }

    public void setRecords(List<BiometricRecord> records) {
        this.records = records != null ? records : new ArrayList<>();
        this.allRecords = new ArrayList<>(this.records);
        notifyDataSetChanged();
    }
n    public void addRecords(List<BiometricRecord> newRecords) {
        if (newRecords != null && !newRecords.isEmpty()) {
            int startPosition = this.records.size();
            this.records.addAll(newRecords);
            this.allRecords.addAll(newRecords);
            notifyItemRangeInserted(startPosition, newRecords.size());
        }
    }

    public void clearRecords() {
        this.records.clear();
        this.allRecords.clear();
        notifyDataSetChanged();
    }

    public void removeRecords(List<BiometricRecord> recordsToRemove) {
        this.records.removeAll(recordsToRemove);
        this.allRecords.removeAll(recordsToRemove);
        notifyDataSetChanged();
    }

    public void filter(String keyword, String searchType) {
        if (keyword == null || keyword.isEmpty()) {
            records = new ArrayList<>(allRecords);
        } else {
            List<BiometricRecord> filteredList = new ArrayList<>();
            for (BiometricRecord record : allRecords) {
                if (searchType.equals("id")) {
                    if (String.valueOf(record.getId()).contains(keyword)) {
                        filteredList.add(record);
                    }
                } else if (searchType.equals("subjectid")) {
                    if (record.getSubjectId() != null && record.getSubjectId().toLowerCase().contains(keyword.toLowerCase())) {
                        filteredList.add(record);
                    }
                }
            }
            records = filteredList;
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
