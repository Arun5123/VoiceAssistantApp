package com.example.voiceassistant.features.photos;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.util.Size;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The photos a search found, as a grid of thumbnails; tapping one opens it in the gallery. */
public class PhotoGridActivity extends Activity {
    static final String EXTRA_IDS = "ids";
    static final String EXTRA_TITLE = "title";
    private final ExecutorService loader = Executors.newFixedThreadPool(2);

    /** Opens the grid for these photos; false when Android refused (e.g. behind the lock screen). */
    static boolean open(android.content.Context context, long[] ids, String title) {
        Intent grid = new Intent(context, PhotoGridActivity.class)
                .putExtra(EXTRA_IDS, ids)
                .putExtra(EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(grid);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long[] ids = getIntent().getLongArrayExtra(EXTRA_IDS);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (title != null) setTitle(title);
        if (ids == null) ids = new long[0];
        if (ids.length == 0) {
            // Never a blank screen: say so plainly (HudSkin styles the text).
            android.widget.TextView none = new android.widget.TextView(this);
            boolean ta = com.example.voiceassistant.utils.ConfigManager.isTamilReplies(this);
            none.setText(ta ? "காட்ட புகைப்படம் எதுவும் இல்லை." : "No photos to show.");
            none.setTextSize(17);
            int pad = Math.round(24 * getResources().getDisplayMetrics().density);
            none.setPadding(pad, pad, pad, pad);
            setContentView(none);
            return;
        }

        int columns = 3;
        int size = getResources().getDisplayMetrics().widthPixels / columns;
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(columns);
        for (long id : ids) {
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setPadding(2, 2, 2, 2);
            v.setContentDescription("Photo");
            v.setLayoutParams(new ViewGroup.LayoutParams(size, size));
            v.setOnClickListener(x -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, PhotoLibrary.uri(id))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                } catch (android.content.ActivityNotFoundException e) {
                    Toast.makeText(this, "No gallery app to open it", Toast.LENGTH_SHORT).show();
                }
            });
            grid.addView(v);
            loader.execute(() -> {
                Bitmap thumb = thumbnail(id, size);
                if (thumb != null) runOnUiThread(() -> v.setImageBitmap(thumb));
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);
        setContentView(scroll);
    }

    private Bitmap thumbnail(long id, int size) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return getContentResolver().loadThumbnail(PhotoLibrary.uri(id), new Size(size, size), null);
            }
            //noinspection deprecation
            return android.provider.MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(), id,
                    android.provider.MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected void onDestroy() {
        loader.shutdownNow();
        super.onDestroy();
    }
}
