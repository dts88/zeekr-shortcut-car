/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * Portions Copyright (C) suyunkai and the EVCam contributors - https://github.com/suyunkai/EVCam
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.playback;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.signature.ObjectKey;
import androidx.core.content.ContextCompat;
import com.kooo.evcam.R;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ExpandablePhotoGroupAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_DATE_HEADER = 0;
    private static final int VIEW_TYPE_PHOTO_GROUP = 1;

    private final Context context;
    private final List<DateSection<PhotoGroup>> dateSections;
    
    private final List<Object> flattenedItems = new ArrayList<>();
    
    private Set<PhotoGroup> selectedGroups = new HashSet<>();
    
    private int selectedPosition = -1;
    private boolean isMultiSelectMode = false;
    private Set<String> lockedNames = new HashSet<>();

    public void setLockedNames(Set<String> names) {
        lockedNames = names != null ? names : new HashSet<String>();
        notifyDataSetChanged();
    }

    private OnItemClickListener itemClickListener;
    private OnItemSelectedListener itemSelectedListener;
    private OnItemLongClickListener itemLongClickListener;

    public interface OnItemClickListener {
        void onItemClick(PhotoGroup group, int position);
    }

    public interface OnItemSelectedListener {
        void onItemSelected(PhotoGroup group);
    }

    public interface OnItemLongClickListener {
        void onItemLongClick(PhotoGroup group, int position);
    }

    public ExpandablePhotoGroupAdapter(Context context, List<DateSection<PhotoGroup>> dateSections) {
        this.context = context;
        this.dateSections = dateSections;
        buildFlattenedList();
    }

    public void buildFlattenedList() {
        flattenedItems.clear();
        for (DateSection<PhotoGroup> section : dateSections) {
            flattenedItems.add(section);
            if (section.isExpanded()) {
                flattenedItems.addAll(section.getItems());
            }
        }
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.itemClickListener = listener;
    }

    public void setOnItemSelectedListener(OnItemSelectedListener listener) {
        this.itemSelectedListener = listener;
    }

    public void setOnItemLongClickListener(OnItemLongClickListener listener) {
        this.itemLongClickListener = listener;
    }

    public void setMultiSelectMode(boolean multiSelectMode) {
        this.isMultiSelectMode = multiSelectMode;
        if (!multiSelectMode) {
            selectedGroups.clear();
        }
    }

    public boolean isMultiSelectMode() {
        return isMultiSelectMode;
    }

    public Set<PhotoGroup> getSelectedGroups() {
        return selectedGroups;
    }

    public int getSelectedCount() {
        return selectedGroups.size();
    }

    public void clearSelection() {
        selectedGroups.clear();
    }

    public void setSelectedGroup(PhotoGroup group) {
        selectedPosition = group == null ? -1 : flattenedItems.indexOf(group);
    }

    public void selectAll() {
        selectedGroups.clear();
        for (DateSection<PhotoGroup> section : dateSections) {
            selectedGroups.addAll(section.getItems());
        }
    }

    @Override
    public int getItemViewType(int position) {
        Object item = flattenedItems.get(position);
        if (item instanceof DateSection) {
            return VIEW_TYPE_DATE_HEADER;
        } else {
            return VIEW_TYPE_PHOTO_GROUP;
        }
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_DATE_HEADER) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_date_header, parent, false);
            return new DateHeaderViewHolder(view);
        } else {
            View view = LayoutInflater.from(context).inflate(R.layout.item_video_group, parent, false);
            return new PhotoGroupViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = flattenedItems.get(position);

        if (holder instanceof DateHeaderViewHolder) {
            @SuppressWarnings("unchecked")
            DateSection<PhotoGroup> section = (DateSection<PhotoGroup>) item;
            bindDateHeader((DateHeaderViewHolder) holder, section, position);
        } else if (holder instanceof PhotoGroupViewHolder) {
            PhotoGroup group = (PhotoGroup) item;
            bindPhotoGroup((PhotoGroupViewHolder) holder, group, position);
        }
    }

    private void bindDateHeader(DateHeaderViewHolder holder, DateSection<PhotoGroup> section, int position) {
        holder.dateText.setText(section.getFullDateDisplay(context));
        
        int groups = section.getItemCount();
        holder.itemCount.setText(
                context.getResources().getQuantityString(R.plurals.date_group_count, groups, groups));
        
        int iconRes = section.isExpanded() ? R.drawable.ic_expand_less : R.drawable.ic_expand_more;
        holder.expandIcon.setImageResource(iconRes);
        
        holder.itemView.setOnClickListener(v -> {
            section.toggleExpanded();
            buildFlattenedList();
            notifyDataSetChanged();
        });
    }

    private void bindPhotoGroup(PhotoGroupViewHolder holder, PhotoGroup group, int position) {
        holder.videoDate.setVisibility(View.GONE);
        holder.videoTime.setText(group.getFormattedTime());
        holder.videoSize.setText(group.getFormattedSize());

        int count = group.getPhotoCount();
        holder.videoCountBadge.setText(
                context.getResources().getQuantityString(R.plurals.photo_count_badge, count, count)
                + (group.isLocked(lockedNames) ? " · " + context.getString(R.string.photo_group_locked) : ""));

        loadThumbnail(group.getFrontPhoto(), holder.thumbFront);
        loadThumbnail(group.getBackPhoto(), holder.thumbBack);
        loadThumbnail(group.getLeftPhoto(), holder.thumbLeft);
        loadThumbnail(group.getRightPhoto(), holder.thumbRight);

        boolean isSelected;
        if (isMultiSelectMode) {
            isSelected = selectedGroups.contains(group);
        } else {
            isSelected = (position == selectedPosition);
        }
        updateSelectionStyle(holder, isSelected);

        if (isMultiSelectMode) {
            holder.checkIndicator.setVisibility(View.VISIBLE);
            holder.checkIndicator.setChecked(selectedGroups.contains(group));
        } else {
            holder.checkIndicator.setVisibility(View.GONE);
        }

        holder.itemView.setOnClickListener(v -> {
            if (isMultiSelectMode) {
                if (selectedGroups.contains(group)) {
                    selectedGroups.remove(group);
                } else {
                    selectedGroups.add(group);
                }
                notifyItemChanged(position);
                if (itemSelectedListener != null) {
                    itemSelectedListener.onItemSelected(group);
                }
            } else {
                int oldPosition = selectedPosition;
                selectedPosition = position;
                if (oldPosition != -1 && oldPosition != position) {
                    notifyItemChanged(oldPosition);
                }
                notifyItemChanged(position);
                if (itemClickListener != null) {
                    itemClickListener.onItemClick(group, position);
                }
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (itemLongClickListener != null) {
                itemLongClickListener.onItemLongClick(group, position);
                return true;
            }
            return false;
        });
    }

    private void updateSelectionStyle(PhotoGroupViewHolder holder, boolean isSelected) {
        if (isSelected) {
            holder.itemView.setBackgroundColor(context.getResources().getColor(R.color.energy_quiet));
        } else {
            holder.itemView.setBackgroundColor(context.getResources().getColor(android.R.color.transparent));
        }
    }

    private void loadThumbnail(File photoFile, ImageView imageView) {
        if (photoFile == null || !photoFile.exists()) {
            imageView.setImageDrawable(null);
            imageView.setBackgroundColor(
                    ContextCompat.getColor(imageView.getContext(), R.color.sunken));
            return;
        }

        RequestOptions options = new RequestOptions()
                .centerCrop()
                .diskCacheStrategy(DiskCacheStrategy.RESOURCE)
                .signature(new ObjectKey(photoFile.lastModified()))
                .placeholder(android.R.color.black)
                .error(android.R.color.black);

        Glide.with(context)
                .load(photoFile)
                .apply(options)
                .into(imageView);
    }

    @Override
    public int getItemCount() {
        return flattenedItems.size();
    }

    static class DateHeaderViewHolder extends RecyclerView.ViewHolder {
        ImageView expandIcon;
        TextView dateText;
        TextView itemCount;

        DateHeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            expandIcon = itemView.findViewById(R.id.expand_icon);
            dateText = itemView.findViewById(R.id.date_text);
            itemCount = itemView.findViewById(R.id.item_count);
        }
    }

    static class PhotoGroupViewHolder extends RecyclerView.ViewHolder {
        ImageView thumbFront, thumbBack, thumbLeft, thumbRight;
        TextView videoDate, videoTime, videoSize, videoCountBadge;
        android.widget.CheckBox checkIndicator;

        PhotoGroupViewHolder(@NonNull View itemView) {
            super(itemView);
            thumbFront = itemView.findViewById(R.id.thumb_front);
            thumbBack = itemView.findViewById(R.id.thumb_back);
            thumbLeft = itemView.findViewById(R.id.thumb_left);
            thumbRight = itemView.findViewById(R.id.thumb_right);
            videoDate = itemView.findViewById(R.id.video_date);
            videoTime = itemView.findViewById(R.id.video_time);
            videoSize = itemView.findViewById(R.id.video_size);
            videoCountBadge = itemView.findViewById(R.id.video_count_badge);
            checkIndicator = itemView.findViewById(R.id.check_indicator);
        }
    }
}
