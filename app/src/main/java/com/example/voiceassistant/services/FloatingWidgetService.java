package com.example.voiceassistant.services;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;

/** Draggable mascot bubble shown over other apps. Tap: talk / cancel. Long-press: open the app. Snaps to the nearest screen edge after a drag. */
public class FloatingWidgetService extends Service {
    private static final String TAG = "FloatingWidgetService";
    private static final long HIDE_TEXT_DELAY_MS = 8000;

    private WindowManager windowManager;
    private View floatingView;
    private WindowManager.LayoutParams params;
    private View floatingButton;
    private View buddyBubble;
    private View hudBubble;
    private final Runnable lookChanged = this::applyLook;
    private boolean snappedRight;
    private TextView floatingTranscriptText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideText = () -> {
        if (floatingTranscriptText != null) floatingTranscriptText.setVisibility(View.GONE);
        if (floatingView != null && snappedRight) floatingView.post(this::stickRight);
    };

    private final BroadcastReceiver uiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String transcript = intent.getStringExtra(VoiceAssistantService.EXTRA_TRANSCRIPT);
            String response = intent.getStringExtra(VoiceAssistantService.EXTRA_RESPONSE);
            if (response != null && !response.isEmpty()) {
                showText(getString(R.string.bubble_assistant, response));
            } else if (transcript != null && !transcript.isEmpty()) {
                showText(getString(R.string.bubble_user, transcript));
            }
            if (floatingView != null) {
                floatingView.setVisibility(com.example.voiceassistant.features.payguard.PayGuard.isStepping() ? View.GONE : View.VISIBLE);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_widget, null);
        buddyBubble = floatingView.findViewById(R.id.floating_button);
        hudBubble = floatingView.findViewById(R.id.floating_button_hud);
        applyLook();
        floatingTranscriptText = floatingView.findViewById(R.id.floating_transcript_text);

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 0;
        params.y = 200;

        attachTouchHandling();
        if (com.example.voiceassistant.features.payguard.PayGuard.isStepping()) floatingView.setVisibility(View.GONE);

        try {
            windowManager.addView(floatingView, params);
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not add overlay: " + e.getMessage());
            floatingView = null;
            stopSelf();
            return;
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(uiReceiver,
                new IntentFilter(VoiceAssistantService.ACTION_UPDATE_UI));
        com.example.voiceassistant.features.hud.HudLook.addListener(lookChanged);
        handler.postDelayed(hideText, HIDE_TEXT_DELAY_MS);
    }

    /** HUD look shows the mini core + ring; the buddy look keeps the mascot. Called at start and live when the look changes. */
    private void applyLook() {
        try {
            if (buddyBubble == null || hudBubble == null) return;
            boolean hud = com.example.voiceassistant.features.hud.HudLook.isHud(this);
            if (hud) {
                java.util.List<String> ww = com.example.voiceassistant.utils.ConfigManager.getWakeWords(this);
                com.example.voiceassistant.features.hud.HudBubbleView hb = (com.example.voiceassistant.features.hud.HudBubbleView) hudBubble;
                hb.setTamil(com.example.voiceassistant.utils.ConfigManager.isTamilReplies(this));
                if (!ww.isEmpty()) hb.setWakeWord(ww.get(0));
            }
            buddyBubble.setVisibility(hud ? View.GONE : View.VISIBLE);
            hudBubble.setVisibility(hud ? View.VISIBLE : View.GONE);
            View now = hud ? hudBubble : buddyBubble;
            if (floatingButton != null && floatingButton != now) floatingButton.setOnTouchListener(null);
            floatingButton = now;
            if (params != null) attachTouchHandling();
        } catch (RuntimeException e) {
            Log.w(TAG, "look not applied: " + e.getMessage());
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachTouchHandling() {
        int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        long longPressTimeout = ViewConfiguration.getLongPressTimeout();
        floatingButton.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean moved;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        downTime = event.getEventTime();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) moved = true;
                        if (moved) {
                            params.x = initialX + dx;
                            params.y = initialY + dy;
                            try {
                                windowManager.updateViewLayout(floatingView, params);
                            } catch (RuntimeException ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            snapToEdge();
                        } else {
                            if (event.getEventTime() - downTime >= longPressTimeout) {
                                openApp();
                            } else {
                                v.performClick();
                                onBubbleTapped();
                            }
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void onBubbleTapped() {
        if (!VoiceAssistantService.start(this, VoiceAssistantService.ACTION_TOGGLE)) {
            showText(getString(R.string.open_app_to_start));
        }
    }

    private int screenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    /** Where the bubble sits: the text goes on the inner side so it never runs off the screen. */
    private void placeText() {
        try {
            if (!(floatingView instanceof android.view.ViewGroup) || floatingTranscriptText == null) return;
            android.view.ViewGroup row = (android.view.ViewGroup) floatingView;
            int want = snappedRight ? 0 : 1;
            if (row.indexOfChild(floatingTranscriptText) != want) {
                row.removeView(floatingTranscriptText);
                row.addView(floatingTranscriptText, want);
            }
            if (snappedRight) {
                floatingView.post(this::stickRight);
            }
        } catch (RuntimeException ignored) {
        }
    }

    /** Keeps a right-edge bubble against the edge when the text makes the window wider or narrower. */
    private void stickRight() {
        try {
            if (floatingView == null || !snappedRight) return;
            params.x = Math.max(0, screenWidth() - floatingView.getWidth());
            windowManager.updateViewLayout(floatingView, params);
        } catch (RuntimeException ignored) {
        }
    }

    /** After a drag: glide to the nearest left or right edge, keeping the bubble fully on screen. */
    private void snapToEdge() {
        try {
            int w = floatingView.getWidth();
            int h = floatingView.getHeight();
            int screenW = screenWidth();
            int screenH = getResources().getDisplayMetrics().heightPixels;
            boolean right = params.x + w / 2 > screenW / 2;
            snappedRight = right;
            placeText();
            int targetX = right ? Math.max(0, screenW - floatingView.getWidth()) : 0;
            int fromX = params.x;
            params.y = Math.max(0, Math.min(params.y, Math.max(0, screenH - h)));
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(fromX, targetX);
            va.setDuration(180L);
            va.setInterpolator(new android.view.animation.DecelerateInterpolator());
            va.addUpdateListener(a -> {
                if (floatingView == null) return;
                params.x = (Integer) a.getAnimatedValue();
                try {
                    windowManager.updateViewLayout(floatingView, params);
                } catch (RuntimeException ignored) {
                }
            });
            va.start();
        } catch (RuntimeException ignored) {
        }
    }

    private void openApp() {
        Intent intent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    private void showText(String text) {
        if (floatingTranscriptText == null) return;
        floatingTranscriptText.setText(text);
        floatingTranscriptText.setVisibility(View.VISIBLE);
        placeText();
        handler.removeCallbacks(hideText);
        handler.postDelayed(hideText, HIDE_TEXT_DELAY_MS);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Not sticky: VoiceAssistantService restarts the bubble when it runs.
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        com.example.voiceassistant.features.hud.HudLook.removeListener(lookChanged);
        LocalBroadcastManager.getInstance(this).unregisterReceiver(uiReceiver);
        if (floatingView != null && windowManager != null) {
            try {
                windowManager.removeView(floatingView);
            } catch (RuntimeException ignored) {
            }
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
