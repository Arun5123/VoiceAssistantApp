package com.example.voiceassistant.features.musicui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.voiceassistant.features.hudkit.HudFrame;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.Playlists;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The Groups tab: the owner's play groups; open one to play, shuffle, rename, delete, remove songs and drag them into order. */
final class GroupsPane {
    private final Context ctx;
    private final ScrollView view;
    private final LinearLayout box;
    private final int rowH;
    private String open;
    private boolean dragging;
    private List<MusicTrack> openTracks = Collections.emptyList();

    GroupsPane(Context c) {
        ctx = c;
        rowH = MusicUi.dp(c, 56);
        view = new ScrollView(c);
        box = MusicUi.column(c);
        box.setPadding(MusicUi.dp(c, 12), MusicUi.dp(c, 8), MusicUi.dp(c, 12), MusicUi.dp(c, 16));
        view.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    View view() {
        return view;
    }

    void refresh() {
        if (dragging) return;
        box.removeAllViews();
        if (open != null && Playlists.names(ctx).contains(open)) buildOpen();
        else {
            open = null;
            buildList();
        }
    }

    // ------------------------------------------------------------------ list of groups

    private void buildList() {
        TextView create = MusicUi.button(ctx, "New group", true);
        create.setOnClickListener(v -> askName("New group", "", name -> {
            if (Playlists.create(ctx, name)) {
                open = name;
            } else {
                Toast.makeText(ctx, "Could not create that group", Toast.LENGTH_SHORT).show();
            }
            refresh();
        }));
        box.addView(create, MusicUi.wrap());
        List<String> names = Playlists.names(ctx);
        if (names.isEmpty()) {
            TextView none = MusicUi.text(ctx, "No groups yet. Make one, or select songs in Songs and tap Add to group.", 15, HudKit.TEXT_DIM);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, MusicUi.dp(ctx, 24), 0, 0);
            box.addView(none, MusicUi.wrap());
            return;
        }
        for (String name : names) {
            final String n = name;
            final int count = Playlists.tracks(ctx, n).size();
            LinearLayout row = MusicUi.row(ctx);
            row.setBackground(MusicUi.frame(ctx, HudFrame.Shape.PANEL, HudKit.CYAN, HudFrame.Style.OUTLINE));
            row.setPadding(MusicUi.dp(ctx, 12), MusicUi.dp(ctx, 8), MusicUi.dp(ctx, 8), MusicUi.dp(ctx, 8));
            LinearLayout col = MusicUi.column(ctx);
            col.addView(MusicUi.text(ctx, n, 17, HudKit.TEXT), MusicUi.wrap());
            col.addView(MusicUi.text(ctx, count + (count == 1 ? " song" : " songs"), 12, HudKit.TEXT_DIM), MusicUi.wrap());
            row.addView(col, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView play = MusicUi.button(ctx, "Play", false);
            play.setOnClickListener(v -> playGroup(n, false));
            row.addView(play, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MusicUi.dp(ctx, 44)));
            row.setClickable(true);
            row.setOnClickListener(v -> {
                open = n;
                refresh();
            });
            LinearLayout.LayoutParams p = MusicUi.wrap();
            p.topMargin = MusicUi.dp(ctx, 8);
            box.addView(row, p);
        }
    }

    private void playGroup(String name, boolean shuffle) {
        List<MusicTrack> t = Playlists.tracks(ctx, name);
        if (t.isEmpty()) {
            Toast.makeText(ctx, "That group has no songs yet", Toast.LENGTH_SHORT).show();
            return;
        }
        MusicApi.playAt(ctx, t, 0, shuffle, name);
    }

    // ------------------------------------------------------------------ one group

    private void buildOpen() {
        final String name = open;
        openTracks = Playlists.tracks(ctx, name);
        TextView head = MusicUi.text(ctx, name, 22, HudKit.TEXT);
        box.addView(head, MusicUi.wrap());
        box.addView(MusicUi.text(ctx, openTracks.size() + (openTracks.size() == 1 ? " song" : " songs"), 12, HudKit.TEXT_DIM),
                MusicUi.wrap());

        LinearLayout actions = MusicUi.row(ctx);
        TextView back = action("Back", false, v -> {
            open = null;
            refresh();
        });
        TextView play = action("Play", true, v -> playGroup(name, false));
        TextView shuffle = action("Shuffle", false, v -> playGroup(name, true));
        for (TextView t : new TextView[] {back, play, shuffle}) actions.addView(t, actionParams());
        LinearLayout.LayoutParams ap = MusicUi.wrap();
        ap.topMargin = MusicUi.dp(ctx, 8);
        box.addView(actions, ap);
        LinearLayout more = MusicUi.row(ctx);
        TextView rename = action("Rename", false, v -> askName("Rename group", name, nn -> {
            if (Playlists.rename(ctx, name, nn)) open = nn;
            else Toast.makeText(ctx, "That name is empty or already used", Toast.LENGTH_SHORT).show();
            refresh();
        }));
        TextView delete = action("Delete", false, v -> confirmDelete(name));
        more.addView(rename, actionParams());
        more.addView(delete, actionParams());
        box.addView(more, ap);

        if (openTracks.isEmpty()) {
            TextView none = MusicUi.text(ctx, "Empty. Select songs in Songs and tap Add to group.", 15, HudKit.TEXT_DIM);
            none.setPadding(0, MusicUi.dp(ctx, 16), 0, 0);
            box.addView(none, MusicUi.wrap());
            return;
        }
        TextView hint = MusicUi.text(ctx, "Drag the handle to reorder", 11, HudKit.TEXT_DIM);
        hint.setPadding(0, MusicUi.dp(ctx, 12), 0, MusicUi.dp(ctx, 4));
        box.addView(hint, MusicUi.wrap());
        final LinearLayout rows = MusicUi.column(ctx);
        for (int i = 0; i < openTracks.size(); i++) rows.addView(trackRow(name, rows, i), MusicUi.lp(ViewGroup.LayoutParams.MATCH_PARENT, rowH, 0f));
        box.addView(rows, MusicUi.wrap());
    }

    private TextView action(String label, boolean lit, View.OnClickListener l) {
        TextView t = MusicUi.button(ctx, label, lit);
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams actionParams() {
        LinearLayout.LayoutParams p = MusicUi.lp(0, MusicUi.dp(ctx, 44), 1f);
        p.leftMargin = MusicUi.dp(ctx, 3);
        p.rightMargin = MusicUi.dp(ctx, 3);
        return p;
    }

    private View trackRow(final String group, final LinearLayout rows, final int index) {
        final MusicTrack t = openTracks.get(index);
        final LinearLayout row = MusicUi.row(ctx);
        TextView handle = MusicUi.text(ctx, "=", 22, HudKit.CYAN);
        handle.setGravity(Gravity.CENTER);
        handle.setContentDescription("Drag to reorder " + t.title);
        row.addView(handle, new LinearLayout.LayoutParams(MusicUi.dp(ctx, 44), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout col = MusicUi.column(ctx);
        TextView title = MusicUi.text(ctx, t.title, 16, HudKit.TEXT);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView sub = MusicUi.text(ctx, t.artist, 12, HudKit.TEXT_DIM);
        sub.setSingleLine(true);
        col.addView(title, MusicUi.wrap());
        col.addView(sub, MusicUi.wrap());
        row.addView(col, MusicUi.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView remove = MusicUi.text(ctx, "x", 20, HudKit.TEXT_DIM);
        remove.setGravity(Gravity.CENTER);
        remove.setContentDescription("Remove " + t.title);
        remove.setOnClickListener(v -> {
            Playlists.remove(ctx, group, Collections.singletonList(t));
            refresh();
        });
        row.addView(remove, new LinearLayout.LayoutParams(MusicUi.dp(ctx, 44), ViewGroup.LayoutParams.MATCH_PARENT));
        row.setClickable(true);
        row.setOnClickListener(v -> MusicApi.playAt(ctx, new ArrayList<>(openTracks), index, false, group));

        handle.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private int target;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        target = index;
                        dragging = true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        row.setElevation(MusicUi.dp(ctx, 8));
                        row.setBackgroundColor(HudKit.withAlpha(HudKit.CYAN, 50));
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - downY;
                        int max = openTracks.size() - 1;
                        target = Math.max(0, Math.min(max, index + Math.round(dy / rowH)));
                        row.setTranslationY(Math.max(-index * (float) rowH, Math.min((max - index) * (float) rowH, dy)));
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        dragging = false;
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        row.setTranslationY(0);
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && target != index) {
                            Playlists.move(ctx, group, index, target);
                        }
                        refresh();
                        return true;
                    default:
                        return true;
                }
            }
        });
        return row;
    }

    // ------------------------------------------------------------------ dialogs

    private interface NameDone {
        void done(String name);
    }

    private void askName(String title, String current, NameDone then) {
        final EditText in = new EditText(ctx);
        in.setSingleLine(true);
        in.setText(current);
        in.setSelection(current.length());
        new AlertDialog.Builder(ctx).setTitle(title).setView(in)
                .setPositiveButton("OK", (d, w) -> {
                    List<String> others = new ArrayList<>(Playlists.names(ctx));
                    others.remove(current);
                    String name = MusicUiLogic.cleanGroupName(in.getText().toString(), others);
                    if (name == null) Toast.makeText(ctx, "That name is empty or already used", Toast.LENGTH_SHORT).show();
                    else then.done(name);
                }).setNegativeButton("Cancel", null).show();
    }

    private void confirmDelete(final String name) {
        new AlertDialog.Builder(ctx).setTitle("Delete " + name + "?")
                .setMessage("The group is removed. Your songs stay on the phone.")
                .setPositiveButton("Delete", (d, w) -> {
                    Playlists.delete(ctx, name);
                    open = null;
                    refresh();
                }).setNegativeButton("Keep", null).show();
    }
}
