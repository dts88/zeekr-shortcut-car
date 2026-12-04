/*
 * Zeekr Shortcut - https://github.com/dts88/zeekr-shortcut-car
 * Copyright (C) 2026 dts88
 * SPDX-License-Identifier: GPL-3.0-only
 * Additional terms under GPL-3.0 section 7 apply to dts88's code; see NOTICE.md.
 */

package com.kooo.evcam.zeekr;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.kooo.evcam.R;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class TimelineSessionAdapter
        extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_SESSION = 1;

    public interface OnSessionClickListener {
        void onSessionClick(int sessionIndex);
    }

    public interface OnSessionLongClickListener {
        void onSessionLongClick(int sessionIndex);
    }

    private static final class Row {
        final int type;
        final String header;
        final RecordingTimeline.Session session;
        final int sessionIndex;

        Row(String header) {
            this.type = TYPE_HEADER;
            this.header = header;
            this.session = null;
            this.sessionIndex = -1;
        }

        Row(RecordingTimeline.Session session, int sessionIndex) {
            this.type = TYPE_SESSION;
            this.header = null;
            this.session = session;
            this.sessionIndex = sessionIndex;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final OnSessionClickListener listener;
    private OnSessionLongClickListener longClickListener;
    private int selectedSessionIndex = -1;

    private boolean selectionMode;
    private final Set<Integer> chosen = new LinkedHashSet<>();
    private Runnable onSelectionChanged;

    public TimelineSessionAdapter(OnSessionClickListener listener) {
        this.listener = listener;
    }

    private long[] sessionBytes = new long[0];
    private boolean[] sessionLocked = new boolean[0];

    public void setLocked(boolean[] locked) {
        sessionLocked = locked != null ? locked : new boolean[0];
        notifyDataSetChanged();
    }

    public void setSessions(List<RecordingTimeline.Session> sessions, long[] bytes) {
        sessionBytes = bytes != null ? bytes : new long[0];
        setSessions(sessions);
    }

    private void setSessions(List<RecordingTimeline.Session> sessions) {
        rows.clear();
        if (sessions != null) {
            SimpleDateFormat dayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat dayLabel = new SimpleDateFormat(
                    android.text.format.DateFormat.getBestDateTimePattern(
                            Locale.getDefault(), "MMMMdEEEE"), Locale.getDefault());
            String currentDay = null;
            for (int i = sessions.size() - 1; i >= 0; i--) {
                RecordingTimeline.Session session = sessions.get(i);
                Date start = new Date(session.startEpochMs);
                String day = dayKey.format(start);
                if (!day.equals(currentDay)) {
                    currentDay = day;
                    rows.add(new Row(dayLabel.format(start)));
                }
                rows.add(new Row(session, i));
            }
        }
        notifyDataSetChanged();
    }

    public void setOnSessionLongClickListener(OnSessionLongClickListener listener) {
        this.longClickListener = listener;
    }

    public void setSelectedIndex(int sessionIndex) {
        int previousRow = rowOf(selectedSessionIndex);
        selectedSessionIndex = sessionIndex;
        int newRow = rowOf(sessionIndex);
        if (previousRow >= 0) {
            notifyItemChanged(previousRow);
        }
        if (newRow >= 0) {
            notifyItemChanged(newRow);
        }
    }

    public void setSelectionMode(boolean on) {
        if (selectionMode == on) {
            return;
        }
        selectionMode = on;
        chosen.clear();
        notifyDataSetChanged();
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public void setOnSelectionChangedListener(Runnable listener) {
        this.onSelectionChanged = listener;
    }

    public void chooseAll() {
        chosen.clear();
        for (Row row : rows) {
            if (row.type == TYPE_SESSION) {
                chosen.add(row.sessionIndex);
            }
        }
        notifyDataSetChanged();
        if (onSelectionChanged != null) {
            onSelectionChanged.run();
        }
    }

    public List<Integer> chosenIndexes() {
        return new ArrayList<>(chosen);
    }

    public int chosenCount() {
        return chosen.size();
    }

    private void toggle(int sessionIndex) {
        if (!chosen.remove(sessionIndex)) {
            chosen.add(sessionIndex);
        }
        int row = rowOf(sessionIndex);
        if (row >= 0) {
            notifyItemChanged(row);
        }
        if (onSelectionChanged != null) {
            onSelectionChanged.run();
        }
    }

    public int rowOf(int sessionIndex) {
        if (sessionIndex < 0) {
            return -1;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).sessionIndex == sessionIndex) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderViewHolder(
                    inflater.inflate(R.layout.item_timeline_date_header, parent, false));
        }
        return new SessionViewHolder(
                inflater.inflate(R.layout.item_timeline_session, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (row.type == TYPE_HEADER) {
            ((HeaderViewHolder) holder).bind(row.header);
            return;
        }
        SessionViewHolder sessionHolder = (SessionViewHolder) holder;
        long bytes = row.sessionIndex < sessionBytes.length
                ? sessionBytes[row.sessionIndex] : row.session.totalSizeBytes;
        boolean locked = row.sessionIndex < sessionLocked.length && sessionLocked[row.sessionIndex];
        sessionHolder.bind(row.session, bytes, locked, row.sessionIndex == selectedSessionIndex,
                selectionMode, chosen.contains(row.sessionIndex));
        sessionHolder.itemView.setOnClickListener(v -> {
            int clicked = sessionHolder.getAdapterPosition();
            if (clicked == RecyclerView.NO_POSITION) {
                return;
            }
            int index = rows.get(clicked).sessionIndex;
            if (selectionMode) {
                toggle(index);
            } else if (listener != null) {
                listener.onSessionClick(index);
            }
        });
        sessionHolder.itemView.setOnLongClickListener(v -> {
            int clicked = sessionHolder.getAdapterPosition();
            if (longClickListener != null && clicked != RecyclerView.NO_POSITION) {
                longClickListener.onSessionLongClick(rows.get(clicked).sessionIndex);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final TextView titleText;

        HeaderViewHolder(@NonNull View itemView) {
            super(itemView);
            titleText = itemView.findViewById(R.id.timeline_date_header);
        }

        void bind(String title) {
            titleText.setText(title);
        }
    }

    static class SessionViewHolder extends RecyclerView.ViewHolder {
        private final TextView timeText;
        private final TextView metaText;
        private final View selectedBar;
        private final View check;

        SessionViewHolder(@NonNull View itemView) {
            super(itemView);
            timeText = itemView.findViewById(R.id.session_time);
            metaText = itemView.findViewById(R.id.session_meta);
            selectedBar = itemView.findViewById(R.id.session_selected_bar);
            check = itemView.findViewById(R.id.session_check);
        }

        void bind(RecordingTimeline.Session session, long bytes, boolean locked, boolean selected,
                  boolean selecting, boolean chosen) {
            Date start = new Date(session.startEpochMs);
            Date end = new Date(session.startEpochMs + session.totalDurationMs);

            SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.getDefault());
            timeText.setText(clock.format(start) + " – " + clock.format(end));

            metaText.setText(TimelineFormat.duration(session.totalDurationMs)
                    + " · " + TimelineFormat.size(bytes)
                    + " · " + itemView.getContext().getResources().getQuantityString(
                            R.plurals.player_clip_count, session.segmentCount(), session.segmentCount())
                    + (locked ? " · " + itemView.getContext().getString(R.string.player_session_locked) : ""));

            selectedBar.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            check.setVisibility(selecting && chosen ? View.VISIBLE : View.GONE);
            itemView.setAlpha(selecting && !chosen ? 0.55f : 1f);
        }
    }
}
