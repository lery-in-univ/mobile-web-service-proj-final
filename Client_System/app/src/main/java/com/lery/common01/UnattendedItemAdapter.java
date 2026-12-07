package com.lery.common01;

import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class UnattendedItemAdapter extends RecyclerView.Adapter<UnattendedItemAdapter.ItemViewHolder> {
    public interface OnItemClickListener {
        void onClick(UnattendedItem item);
    }

    private final List<UnattendedItem> items;
    private final List<Bitmap> thumbnails;
    private final OnItemClickListener listener;

    public UnattendedItemAdapter(List<UnattendedItem> items, List<Bitmap> thumbnails, OnItemClickListener listener) {
        this.items = items;
        this.thumbnails = thumbnails;
        this.listener = listener;
    }

    @Override
    public ItemViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_unattended, parent, false);
        return new ItemViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ItemViewHolder holder, int position) {
        UnattendedItem item = items.get(position);
        holder.thumbnail.setImageBitmap(thumbnails.get(position));
        holder.title.setText(item.title());
        holder.info.setText("방치 " + item.unattendedText() + " · 처음 발견 " + UnattendedItem.formatTime(item.firstSeenAt));
        holder.status.setText(UnattendedItem.statusLabel(item.status));
        holder.status.setBackgroundColor(UnattendedItem.statusColor(item.status));
        holder.itemView.setOnClickListener(v -> listener.onClick(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ItemViewHolder extends RecyclerView.ViewHolder {
        final ImageView thumbnail;
        final TextView title;
        final TextView info;
        final TextView status;

        public ItemViewHolder(View itemView) {
            super(itemView);
            thumbnail = itemView.findViewById(R.id.itemThumbnail);
            title = itemView.findViewById(R.id.itemTitle);
            info = itemView.findViewById(R.id.itemInfo);
            status = itemView.findViewById(R.id.itemStatus);
        }
    }
}
