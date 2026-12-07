package com.example.voiceassistant.features.musicui;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicLibrary;
import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.Playlists;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Songs, Artists and Albums tabs: one searchable list; tap plays the visible list; "Select" collects songs for a group. */
final class LibraryPane {
    static final int SONGS = 0;
    static final int ARTISTS = 1;
    static final int ALBUMS = 2;

    private final Context ctx;
    private final int mode;
    private final LinearLayout view;
    private final EditText search;
    private final ListView list;
    private final TextView empty;
    private final LinearLayout permissionBox;
    private final TextView selectBtn;
    private final TextView addBtn;
    private final TextView backBtn;
    private final Adapter adapter = new Adapter();

    private String query = "";
    private MusicUiLogic.Bucket open;
    private boolean selecting;
    private final Set<String> picked = new HashSet<>();
    /** Songs on screen (songs tab or inside a bucket), or null when the bucket list is shown. */
    private List<MusicTrack> shownTracks;
    private List<MusicUiLogic.Bucket> shownBuckets;

    LibraryPane(Context c, int mode, Runnable askPermission) {
        this.ctx = c;
        this.mode = mode;
        view = MusicUi.column(c);
        view.setPadding(MusicUi.dp(c, 12), MusicUi.dp(c, 6), MusicUi.dp(c, 12), 0);

        permissionBox = MusicUi.column(c);
        permissionBox.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView msg = MusicUi.text(c, "Jarvis needs permission to see the songs on your phone. Nothing leaves the phone.", 15, HudKit.TEXT);
        msg.setGravity(Gravity.CENTER);
        permissionBox.addView(msg, MusicUi.wrap());
        TextView grant = MusicUi.button(c, "Allow audio access", true);
        grant.setOnClickListener(v -> askPermission.run());
        LinearLayout.LayoutParams gp = MusicUi.wrap();
        gp.topMargin = MusicUi.dp(c, 12);
        permissionBox.addView(grant, gp);
        permissionBox.setPadding(0, MusicUi.dp(c, 20), 0, MusicUi.dp(c, 20));
        view.addView(permissionBox, MusicUi.wrap());

        search = new EditText(c);
        search.setHint(mode == SONGS ? "Search songs" : mode == ARTISTS ? "Search artists" : "Search albums");
        search.setHintTextColor(HudKit.TEXT_DIM);
        search.setTextColor(HudKit.TEXT);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setBackground(MusicUi.frame(c, com.example.voiceassistant.features.hudkit.HudFrame.Shape.PANEL, HudKit.CYAN,
                com.example.voiceassistant.features.hudkit.HudFrame.Style.OUTLINE));
        search.setPadding(MusicUi.dp(c, 12), 0, MusicUi.dp(c, 12), 0);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) {
                query = s.toString();
                refresh();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        view.addView(search, MusicUi.lp(ViewGroup.LayoutParams.MATCH_PARENT, MusicUi.dp(c, 48), 0f));

        LinearLayout bar = MusicUi.row(c);
        backBtn = MusicUi.button(c, "Back", false);
        backBtn.setOnClickListener(v -> {
            open = null;
            selecting = false;
            picked.clear();
            refresh();
        });
        selectBtn = MusicUi.button(c, "Select", false);
        selectBtn.setOnClickListener(v -> {
            selecting = !selecting;
            picked.clear();
            refresh();
        });
        addBtn = MusicUi.button(c, "Add to group", true);
        addBtn.setOnClickListener(v -> addToGroup());
        for (TextView t : new TextView[] {backBtn, selectBtn, addBtn}) {
            LinearLayout.LayoutParams p = MusicUi.lp(0, MusicUi.dp(c, 44), 1f);
            p.leftMargin = MusicUi.dp(c, 3);
            p.rightMargin = MusicUi.dp(c, 3);
            bar.addView(t, p);
        }
        LinearLayout.LayoutParams bp = MusicUi.wrap();
        bp.topMargin = MusicUi.dp(c, 6);
        view.addView(bar, bp);

        empty = MusicUi.text(c, "", 15, HudKit.TEXT_DIM);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, MusicUi.dp(c, 24), 0, 0);
        view.addView(empty, MusicUi.wrap());

        list = new ListView(c);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> onTap(pos));
        view.addView(list, MusicUi.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    View view() {
        return view;
    }

    private boolean songLevel() {
        return mode == SONGS || open != null;
    }

    void refresh() {
        boolean allowed = MusicLibrary.hasPermission(ctx);
        permissionBox.setVisibility(allowed ? View.GONE : View.VISIBLE);
        search.setVisibility(allowed ? View.VISIBLE : View.GONE);
        List<MusicTrack> all = allowed ? MusicApi.library(ctx) : new ArrayList<>();
        shownTracks = null;
        shownBuckets = null;
        if (mode == SONGS) {
            shownTracks = MusicUiLogic.filter(MusicUiLogic.byTitle(all), query);
        } else if (open != null) {
            shownTracks = MusicUiLogic.filter(open.tracks, query);
        } else {
            shownBuckets = MusicUiLogic.filterBuckets(MusicUiLogic.group(all, mode == ALBUMS), query);
        }
        backBtn.setVisibility(open != null ? View.VISIBLE : View.GONE);
        selectBtn.setVisibility(songLevel() ? View.VISIBLE : View.GONE);
        MusicUi.setLit(selectBtn, selecting);
        selectBtn.setText(selecting ? "Cancel" : "Select");
        addBtn.setVisibility(selecting ? View.VISIBLE : View.GONE);
        addBtn.setText(picked.isEmpty() ? "Add to group" : "Add " + picked.size() + " to group");
        View bar = (View) backBtn.getParent();
        bar.setVisibility(backBtn.getVisibility() == View.VISIBLE || songLevel() ? View.VISIBLE : View.GONE);
        int n = shownTracks != null ? shownTracks.size() : shownBuckets.size();
        empty.setVisibility(allowed && n == 0 ? View.VISIBLE : View.GONE);
        empty.setText(all.isEmpty() ? "No songs found on the phone yet." : "Nothing matches that search.");
        adapter.notifyDataSetChanged();
    }

    private void onTap(int pos) {
        if (shownTracks != null) {
            if (pos < 0 || pos >= shownTracks.size()) return;
            if (selecting) {
                String k = shownTracks.get(pos).key();
                if (!picked.remove(k)) picked.add(k);
                refresh();
                return;
            }
            String label = open != null ? open.name : "All songs";
            MusicApi.playAt(ctx, new ArrayList<>(shownTracks), pos, false, label);
        } else if (shownBuckets != null && pos >= 0 && pos < shownBuckets.size()) {
            open = shownBuckets.get(pos);
            query = "";
            search.setText("");
            refresh();
        }
    }

    private void addToGroup() {
        final List<MusicTrack> songs = MusicUiLogic.selected(shownTracks, picked);
        if (songs.isEmpty()) {
            Toast.makeText(ctx, "Tap some songs first", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> names = Playlists.names(ctx);
        List<String> items = new ArrayList<>(names);
        items.add("New group...");
        new AlertDialog.Builder(ctx).setTitle("Add " + songs.size() + (songs.size() == 1 ? " song" : " songs") + " to")
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (which < names.size()) finishAdd(names.get(which), songs);
                    else askNewName(songs);
                }).show();
    }

    private void askNewName(final List<MusicTrack> songs) {
        final EditText in = new EditText(ctx);
        in.setSingleLine(true);
        in.setHint("Group name");
        new AlertDialog.Builder(ctx).setTitle("New group").setView(in)
                .setPositiveButton("Create", (d, w) -> {
                    String name = MusicUiLogic.cleanGroupName(in.getText().toString(), Playlists.names(ctx));
                    if (name == null) {
                        Toast.makeText(ctx, "That name is empty or already used", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    finishAdd(name, songs);
                }).setNegativeButton("Cancel", null).show();
    }

    private void finishAdd(String name, List<MusicTrack> songs) {
        int added = Playlists.add(ctx, name, songs);
        Toast.makeText(ctx, added == 0 ? "Already in " + name : "Added " + added + " to " + name, Toast.LENGTH_SHORT).show();
        selecting = false;
        picked.clear();
        refresh();
    }

    private final class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shownTracks != null ? shownTracks.size() : shownBuckets == null ? 0 : shownBuckets.size();
        }

        @Override
        public Object getItem(int i) {
            return shownTracks != null ? shownTracks.get(i) : shownBuckets.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View reuse, ViewGroup parent) {
            LinearLayout row;
            TextView mark;
            TextView t1;
            TextView t2;
            if (reuse instanceof LinearLayout) {
                row = (LinearLayout) reuse;
                mark = (TextView) row.getChildAt(0);
                LinearLayout col = (LinearLayout) row.getChildAt(1);
                t1 = (TextView) col.getChildAt(0);
                t2 = (TextView) col.getChildAt(1);
            } else {
                row = MusicUi.row(ctx);
                row.setMinimumHeight(MusicUi.dp(ctx, 56));
                row.setPadding(MusicUi.dp(ctx, 4), MusicUi.dp(ctx, 6), MusicUi.dp(ctx, 4), MusicUi.dp(ctx, 6));
                mark = MusicUi.text(ctx, "", 18, HudKit.CYAN);
                mark.setGravity(Gravity.CENTER);
                row.addView(mark, new LinearLayout.LayoutParams(MusicUi.dp(ctx, 30), ViewGroup.LayoutParams.WRAP_CONTENT));
                LinearLayout col = MusicUi.column(ctx);
                t1 = MusicUi.text(ctx, "", 16, HudKit.TEXT);
                t1.setSingleLine(true);
                t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t2 = MusicUi.text(ctx, "", 12, HudKit.TEXT_DIM);
                t2.setSingleLine(true);
                t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(t1, MusicUi.wrap());
                col.addView(t2, MusicUi.wrap());
                row.addView(col, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Object item = getItem(i);
            if (item instanceof MusicTrack) {
                MusicTrack t = (MusicTrack) item;
                MusicTrack now = MusicApi.current();
                boolean playing = now != null && now.key().equals(t.key());
                t1.setText(t.title);
                t1.setTextColor(playing ? HudKit.CYAN : HudKit.TEXT);
                String sub = t.artist.isEmpty() ? t.album : t.album.isEmpty() ? t.artist : t.artist + " · " + t.album;
                t2.setText(sub.isEmpty() ? MusicUiLogic.time(t.durationMs) : sub + " · " + MusicUiLogic.time(t.durationMs));
                mark.setText(selecting ? (picked.contains(t.key()) ? "[x]" : "[ ]") : playing ? ">" : "");
            } else {
                MusicUiLogic.Bucket b = (MusicUiLogic.Bucket) item;
                t1.setText(b.name);
                t1.setTextColor(HudKit.TEXT);
                t2.setText(b.tracks.size() + (b.tracks.size() == 1 ? " song" : " songs"));
                mark.setText("");
            }
            return row;
        }
    }
}
