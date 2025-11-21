package com.catis.biodb;

import android.graphics.Bitmap;

public class BiometricRecord {
    private int id;
    private String subjectId;
    private String galleryId;
    private byte[] template;
    private byte[] thumbnail;
    private Bitmap thumbnailBitmap;
    private boolean isSelected;

    public BiometricRecord() {
        this.isSelected = false;
    }

    public BiometricRecord(int id, String subjectId, String galleryId, byte[] template, byte[] thumbnail) {
        this.id = id;
        this.subjectId = subjectId;
        this.galleryId = galleryId;
        this.template = template;
        this.thumbnail = thumbnail;
        this.isSelected = false;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(String subjectId) {
        this.subjectId = subjectId;
    }

    public String getGalleryId() {
        return galleryId;
    }

    public void setGalleryId(String galleryId) {
        this.galleryId = galleryId;
    }

    public byte[] getTemplate() {
        return template;
    }

    public void setTemplate(byte[] template) {
        this.template = template;
    }

    public byte[] getThumbnail() {
        return thumbnail;
    }

    public void setThumbnail(byte[] thumbnail) {
        this.thumbnail = thumbnail;
    }

    public Bitmap getThumbnailBitmap() {
        return thumbnailBitmap;
    }

    public void setThumbnailBitmap(Bitmap thumbnailBitmap) {
        this.thumbnailBitmap = thumbnailBitmap;
    }

    public boolean isSelected() {
        return isSelected;
    }

    public void setSelected(boolean selected) {
        isSelected = selected;
    }
}
