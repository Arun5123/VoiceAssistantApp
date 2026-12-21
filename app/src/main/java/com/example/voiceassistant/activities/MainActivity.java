package com.example.voiceassistant.activities;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.voiceassistant.R;
import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.assist.GreetingFlow;
import com.example.voiceassistant.assist.InboxStore;
import com.example.voiceassistant.features.help.CapabilitiesActivity;
import com.example.voiceassistant.features.help.DashStatus;
import com.example.voiceassistant.features.help.StatusModel;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.BatteryHelper;
import com.example.voiceassistant.utils.ConfigManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private TextView statusText;
    private TextView wakeWordStatusText;
    private TextView liveText;
    private TextView greetingText;
    private TextView dateText;
    private TextView inboxText;
    private LinearLayout chatList;
    private ScrollView mainScroll;
    /** What the chat shows (count + newest line), so a full log of 30 lines still refreshes. */
    private String shownChat;
    private static final String STATE_PERMISSIONS_REQUESTED = "permissions_requested";
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    /** A quick-action command waiting for the assistant to finish starting. */
    private Runnable pendingQuick;
    private TextView permissionBanner;
    private TextView overlayBanner;
    private TextView notificationBanner;
    private Button toggleListeningButton;
    private boolean permissionsRequested;

    private final BroadcastReceiver uiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Partial speech shows live under the chat; finished lines come from the log.
            String transcript = intent.getStringExtra(VoiceAssistantService.EXTRA_TRANSCRIPT);
            liveText.setText(VoiceAssistantService.getState() == VoiceAssistantService.State.LISTENING && transcript != null
                    ? "🎙 " + transcript : "");
            renderChat();
            updateStatus();
        }
    };

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), this::onPermissionsResult);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        try {
            View scroll = findViewById(R.id.main_scroll);
            if (scroll != null) scroll.setBackground(new com.example.voiceassistant.features.hudkit.HudBackdrop(getResources().getDisplayMetrics().density));
        } catch (RuntimeException e) {
            Log.w("MainActivity", "backdrop: " + e.getClass().getSimpleName());
        }
        com.example.voiceassistant.features.particles.ParticleFaceView orb = findViewById(R.id.particle_face);
        if (orb != null) {
            orb.setLabelView(findViewById(R.id.listenviz_label));
            orb.setTamil(ConfigManager.isTamilReplies(this));
            java.util.List<String> ww = ConfigManager.getWakeWords(this);
            if (!ww.isEmpty()) orb.setWakeWord(ww.get(0));
            orb.setOnTalk(() -> findViewById(R.id.talk_button).performClick());
        }

        bindHud();
        statusText = findViewById(R.id.service_status_text);
        wakeWordStatusText = findViewById(R.id.wake_word_status_text);
        liveText = findViewById(R.id.live_text);
        greetingText = findViewById(R.id.greeting_text);
        dateText = findViewById(R.id.date_text);
        inboxText = findViewById(R.id.inbox_text);
        chatList = findViewById(R.id.chat_list);
        mainScroll = findViewById(R.id.main_scroll);
        findViewById(R.id.inbox_card).setOnClickListener(v -> startActivity(new Intent(this, InboxActivity.class)));
        TextView capabilitiesToggle = findViewById(R.id.capabilities_toggle);
        View capabilities = findViewById(R.id.capabilities_text);
        capabilitiesToggle.setOnClickListener(v -> {
            boolean show = capabilities.getVisibility() != View.VISIBLE;
            capabilities.setVisibility(show ? View.VISIBLE : View.GONE);
            capabilitiesToggle.setText(show ? R.string.capabilities_hide : R.string.capabilities_show);
        });
        addQuickActions();
        permissionBanner = findViewById(R.id.permission_banner);
        overlayBanner = findViewById(R.id.overlay_banner);
        notificationBanner = findViewById(R.id.notification_banner);
        notificationBanner.setOnClickListener(v -> safeStart(NotificationReaderService.settingsIntent()));
        addSurvivalBanner();
        addMiniPlayer();
        toggleListeningButton = findViewById(R.id.toggle_listening_button);
        Button talkButton = findViewById(R.id.talk_button);
        Button settingsButton = findViewById(R.id.settings_button);

        settingsButton.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        overlayBanner.setOnClickListener(v -> startActivity(new Intent(this, PermissionActivity.class)));
        permissionBanner.setOnClickListener(v -> requestPermissionsOrOpenSettings());

        talkButton.setOnClickListener(v -> {
            if (!hasMicPermission()) {
                requestPermissionsOrOpenSettings();
                return;
            }
            startAssistant(VoiceAssistantService.ACTION_TOGGLE);
        });
        toggleListeningButton.setOnClickListener(v -> {
            if (!hasMicPermission()) {
                requestPermissionsOrOpenSettings();
            } else if (!VoiceAssistantService.isRunning()) {
                startAssistant(null);
            } else {
                startAssistant(VoiceAssistantService.ACTION_PAUSE_RESUME);
            }
        });

        if (savedInstanceState != null) {
            permissionsRequested = savedInstanceState.getBoolean(STATE_PERMISSIONS_REQUESTED);
        }
        if (savedInstanceState == null) {
            List<String> missing = missingPermissions();
            if (!missing.isEmpty()) {
                permissionLauncher.launch(missing.toArray(new String[0]));
            }
        }
    }

    /** Wires the HUD hero and its mic button; both tap the talk button. */
    private void bindHud() {
        com.example.voiceassistant.features.hud.HudView hud = findViewById(R.id.hud_view);
        com.example.voiceassistant.features.hud.HudMicView mic = findViewById(R.id.hud_mic);
        if (hud == null || mic == null) return;
        java.util.List<String> ww = ConfigManager.getWakeWords(this);
        mic.bind(hud, ConfigManager.isTamilReplies(this), ww.isEmpty() ? null : ww.get(0));
        Runnable talk = () -> findViewById(R.id.talk_button).performClick();
        hud.setOnTalk(talk);
        mic.setOnClickListener(v -> talk.run());
    }

    /** Technical HUD (default) or the friendly particle buddy, from the Look setting. */
    private void applyLook() {
        boolean hud = com.example.voiceassistant.features.hud.HudLook.isHud(this);
        View hudGroup = findViewById(R.id.hud_group);
        View buddy = findViewById(R.id.buddy_panel);
        View talk = findViewById(R.id.talk_button);
        if (hudGroup != null) hudGroup.setVisibility(hud ? View.VISIBLE : View.GONE);
        if (buddy != null) buddy.setVisibility(hud ? View.GONE : View.VISIBLE);
        if (talk != null) talk.setVisibility(hud ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyLook();
        LocalBroadcastManager.getInstance(this).registerReceiver(uiReceiver,
                new IntentFilter(VoiceAssistantService.ACTION_UPDATE_UI));
        ConfigManager.markAppOpened(this);
        // Why did Jarvis stop? Android's record is read now, then the "stopped by Samsung at ..." banner is shown.
        com.example.voiceassistant.features.survival.Survival.recordExitsAsync(this, () -> runOnUiThread(this::updateSurvivalBanner));
        renderGreeting();
        renderInbox();
        renderChat();

        if (hasMicPermission() && !VoiceAssistantService.isRunning() && ConfigManager.isAssistantEnabled(this)) {
            startAssistant(null);
        }
        // Once, after the mic is granted: the "Keep Jarvis listening" checklist (battery, Samsung's Never sleeping
        // apps, "pause app activity if unused", notifications), before Samsung first puts Jarvis to sleep. Its first
        // row is the battery question, so the single battery dialog is used up here and never shown on top of it.
        if (com.example.voiceassistant.features.survival.Survival.takeWizardOffer(this)) {
            BatteryHelper.shouldAskOnce(this);
            startActivity(new Intent(this, com.example.voiceassistant.features.survival.SurvivalWizardActivity.class));
        } else if (com.example.voiceassistant.features.perms.PermStatus.offerIfDue(this)) {
            // The Permissions centre opened by itself (first run, or a chosen item is off; at most once a day).
            Log.i("MainActivity", "permissions centre offered");
        } else if (hasMicPermission() && BatteryHelper.shouldAskOnce(this)) {
            // Once: ask to be left out of battery optimisation, so Jarvis isn't put to sleep.
            try {
                startActivity(BatteryHelper.requestIntent(this));
            } catch (ActivityNotFoundException e) {
                Log.w("MainActivity", "No battery optimisation screen");
            }
        }
        // First open of the day: Jarvis greets, asks how you are and says the day's Thirukkural.
        // Not while Jarvis is mid-conversation: TOGGLE would cut it off (and the day's greeting would be lost).
        VoiceAssistantService.State now = VoiceAssistantService.getState();
        boolean talking = now == VoiceAssistantService.State.LISTENING || now == VoiceAssistantService.State.BUSY;
        if (hasMicPermission() && ConfigManager.isAssistantEnabled(this) && !talking && GreetingFlow.greetOnOpen(this)) {
            startAssistant(VoiceAssistantService.ACTION_TOGGLE);
        }
        updateStatus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(uiReceiver);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        // After a rotation, a tap on the banner still knows the dialog was already shown.
        outState.putBoolean(STATE_PERMISSIONS_REQUESTED, permissionsRequested);
    }

    @Override
    protected void onDestroy() {
        if (pendingQuick != null) handler.removeCallbacks(pendingQuick);
        pendingQuick = null;
        super.onDestroy();
    }

    private TextView survivalBanner;

    /** "Stopped by Samsung at 14:10, tap to fix": added in code beside the other banners; opens the setup checklist. */
    private void addSurvivalBanner() {
        ViewGroup parent = (ViewGroup) permissionBanner.getParent();
        survivalBanner = new TextView(this, null, 0, R.style.Banner);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * getResources().getDisplayMetrics().density);
        survivalBanner.setLayoutParams(lp);
        survivalBanner.setOnClickListener(v -> {
            survivalBanner.setVisibility(View.GONE);
            startActivity(new Intent(this, com.example.voiceassistant.features.survival.SurvivalWizardActivity.class));
        });
        parent.addView(survivalBanner, parent.indexOfChild(permissionBanner));
    }

    /** Batch 18: the music mini bar above the banners; hides itself when nothing is queued. */
    private void addMiniPlayer() {
        try {
            ViewGroup parent = (ViewGroup) permissionBanner.getParent();
            com.example.voiceassistant.features.musicui.MiniPlayerView mini = new com.example.voiceassistant.features.musicui.MiniPlayerView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(12 * getResources().getDisplayMetrics().density);
            parent.addView(mini, parent.indexOfChild(permissionBanner), lp);
        } catch (RuntimeException e) {
            android.util.Log.w("MainActivity", "mini player not added", e);
        }
    }

    private void updateSurvivalBanner() {
        if (survivalBanner == null || isFinishing() || isDestroyed()) return;
        String text = com.example.voiceassistant.features.survival.Survival.bannerText(this, ConfigManager.isTamilReplies(this));
        survivalBanner.setText(text == null ? "" : text);
        survivalBanner.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private void safeStart(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w("MainActivity", "Can't open " + intent.getAction() + ": " + e.getMessage());
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
        }
    }

    private void renderGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int greeting = hour < 12 ? R.string.greeting_morning : hour < 17 ? R.string.greeting_afternoon : R.string.greeting_evening;
        String name = ConfigManager.getOwnerName(this);
        greetingText.setText(getString(greeting) + (name.isEmpty() ? "" : ", " + name) + " 👋");
        dateText.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new Date()));
    }

    private void renderInbox() {
        int unread = InboxStore.unreadCount(this);
        inboxText.setText(unread > 0 ? getString(R.string.inbox_card_unread, unread) : getString(R.string.inbox_card_empty));
    }

    /** Chat bubbles: the user's words on the right, Jarvis's replies on the left. */
    private void renderChat() {
        List<ConversationLog.Line> lines = ConversationLog.lines(this);
        String key = chatKey(lines);
        if (key.equals(shownChat)) return;
        shownChat = key;
        chatList.removeAllViews();
        if (lines.isEmpty()) {
            TextView hint = bubble(getString(R.string.chat_empty), false);
            chatList.addView(hint);
            return;
        }
        for (ConversationLog.Line line : lines.subList(Math.max(0, lines.size() - 12), lines.size())) {
            chatList.addView(bubble(line.text, line.fromUser));
        }
    }

    /** Changes whenever a line is added, even once the log is full and its size stays 30. */
    static String chatKey(List<ConversationLog.Line> lines) {
        if (lines.isEmpty()) return "0";
        ConversationLog.Line last = lines.get(lines.size() - 1);
        return lines.size() + "|" + last.time + "|" + last.fromUser + "|" + last.text.hashCode();
    }

    private TextView bubble(String text, boolean fromUser) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(16);
        t.setLineSpacing(0f, 1.12f);
        t.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.82f));
        t.setTextColor(ContextCompat.getColor(this, R.color.text_primary_dark));
        t.setBackgroundResource(fromUser ? R.drawable.bubble_user : R.drawable.bubble_jarvis);
        int pad = Math.round(10 * getResources().getDisplayMetrics().density);
        t.setPadding(pad + pad / 2, pad, pad + pad / 2, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = fromUser ? Gravity.END : Gravity.START;
        lp.topMargin = pad / 2;
        lp.bottomMargin = pad / 2;
        if (fromUser) lp.leftMargin = pad * 5;
        else lp.rightMargin = pad * 5;
        t.setLayoutParams(lp);
        return t;
    }

    /** One-tap chips that ask Jarvis something without speaking. */
    private void addQuickActions() {
        LinearLayout row = findViewById(R.id.quick_actions);
        int[][] actions = {
                {R.string.quick_briefing, R.string.quick_briefing_cmd},
                {R.string.quick_news, R.string.quick_news_cmd}, {R.string.quick_weather, R.string.quick_weather_cmd},
                {R.string.quick_notifications, R.string.quick_notifications_cmd}, {R.string.quick_email, R.string.quick_email_cmd},
                {R.string.quick_today, R.string.quick_today_cmd}, {R.string.quick_joke, R.string.quick_joke_cmd},
                {R.string.quick_rahu, R.string.quick_rahu_cmd},
                {R.string.quick_scan, R.string.quick_scan_cmd}, {R.string.quick_shopping, R.string.quick_shopping_cmd}};
        boolean ta = ConfigManager.isTamilReplies(this);
        addTile(row, ta ? "📞 போன்" : "📞 Phone", () -> safeStart(new Intent(this, com.example.voiceassistant.features.dialer.DialerActivity.class)));
        addTile(row, ta ? "🎵 இசை" : "🎵 Music", () -> safeStart(new Intent(this, com.example.voiceassistant.features.musicui.MusicPlayerActivity.class))); // batch 18 player
        addTile(row, ta ? "⚙️ அழைப்புகள்" : "⚙️ Calls", () -> safeStart(new Intent(this, com.example.voiceassistant.features.callanswer.CallSettingsActivity.class)));
        addTile(row, ta ? "🌍 உலகம்" : "🌍 Know your world", () -> safeStart(new Intent(this, com.example.voiceassistant.features.world.WorldActivity.class)));
        addTile(row, ta ? "💸 பில்கள்" : "💸 Bills", () -> runQuick("any pending bills"));
        addTile(row, ta ? "📦 டெலிவரி" : "📦 Deliveries", () -> runQuick("any deliveries today"));
        addTile(row, ta ? "❓ நான் என்ன செய்வேன்" : "❓ What I can do", () -> safeStart(CapabilitiesActivity.intent(this)));
        for (int[] a : actions) {
            Button chip = new Button(this);
            chip.setText(a[0]);
            chip.setAllCaps(false);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary_dark));
            chip.setBackgroundResource(R.drawable.chip_bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(8 * getResources().getDisplayMetrics().density);
            chip.setLayoutParams(lp);
            String command = getString(a[1]);
            chip.setOnClickListener(v -> runQuick(command));
            row.addView(chip);
        }
    }

    private void addTile(LinearLayout row, String label, Runnable action) {
        Button chip = new Button(this);
        chip.setText(label);
        chip.setAllCaps(false);
        chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary_dark));
        chip.setBackgroundResource(R.drawable.chip_bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(8 * getResources().getDisplayMetrics().density);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> action.run());
        row.addView(chip);
    }

    private static final String GLANCE_PREFS = "dashboard_prefs";
    private static final String GLANCE_OPEN = "glance_open";

    private boolean glanceOpen() {
        try {
            return getSharedPreferences(GLANCE_PREFS, MODE_PRIVATE).getBoolean(GLANCE_OPEN, true);
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** The "At a glance" card: one row per switch with an ON/OFF chip (colour and words), a one-line detail and a tap that opens the place to change it. */
    private void renderGlance() {
        LinearLayout rows = findViewById(R.id.glance_rows);
        TextView badge = findViewById(R.id.glance_badge);
        TextView chevron = findViewById(R.id.glance_chevron);
        TextView title = findViewById(R.id.glance_title);
        View header = findViewById(R.id.glance_header);
        if (rows == null || badge == null) return;
        boolean ta = ConfigManager.isTamilReplies(this);
        List<StatusModel.Item> items = DashStatus.read(this);
        int needs = StatusModel.needsCount(items);
        title.setText(ta ? "ஒரே பார்வையில்" : "At a glance");
        badge.setText(StatusModel.badge(needs, ta));
        badge.setTextColor(ContextCompat.getColor(this, needs > 0 ? R.color.danger : R.color.status_active));
        if (needs > 0) badge.setCompoundDrawablesWithIntrinsicBounds(R.drawable.glance_dot, 0, 0, 0);
        else badge.setCompoundDrawables(null, null, null, null);
        badge.setCompoundDrawablePadding(Math.round(6 * getResources().getDisplayMetrics().density));
        boolean open = glanceOpen();
        chevron.setText(open ? "▴" : "▾");
        badge.setOnClickListener(v -> {
            if (needs > 0) safeStart(com.example.voiceassistant.features.perms.PermissionsActivity.intent(this));
            else header.performClick();
        });
        header.setOnClickListener(v -> {
            try {
                getSharedPreferences(GLANCE_PREFS, MODE_PRIVATE).edit().putBoolean(GLANCE_OPEN, !glanceOpen()).apply();
            } catch (RuntimeException e) {
                Log.w("MainActivity", "glance state not saved");
            }
            renderGlance();
        });
        rows.removeAllViews();
        rows.setVisibility(open ? View.VISIBLE : View.GONE);
        if (!open) return;
        float d = getResources().getDisplayMetrics().density;
        for (StatusModel.Item item : items) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(Math.round(56 * d));
            r.setPadding(Math.round(16 * d), Math.round(6 * d), Math.round(16 * d), Math.round(6 * d));
            r.setBackgroundResource(selectableBackground());
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = new TextView(this);
            t.setText(item.title(ta));
            t.setTextSize(15);
            t.setTextColor(ContextCompat.getColor(this, R.color.text_primary_dark));
            TextView dt = new TextView(this);
            dt.setText(item.detail(ta));
            dt.setTextSize(12.5f);
            dt.setTextColor(ContextCompat.getColor(this, R.color.text_secondary_dark));
            texts.addView(t);
            texts.addView(dt);
            TextView chip = new TextView(this);
            chip.setText(item.on ? (ta ? "ஆன்" : "ON") : (ta ? "ஆஃப்" : "OFF"));
            chip.setTextSize(12);
            chip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary_dark));
            chip.setBackgroundResource(item.on ? R.drawable.chip_on : item.needsYou() ? R.drawable.chip_off_needed : R.drawable.chip_off);
            chip.setGravity(Gravity.CENTER);
            chip.setMinWidth(Math.round(52 * d));
            chip.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Math.round(10 * d);
            chip.setLayoutParams(clp);
            r.addView(texts);
            r.addView(chip);
            r.setOnClickListener(v -> onGlanceTap(item, ta));
            rows.addView(r);
        }
    }

    private int selectableBackground() {
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return tv.resourceId;
    }

    private void onGlanceTap(StatusModel.Item item, boolean ta) {
        switch (item.key) {
            case CALL_ANSWER:
            case PHONE_APP:
                safeStart(new Intent(this, com.example.voiceassistant.features.callanswer.CallSettingsActivity.class));
                return;
            case SCREEN:
                if (com.example.voiceassistant.features.perms.SecureGrant.enableAccessibility(this)) {
                    Toast.makeText(this, ta ? "திரை வாசிப்பு ஆன்" : "Screen reading is on", Toast.LENGTH_SHORT).show();
                    renderGlance();
                    return;
                }
                safeStart(com.example.voiceassistant.services.AssistantAccessibilityService.settingsIntent());
                return;
            case NOTIFS:
                if (com.example.voiceassistant.features.perms.SecureGrant.enableListener(this)) {
                    Toast.makeText(this, ta ? "அறிவிப்பு அணுகல் ஆன்" : "Notification access is on", Toast.LENGTH_SHORT).show();
                    renderGlance();
                    return;
                }
                safeStart(NotificationReaderService.settingsIntent());
                return;
            case WAKE:
                toggleListeningButton.performClick();
                return;
            default: {
                String msg = DashStatus.toggle(this, item.key, ta);
                if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                renderGlance();
            }
        }
    }

    private void runQuick(String command) {
        if (!hasMicPermission()) {
            requestPermissionsOrOpenSettings();
            return;
        }
        if (pendingQuick != null) handler.removeCallbacks(pendingQuick);
        pendingQuick = null;
        if (VoiceAssistantService.submitText(command)) return;
        // Jarvis is asleep: wake it and run the command once it is ready, instead of dropping it.
        startAssistant(null);
        Toast.makeText(this, R.string.quick_starting, Toast.LENGTH_SHORT).show();
        final int[] tries = {0};
        pendingQuick = new Runnable() {
            @Override
            public void run() {
                if (VoiceAssistantService.submitText(command) || ++tries[0] >= 10) {
                    pendingQuick = null;
                    return;
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.postDelayed(pendingQuick, 500);
    }

    private void startAssistant(String action) {
        if (!VoiceAssistantService.start(this, action)) {
            Toast.makeText(this, R.string.service_start_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void updateStatus() {
        List<String> wakeWords = ConfigManager.getWakeWords(this);
        wakeWordStatusText.setText(getString(R.string.wake_word_status,
                wakeWords.isEmpty() ? "—" : String.join(" / ", wakeWords)));

        VoiceAssistantService.State state = VoiceAssistantService.getState();
        String label;
        int color;
        switch (state) {
            case WAKE:
                label = getString(R.string.state_wake, wakeWords.isEmpty() ? "" : wakeWords.get(0));
                color = R.color.status_active;
                break;
            case LISTENING: label = getString(R.string.state_listening); color = R.color.state_listening; break;
            case BUSY: label = getString(R.string.state_busy); color = R.color.state_busy; break;
            case IDLE: label = getString(R.string.state_idle); color = R.color.status_active; break;
            case PAUSED: label = getString(R.string.state_paused); color = R.color.status_inactive; break;
            default: label = getString(R.string.state_stopped); color = R.color.status_inactive;
        }
        statusText.setText(getString(R.string.status_format, label));
        statusText.setTextColor(ContextCompat.getColor(this, color));

        if (!VoiceAssistantService.isRunning()) toggleListeningButton.setText(R.string.start_button);
        else if (state == VoiceAssistantService.State.PAUSED) toggleListeningButton.setText(R.string.resume_button);
        else toggleListeningButton.setText(R.string.pause_button);

        permissionBanner.setVisibility(hasMicPermission() ? View.GONE : View.VISIBLE);
        if (hasMicPermission()) {
            permissionBanner.setText(R.string.permissions_granted);
        } else {
            // First-time users (permissionsRequested is false) see a rationale message
            // Users who explicitly denied with "Don't ask again" see the denied forever message
            List<String> missing = missingPermissions();
            if (!permissionsRequested || missing.isEmpty()) {
                // Edge case: no missing permissions but mic not granted, or first-time user
                permissionBanner.setText(R.string.permissions_missing);
            } else {
                boolean showRationale = false;
                for (String perm : missing) {
                    if (shouldShowRequestPermissionRationale(perm)) {
                        showRationale = true;
                        break;
                    }
                }
                if (showRationale) {
                    permissionBanner.setText(R.string.permissions_missing);
                } else {
                    permissionBanner.setText(R.string.permissions_denied_forever);
                }
            }
        }
        overlayBanner.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        notificationBanner.setVisibility(NotificationReaderService.isEnabled(this) ? View.GONE : View.VISIBLE);
        renderGlance();
    }

    private boolean hasMicPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private List<String> missingPermissions() {
        List<String> wanted = new ArrayList<>();
        wanted.add(Manifest.permission.RECORD_AUDIO);
        wanted.add(Manifest.permission.READ_CONTACTS);
        wanted.add(Manifest.permission.CALL_PHONE);
        wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION); // local weather
        wanted.add(Manifest.permission.READ_CALENDAR);
        wanted.add(Manifest.permission.WRITE_CALENDAR);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        List<String> missing = new ArrayList<>();
        for (String p : wanted) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        return missing;
    }

    private void requestPermissionsOrOpenSettings() {
        // After a second denial Android stops showing the dialog; send the user to app settings if needed.
        if (permissionsRequested) {
            // Only check RECORD_AUDIO for "Don't ask again" - this is the critical permission
            // The original code only checked RECORD_AUDIO, not all permissions
            if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
                return;
            }
        }
        List<String> missing = missingPermissions();
        if (!missing.isEmpty()) permissionLauncher.launch(missing.toArray(new String[0]));
    }

    private void onPermissionsResult(Map<String, Boolean> result) {
        // Remember that we've asked once so a later tap can route to app settings.
        permissionsRequested = true;
        if (hasMicPermission()) {
            startAssistant(null);
            if (!Settings.canDrawOverlays(this) && ConfigManager.isFloatingWidgetEnabled(this)) {
                startActivity(new Intent(this, PermissionActivity.class));
            }
        }
        updateStatus();
    }
}
