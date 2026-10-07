package com.pv.androidfacefusion;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class TemplateAdapter extends RecyclerView.Adapter<TemplateAdapter.ViewHolder> {

    public interface OnTemplateClickListener {
        void onTemplateClick(TemplateItem item);
    }

    private List<TemplateItem> items;
    private OnTemplateClickListener listener;
    private boolean showCategoty = true;

    public TemplateAdapter(List<TemplateItem> items, OnTemplateClickListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public void updateData(List<TemplateItem> newItems, boolean showCategory) {
        this.items = newItems;
        this.showCategoty = showCategory;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_template, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TemplateItem item = items.get(position);
        holder.imgTemplate.setImageResource(item.getDrawableResId());
        holder.txtTitle.setText(item.getTitle());
        holder.txtCategory.setText(item.getCategory());

        holder.itemView.setOnClickListener(v -> listener.onTemplateClick(item));

        if (showCategoty) {
            holder.txtCategory.setVisibility(View.VISIBLE);
        } else {
            holder.txtCategory.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView imgTemplate;
        TextView txtCategory, txtTitle;

        ViewHolder(View itemView) {
            super(itemView);
            imgTemplate = itemView.findViewById(R.id.imgTemplate);
            txtCategory = itemView.findViewById(R.id.txtCategory);
            txtTitle = itemView.findViewById(R.id.txtTitle);
        }
    }
}
