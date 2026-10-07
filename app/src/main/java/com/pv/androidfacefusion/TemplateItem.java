package com.pv.androidfacefusion;

public class TemplateItem {
    private int drawableResId;
    private String category;
    private String title;

    public TemplateItem(int drawableResId, String category, String title){
        this.drawableResId = drawableResId;
        this.category = category;
        this.title = title;
    }

    public int getDrawableResId() { return drawableResId; }
    public String getCategory() { return category; }
    public String getTitle() { return title; }
}
