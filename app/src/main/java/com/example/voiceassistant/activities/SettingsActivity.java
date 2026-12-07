package com.example.voiceassistant.activities;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.features.ai.AiDownload;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.safety.SafetySettingsActivity;
import com.example.voiceassistant.features.voiceid.AudioTap;
import com.example.voiceassistant.features.voiceid.SpeakerModel;
import com.example.voiceassistant.features.voiceid.VoiceLock;
import com.example.voiceassistant.features.voiceid.VoiceProfile;
import com.example.voiceassistant.receivers.DailyGreetingReceiver;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.BackupManager;
import com.example.voiceassistant.utils.BatteryHelper;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.CrashLog;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends AppCompatActivity {
    private static final int[] LANGUAGE_BUTTONS = {R.id.language_ta_in, R.id.language_en_in, R.id.language_en_us};

    private EditText wakeWordEditText;
    private EditText homeCityEditText;
    private RadioGroup languageGroup;
    private SwitchCompat activeListeningSwitch;
    private SwitchCompat offlineWakeWordSwitch;
    private SwitchCompat bargeInSwitch;
    private SwitchCompat headsetButtonSwitch;
    private SwitchCompat bluetoothVoiceSwitch;
    private SwitchCompat voiceLockSwitch;
    private SwitchCompat announceCallsSwitch;
    private SwitchCompat confirmActionsSwitch;
    private SwitchCompat confirmSmartMatchSwitch;
    private SwitchCompat floatingWidgetSwitch;
    private SwitchCompat startOnBootSwitch;
    private SwitchCompat announceSwitch;
    private SwitchCompat dailyGreetingsSwitch;
    private RadioGroup replyLanguageGroup;
    private SeekBar pitchSeekBar;
    private SeekBar speedSeekBar;
    private Button notificationAccessButton;

    /** "Keep Jarvis listening": opens the battery / Samsung setup checklist. Added in code under the notification access button. */
    /** Batch 12 (decision 17): "What Jarvis remembers" (every store, delete buttons). */
    private void addDataReviewButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "Jarvis நினைவில் வைத்திருப்பவை" : "What Jarvis remembers (view and delete)");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(new Intent(this,
                com.example.voiceassistant.features.datareview.DataReviewActivity.class)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 2);
    }

    /** Batch 14c: "My sheets (Excel)": money and app-usage tables, Save as Excel / Share. */
    private void addSheetsButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "என் தாள்கள் (Excel)" : "My sheets (Excel)");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(com.example.voiceassistant.features.sheets.SheetsActivity.intent(this, 0,
                com.example.voiceassistant.features.sheets.SheetPeriod.THIS_MONTH)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 2);
    }

    /** Batch 14e: "Know your world": breaking news, World / India / Tamil Nadu headlines, markets. */
    private void addWorldButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "உங்கள் உலகம் (செய்திகள்)" : "Know your world (news)");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(com.example.voiceassistant.features.world.WorldActivity.intent(this)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 2);
    }

    /** Batch 14d: "Voice tone": deep / calm / cheerful / soft / fast, male or female (offline voices only), with preview. */
    private void addVoiceToneButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "பேச்சு நிலை மற்றும் குரல்" : "Talk level and voice");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(new Intent(this,
                com.example.voiceassistant.features.voicetone.VoiceToneActivity.class)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 2);
    }

    /** Batch 14h: "Calls": call answering (on/off, who, delay, voice or SMS) and the Jarvis phone app (dialer, make default, switch back). */
    private void addCallsButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "அழைப்புகள்: தானியங்கி பதில், டயலர்" : "Calls: call answering and dialer");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(new Intent(this,
                com.example.voiceassistant.features.callanswer.CallSettingsActivity.class)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 2);
    }

    private void addKeepAliveButton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) notificationAccessButton.getParent();
        Button b = new Button(this);
        b.setText(ConfigManager.isTamilReplies(this) ? "Jarvis-ஐ விழித்திருக்க வைக்கவும்" : "Keep Jarvis listening (battery setup)");
        b.setBackground(notificationAccessButton.getBackground().getConstantState().newDrawable());
        b.setTextColor(notificationAccessButton.getTextColors());
        b.setLayoutParams(new android.view.ViewGroup.MarginLayoutParams((android.view.ViewGroup.MarginLayoutParams) notificationAccessButton.getLayoutParams()));
        b.setOnClickListener(v -> startActivity(new Intent(this,
                com.example.voiceassistant.features.survival.SurvivalWizardActivity.class)));
        parent.addView(b, parent.indexOfChild(notificationAccessButton) + 1);
    }
    private Button accessibilityButton;
    private EditText ownerNameEditText;
    private SwitchCompat callAssistantSwitch;
    private EditText callDelayEditText;
    private Button featurePermissionsButton;
    private Button dndAccessButton;
    private Button writeSettingsButton;
    private Button usageAccessButton;
    private Button exactAlarmsButton;
    private Button batteryButton;

    private final ActivityResultLauncher<String[]> restorePicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) confirmRestore(uri);
            });

    private final ActivityResultLauncher<String[]> featurePermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                updateFeatureAccessButtons();
                if (!missingFeaturePermissions(this).isEmpty()) {
                    Toast.makeText(this, R.string.feature_permissions_partial, Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String[]> callPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (!CallAssistant.hasPermissions(this)) {
                    callAssistantSwitch.setChecked(false);
                    Toast.makeText(this, R.string.call_assistant_permissions, Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        if (savedInstanceState == null && getIntent() != null && getIntent().getBooleanExtra(EXTRA_ASK_BACKUP, false)) {
            getWindow().getDecorView().post(this::askBackupPassword);
        }

        wakeWordEditText = findViewById(R.id.wake_word_edit_text);
        homeCityEditText = findViewById(R.id.home_city_edit_text);
        languageGroup = findViewById(R.id.language_group);
        activeListeningSwitch = findViewById(R.id.active_listening_switch);
        offlineWakeWordSwitch = findViewById(R.id.offline_wake_word_switch);
        bargeInSwitch = findViewById(R.id.barge_in_switch);
        headsetButtonSwitch = findViewById(R.id.headset_button_switch);
        bluetoothVoiceSwitch = findViewById(R.id.bluetooth_voice_switch);
        announceCallsSwitch = findViewById(R.id.announce_calls_switch);
        confirmActionsSwitch = findViewById(R.id.confirm_actions_switch);
        confirmSmartMatchSwitch = findViewById(R.id.confirm_smart_match_switch);
        floatingWidgetSwitch = findViewById(R.id.floating_widget_switch);
        Button lookButton = findViewById(R.id.look_button);
        if (lookButton != null) {
            boolean ta = ConfigManager.isTamilReplies(this);
            lookButton.setText(com.example.voiceassistant.features.hud.HudLook.label(com.example.voiceassistant.features.hud.HudLook.isHud(this), ta));
            lookButton.setOnClickListener(v -> {
                boolean next = !com.example.voiceassistant.features.hud.HudLook.isHud(this);
                com.example.voiceassistant.features.hud.HudLook.set(this, next);
                lookButton.setText(com.example.voiceassistant.features.hud.HudLook.label(next, ta));
            });
        }
        startOnBootSwitch = findViewById(R.id.start_on_boot_switch);
        announceSwitch = findViewById(R.id.announce_switch);
        dailyGreetingsSwitch = findViewById(R.id.daily_greetings_switch);
        replyLanguageGroup = findViewById(R.id.reply_language_group);
        pitchSeekBar = findViewById(R.id.pitch_seekbar);
        speedSeekBar = findViewById(R.id.speed_seekbar);
        notificationAccessButton = findViewById(R.id.notification_access_button);
        accessibilityButton = findViewById(R.id.accessibility_button);
        ownerNameEditText = findViewById(R.id.owner_name_edit_text);
        callAssistantSwitch = findViewById(R.id.call_assistant_switch);
        callDelayEditText = findViewById(R.id.call_delay_edit_text);

        wakeWordEditText.setText(ConfigManager.getWakeWord(this));
        activeListeningSwitch.setChecked(ConfigManager.isActiveListening(this));
        offlineWakeWordSwitch.setChecked(ConfigManager.isOfflineWakeWord(this));
        bargeInSwitch.setChecked(ConfigManager.isBargeIn(this));
        headsetButtonSwitch.setChecked(ConfigManager.isHeadsetButton(this));
        bluetoothVoiceSwitch.setChecked(ConfigManager.isBluetoothVoice(this));
        announceCallsSwitch.setChecked(ConfigManager.isAnnounceCalls(this));
        confirmActionsSwitch.setChecked(ConfigManager.isConfirmActions(this));
        confirmSmartMatchSwitch.setChecked(ConfigManager.isConfirmSmartMatch(this));
        confirmSmartMatchSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked == ConfigManager.isConfirmSmartMatch(this)) return;
            ConfigManager.setConfirmSmartMatch(this, checked);
            Toast.makeText(this, checked
                    ? "Smart-match confirmation ON: will ask \"Did you mean…?\""
                    : "Smart-match confirmation OFF: will proceed directly", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.neural_tts_button).setOnClickListener(v ->
                startActivity(new Intent(this, com.example.voiceassistant.features.tts.TtsVoicesActivity.class)));
        floatingWidgetSwitch.setChecked(ConfigManager.isFloatingWidgetEnabled(this));
        startOnBootSwitch.setChecked(ConfigManager.isStartOnBoot(this));
        homeCityEditText.setText(ConfigManager.getHomeCity(this));
        announceSwitch.setChecked(ConfigManager.isAnnounceNotifications(this));
        ownerNameEditText.setText(ConfigManager.getOwnerName(this));
        callAssistantSwitch.setChecked(ConfigManager.isCallAssistantEnabled(this) && CallAssistant.hasPermissions(this));
        callDelayEditText.setText(String.valueOf(ConfigManager.getCallAssistantDelaySeconds(this)));
        callAssistantSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (checked && !CallAssistant.hasPermissions(this)) {
                callPermissionLauncher.launch(CallAssistant.requiredPermissions());
            }
        });
        dailyGreetingsSwitch.setChecked(ConfigManager.isDailyGreetings(this));
        replyLanguageGroup.check(ConfigManager.isTamilReplies(this) ? R.id.reply_tamil : R.id.reply_english);
        // Seek bars map 0..15 to 0.5x..2.0x.
        pitchSeekBar.setProgress(Math.round((ConfigManager.getTtsPitch(this) - 0.5f) * 10));
        speedSeekBar.setProgress(Math.round((ConfigManager.getTtsRate(this) - 0.5f) * 10));

        notificationAccessButton.setOnClickListener(v -> startActivity(NotificationReaderService.settingsIntent()));
        addKeepAliveButton();
        addDataReviewButton();
        addSheetsButton();
        addVoiceToneButton();
        addWorldButton();
        addCallsButton();
        accessibilityButton.setOnClickListener(v -> startActivity(AssistantAccessibilityService.settingsIntent()));
        findViewById(R.id.test_voice_button).setOnClickListener(v -> {
            saveVoice();
            if (VoiceAssistantService.isRunning()) {
                VoiceAssistantService.announce(getString(R.string.voice_test_phrase));
            } else {
                Toast.makeText(this, R.string.voice_test_needs_service, Toast.LENGTH_SHORT).show();
            }
        });

        String language = ConfigManager.getSttLanguage(this);
        for (int i = 0; i < ConfigManager.SUPPORTED_LANGUAGES.length; i++) {
            if (ConfigManager.SUPPORTED_LANGUAGES[i].equals(language)) languageGroup.check(LANGUAGE_BUTTONS[i]);
        }
        findViewById(R.id.save_button).setOnClickListener(v -> save());
        setUpFeatureSection();
        setUpVoiceLock();
    }

    // ------------------------------------------------------------------ voice lock

    /** "Respond only to my voice" switch (applies at once, so it can always be turned off) and "Learn my voice". */
    private void setUpVoiceLock() {
        voiceLockSwitch = findViewById(R.id.voice_lock_switch);
        voiceLockSwitch.setChecked(ConfigManager.isVoiceLock(this));
        voiceLockSwitch.setOnCheckedChangeListener((button, checked) -> {
            ConfigManager.setVoiceLock(this, checked);
            if (checked && !VoiceLock.isEnrolled(this)) {
                Toast.makeText(this, R.string.voice_lock_needs_voice, Toast.LENGTH_LONG).show();
            }
            updateVoiceLockStatus();
        });
        findViewById(R.id.learn_voice_button).setOnClickListener(v -> {
            if (!VoiceAssistantService.submitText("learn my voice")) {
                Toast.makeText(this, R.string.voice_test_needs_service, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateVoiceLockStatus() {
        VoiceProfile profile = VoiceProfile.load(this);
        StringBuilder status = new StringBuilder();
        if (SpeakerModel.isBroken()) {
            status.append(getString(R.string.voice_lock_status_broken));
        } else if (profile == null) {
            status.append(getString(R.string.voice_lock_status_none));
        } else {
            status.append(getString(R.string.voice_lock_status_learned,
                    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date(profile.created())),
                    profile.phrases()));
        }
        if (!SpeakerModel.isBroken() && !SpeakerModel.isReady(this)) {
            status.append(' ').append(getString(R.string.voice_lock_status_no_model));
        } else if (profile != null && !SpeakerModel.isBroken()) {
            String conversation = AudioTap.state(this);
            if ("on".equals(conversation)) status.append(' ').append(getString(R.string.voice_lock_status_conversation));
            else if (conversation.startsWith("off")) status.append(' ').append(getString(R.string.voice_lock_status_wake_only));
        }
        ((android.widget.TextView) findViewById(R.id.voice_lock_status)).setText(status);
    }

    // ------------------------------------------------------------------ more features

    /** Runtime permissions the feature packages use (each feature also asks or explains on first use). */
    static List<String> featurePermissions() {
        List<String> wanted = new ArrayList<>();
        wanted.add(Manifest.permission.RECORD_AUDIO);          // voice notes
        wanted.add(Manifest.permission.READ_CONTACTS);         // nicknames, birthdays, contact numbers
        wanted.add(Manifest.permission.WRITE_CONTACTS);        // "save a new contact"
        wanted.add(Manifest.permission.READ_CALL_LOG);         // "who called me today", caller's number
        wanted.add(Manifest.permission.READ_PHONE_STATE);      // knowing the phone is ringing
        wanted.add(Manifest.permission.ANSWER_PHONE_CALLS);    // "answer" / "reject" a ringing call
        wanted.add(Manifest.permission.READ_SMS);              // expenses, deliveries and bills from SMS
        wanted.add(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE);  // "photos from last Sunday"
        if (Build.VERSION.SDK_INT >= 33) {
            wanted.add(Manifest.permission.READ_MEDIA_AUDIO);  // "play a happy song" from my phone's songs
        }
        wanted.add(Manifest.permission.CALL_PHONE);            // call back, SOS call
        wanted.add(Manifest.permission.SEND_SMS);              // SOS, find my phone
        wanted.add(Manifest.permission.RECEIVE_SMS);           // find my phone by SMS
        wanted.add(Manifest.permission.READ_CALENDAR);         // daily briefing
        wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        wanted.add(Manifest.permission.ACCESS_FINE_LOCATION);  // where am I, nearby, SOS location, Wi-Fi name
        wanted.add(Manifest.permission.CAMERA);                // QR codes, reading text
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wanted.add(Manifest.permission.ACTIVITY_RECOGNITION); // step count
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            wanted.add(Manifest.permission.BLUETOOTH_CONNECT);    // car Bluetooth reminders and driving mode
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS);   // reminders, rain alerts, radio
        }
        return wanted;
    }

    static List<String> missingFeaturePermissions(Context context) {
        List<String> missing = new ArrayList<>();
        for (String p : featurePermissions()) {
            if (ContextCompat.checkSelfPermission(context, p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        return missing;
    }

    private void setUpFeatureSection() {
        featurePermissionsButton = findViewById(R.id.feature_permissions_button);
        dndAccessButton = findViewById(R.id.dnd_access_button);
        writeSettingsButton = findViewById(R.id.write_settings_button);
        usageAccessButton = findViewById(R.id.usage_access_button);
        exactAlarmsButton = findViewById(R.id.exact_alarms_button);
        batteryButton = findViewById(R.id.battery_button);
        batteryButton.setOnClickListener(v -> open(BatteryHelper.requestIntent(this)));
        findViewById(R.id.call_screening_button).setOnClickListener(v -> {
            Intent i = com.example.voiceassistant.features.callguard.CallGuard.screeningRoleRequest(this);
            if (i != null) startActivityForResult(i, 4711);
            else Toast.makeText(this, "Call screening needs Android 10 or newer", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.crash_log_button).setOnClickListener(v -> shareCrashLog());
        // Batch 12 (decision 9): flight recorder Export / Wipe (asks first) / debug-text switch (turns itself off after 24 h).
        findViewById(R.id.flight_export_button).setOnClickListener(v -> exportFlightLog());
        findViewById(R.id.flight_wipe_button).setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setMessage(R.string.flight_wipe_confirm)
                .setPositiveButton(R.string.flight_wipe, (d, w) -> com.example.voiceassistant.features.flight.Flight.onRecorderThread(() -> {
                    com.example.voiceassistant.features.flight.Flight.wipe();
                    runOnUiThread(() -> {
                        ((android.widget.CompoundButton) findViewById(R.id.flight_debug_switch)).setChecked(false);
                        Toast.makeText(this, R.string.flight_wiped, Toast.LENGTH_SHORT).show();
                    });
                }))
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        android.widget.CompoundButton flightDebug = findViewById(R.id.flight_debug_switch);
        flightDebug.setChecked(com.example.voiceassistant.features.flight.Flight.debugTextOn());
        flightDebug.setOnCheckedChangeListener((b, on) -> {
            if (on == com.example.voiceassistant.features.flight.Flight.debugTextOn()) return;
            com.example.voiceassistant.features.flight.Flight.setDebugText(on);
            Toast.makeText(this, on ? R.string.flight_debug_on : R.string.flight_debug_off, Toast.LENGTH_LONG).show();
        });
        findViewById(R.id.ai_button).setOnClickListener(v -> {
            if (LocalAi.isReady(this) || LocalAi.isDownloading()) return;
            if (!LocalAi.onWifi(this)) {
                Toast.makeText(this, R.string.ai_needs_wifi, Toast.LENGTH_LONG).show();
                return;
            }
            AiDownload.start(this);
            ((Button) v).setText(R.string.ai_downloading);
        });
        findViewById(R.id.backup_button).setOnClickListener(v -> askBackupPassword());
        findViewById(R.id.data_health_button).setOnClickListener(v -> new Thread(() -> {
            // An empty store with a good .old copy is put back first, so the report describes the real state.
            java.util.List<String> healed = com.example.voiceassistant.features.durability.StoreSelfHeal.healPrefs(getDataDir());
            java.util.List<com.example.voiceassistant.features.durability.DataHealth.Row> rows =
                    com.example.voiceassistant.features.durability.DataHealth.all(getDataDir());
            String summary = com.example.voiceassistant.features.durability.DurabilityReport.summary(rows, false);
            if (!healed.isEmpty()) summary += "\n" + getString(R.string.data_health_healed, healed.size());
            String detail = com.example.voiceassistant.features.durability.DurabilityReport.detail(rows);
            final String message = summary + "\n\n" + detail;
            runOnUiThread(() -> new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.data_health)
                    .setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show());
        }).start());
        findViewById(R.id.restore_button).setOnClickListener(v ->
                restorePicker.launch(new String[]{"application/zip", "application/octet-stream"}));
        findViewById(R.id.assistant_button).setOnClickListener(v ->
                open(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)));
        String pkg = "package:" + getPackageName();

        findViewById(R.id.safety_settings_button).setOnClickListener(v ->
                open(new Intent(this, SafetySettingsActivity.class)));
        featurePermissionsButton.setOnClickListener(v -> {
            // Batch 14k: the one Permissions centre replaces the old "grant everything" button.
            open(com.example.voiceassistant.features.perms.PermissionsActivity.intent(this));
        });
        dndAccessButton.setOnClickListener(v -> open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        writeSettingsButton.setOnClickListener(v ->
                open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse(pkg))));
        usageAccessButton.setOnClickListener(v -> open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exactAlarmsButton.setOnClickListener(v ->
                    open(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse(pkg))));
        } else {
            // Exact alarms need no special access before Android 12.
            exactAlarmsButton.setVisibility(View.GONE);
        }
    }

    /** Extra that opens the backup password dialog straight away (voice: "back up my data"). */
    public static final String EXTRA_ASK_BACKUP = "jarvis.ask_backup";

    private android.widget.EditText passwordField(int hint) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setSingleLine(true);
        return e;
    }

    private static char[] chars(android.widget.EditText e) {
        android.text.Editable t = e.getText();
        char[] out = new char[t == null ? 0 : t.length()];
        if (t != null) t.getChars(0, t.length(), out, 0);
        return out;
    }

    /** Review S2: every backup is encrypted with a password typed here (never spoken aloud). */
    private void askBackupPassword() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        android.widget.EditText first = passwordField(R.string.backup_password_hint);
        android.widget.EditText again = passwordField(R.string.backup_password_repeat);
        box.addView(first);
        box.addView(again);
        androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.backup_password_title)
                .setMessage(R.string.backup_password_message)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.backup_password_go, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            char[] a = chars(first);
            char[] b = chars(again);
            if (a.length < com.example.voiceassistant.features.durability.BackupCrypt.MIN_PASSWORD) {
                first.setError(getString(R.string.backup_password_short,
                        com.example.voiceassistant.features.durability.BackupCrypt.MIN_PASSWORD));
                java.util.Arrays.fill(a, '\0');
                java.util.Arrays.fill(b, '\0');
                return;
            }
            if (!java.util.Arrays.equals(a, b)) {
                again.setError(getString(R.string.backup_password_mismatch));
                java.util.Arrays.fill(a, '\0');
                java.util.Arrays.fill(b, '\0');
                return;
            }
            java.util.Arrays.fill(b, '\0');
            first.setText("");
            again.setText("");
            dialog.dismiss();
            Toast.makeText(this, R.string.backup_working, Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                String where = BackupManager.export(this, a);
                java.util.Arrays.fill(a, '\0');
                runOnUiThread(() -> Toast.makeText(this, where != null ? getString(R.string.backup_done, where)
                        : getString(R.string.backup_failed), Toast.LENGTH_LONG).show());
            }, "backup").start();
        }));
        dialog.show();
    }

    /** Picked a file to restore: an encrypted backup asks for its password first; an old plain zip goes straight on. */
    private void confirmRestore(Uri backup) {
        new Thread(() -> {
            boolean encrypted = BackupManager.isEncrypted(this, backup);
            runOnUiThread(() -> {
                if (!encrypted) {
                    confirmRestore(backup, null);
                    return;
                }
                android.widget.EditText field = passwordField(R.string.backup_password_hint);
                android.widget.FrameLayout box = new android.widget.FrameLayout(this);
                int pad = (int) (20 * getResources().getDisplayMetrics().density);
                box.setPadding(pad, pad / 2, pad, 0);
                box.addView(field);
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle(R.string.restore_password_title)
                        .setView(box)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(android.R.string.ok, (d, w) -> {
                            char[] p = chars(field);
                            field.setText("");
                            confirmRestore(backup, p);
                        })
                        .show();
            });
        }, "restore-check").start();
    }

    private void confirmRestore(Uri backup, char[] password) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setMessage(R.string.restore_confirm)
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (password != null) java.util.Arrays.fill(password, '\0');
                })
                .setPositiveButton(android.R.string.ok, (d, w) -> new Thread(() -> {
                    int restored = BackupManager.restore(this, backup, password);
                    if (password != null) java.util.Arrays.fill(password, '\0');
                    runOnUiThread(() -> {
                        if (restored == BackupManager.WRONG_PASSWORD || restored == BackupManager.NEEDS_PASSWORD) {
                            Toast.makeText(this, R.string.restore_wrong_password, Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (restored < 0) {
                            Toast.makeText(this, R.string.restore_failed, Toast.LENGTH_LONG).show();
                            return;
                        }
                        Toast.makeText(this, getString(R.string.restore_done, restored), Toast.LENGTH_LONG).show();
                        // Preferences are cached in memory: restart so the restored ones are read.
                        startActivity(new Intent(this, com.example.voiceassistant.activities.MainActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                        stopService(new Intent(this, VoiceAssistantService.class));
                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> Runtime.getRuntime().exit(0), 1500);
                    });
                }).start())
                .show();
    }

    private void exportFlightLog() {
        com.example.voiceassistant.features.flight.Flight.onRecorderThread(() -> {
            java.io.File out = com.example.voiceassistant.features.flight.Flight.export();
            runOnUiThread(() -> {
                if (out == null) {
                    Toast.makeText(this, R.string.flight_export_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                Uri uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", out);
                open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null));
            });
        });
    }

    private void shareCrashLog() {
        java.io.File log = CrashLog.file(this);
        if (!log.isFile()) {
            Toast.makeText(this, R.string.no_crashes, Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", log);
        open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.settings_screen_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void updateFeatureAccessButtons() {
        ((Button) findViewById(R.id.ai_button)).setText(LocalAi.isReady(this) ? R.string.ai_ready
                : LocalAi.isDownloading() ? R.string.ai_downloading : R.string.ai_download);
        int neuralCount = com.example.voiceassistant.features.tts.TtsModelStore.installedVoices(this).size();
        ((Button) findViewById(R.id.neural_tts_button)).setText(neuralCount == 0
                ? getString(R.string.neural_tts_voices_none)
                : getString(R.string.neural_tts_voices_ready, neuralCount,
                com.example.voiceassistant.features.tts.TtsModelStore.isEnabled(this) ? "ON" : "OFF"));
        batteryButton.setText(BatteryHelper.isUnrestricted(this) ? R.string.battery_on : R.string.battery_off);
        ((Button) findViewById(R.id.call_screening_button)).setText(
                com.example.voiceassistant.features.callguard.CallGuard.hasScreeningRole(this)
                        ? "Call screening: on" : "Call screening: off (tap to turn on)");
        featurePermissionsButton.setText(missingFeaturePermissions(this).isEmpty()
                ? R.string.feature_permissions_on : R.string.feature_permissions_off);
        NotificationManager nm = getSystemService(NotificationManager.class);
        dndAccessButton.setText(nm != null && nm.isNotificationPolicyAccessGranted()
                ? R.string.dnd_access_on : R.string.dnd_access_off);
        writeSettingsButton.setText(Settings.System.canWrite(this)
                ? R.string.write_settings_on : R.string.write_settings_off);
        usageAccessButton.setText(hasUsageAccess() ? R.string.usage_access_on : R.string.usage_access_off);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = getSystemService(AlarmManager.class);
            exactAlarmsButton.setText(am != null && am.canScheduleExactAlarms()
                    ? R.string.exact_alarms_on : R.string.exact_alarms_off);
        }
    }

    private boolean hasUsageAccess() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        if (ops == null) return false;
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName())
                : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName());
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void save() {
        String wakeWord = wakeWordEditText.getText().toString().trim();
        if (wakeWord.replace("|", "").trim().isEmpty()) {
            wakeWordEditText.setError(getString(R.string.wake_word_required));
            return;
        }

        ConfigManager.saveWakeWord(this, wakeWord);
        ConfigManager.setActiveListening(this, activeListeningSwitch.isChecked());
        ConfigManager.setOfflineWakeWord(this, offlineWakeWordSwitch.isChecked());
        ConfigManager.setBargeIn(this, bargeInSwitch.isChecked());
        ConfigManager.setHeadsetButton(this, headsetButtonSwitch.isChecked());
        ConfigManager.setBluetoothVoice(this, bluetoothVoiceSwitch.isChecked());
        ConfigManager.setVoiceLock(this, voiceLockSwitch.isChecked());
        ConfigManager.setAnnounceCalls(this, announceCallsSwitch.isChecked());
        ConfigManager.setConfirmActions(this, confirmActionsSwitch.isChecked());
        ConfigManager.setConfirmSmartMatch(this, confirmSmartMatchSwitch.isChecked());
        ConfigManager.setFloatingWidgetEnabled(this, floatingWidgetSwitch.isChecked());
        ConfigManager.setStartOnBoot(this, startOnBootSwitch.isChecked());
        int checked = languageGroup.getCheckedRadioButtonId();
        for (int i = 0; i < LANGUAGE_BUTTONS.length; i++) {
            if (LANGUAGE_BUTTONS[i] == checked) ConfigManager.setSttLanguage(this, ConfigManager.SUPPORTED_LANGUAGES[i]);
        }
        ConfigManager.setHomeCity(this, homeCityEditText.getText().toString());
        ConfigManager.setAnnounceNotifications(this, announceSwitch.isChecked());
        ConfigManager.setOwnerName(this, ownerNameEditText.getText().toString());
        ConfigManager.setCallAssistantEnabled(this, callAssistantSwitch.isChecked() && CallAssistant.hasPermissions(this));
        try {
            ConfigManager.setCallAssistantDelaySeconds(this, Integer.parseInt(callDelayEditText.getText().toString().trim()));
        } catch (NumberFormatException ignored) {
            // Keep the previous delay.
        }
        ConfigManager.setDailyGreetings(this, dailyGreetingsSwitch.isChecked());
        ConfigManager.setTamilReplies(this, replyLanguageGroup.getCheckedRadioButtonId() == R.id.reply_tamil);
        saveVoice();
        DailyGreetingReceiver.schedule(this);

        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.start(this, VoiceAssistantService.ACTION_REFRESH);
        }
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reflect permissions granted in the system settings screens.
        notificationAccessButton.setText(NotificationReaderService.isEnabled(this)
                ? R.string.notification_access_on : R.string.notification_access_off);
        accessibilityButton.setText(AssistantAccessibilityService.isEnabled(this)
                ? R.string.accessibility_on : R.string.accessibility_off);
        updateFeatureAccessButtons();
        // Learned or forgotten by voice meanwhile.
        voiceLockSwitch.setChecked(ConfigManager.isVoiceLock(this));
        confirmSmartMatchSwitch.setChecked(ConfigManager.isConfirmSmartMatch(this));
        updateVoiceLockStatus();
    }

    private void saveVoice() {
        ConfigManager.setTtsPitch(this, 0.5f + pitchSeekBar.getProgress() / 10f);
        ConfigManager.setTtsRate(this, 0.5f + speedSeekBar.getProgress() / 10f);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
