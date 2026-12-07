package com.example.voiceassistant.features.safety;

import android.Manifest;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/** Emergency contacts, SOS message and find-my-phone settings. Built in code (no XML layout). */
public class SafetySettingsActivity extends AppCompatActivity {
    private static final int REQ_CONTACTS = 701;
    private static final int REQ_SAFETY = 702;

    private LinearLayout root;
    private LinearLayout contactList;
    private LinearLayout results;
    private EditText search;
    private TextView permissionStatus;
    private LinearLayout findHistory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Emergency SOS");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(color(R.color.surface_dark));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(48));
        scroll.addView(root);
        setContentView(scroll);
        build();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderContacts();
        renderPermissions();
        renderFindHistory();
    }

    private void build() {
        root.addView(heading("Emergency contacts"));
        root.addView(note("Say \"emergency\", \"send SOS\" or \"call for help\" and Jarvis texts these people "
                + "your location and battery after a 10-second countdown (say \"cancel\" to stop)."));
        contactList = new LinearLayout(this);
        contactList.setOrientation(LinearLayout.VERTICAL);
        root.addView(contactList);

        search = edit("Contact name or phone number", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        root.addView(search);
        root.addView(button("Find contact", v -> findContacts()));
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);

        root.addView(heading("SOS message"));
        EditText template = edit("Message", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        template.setText(SafetyStore.template(this));
        template.setMinLines(2);
        root.addView(template);
        root.addView(note("A Google Maps link to your location and the battery level are added automatically."));
        root.addView(button("Save message", v -> {
            SafetyStore.setTemplate(this, template.getText().toString());
            template.setText(SafetyStore.template(this));
            toast("SOS message saved");
        }));

        root.addView(heading("Find my phone by SMS"));
        root.addView(note("From any phone, text \"<your code> locate\" to get this phone's location, or "
                + "\"<your code> ring\" to make it ring loudly for a minute, even on silent. Other messages are ignored. "
                + "You get a notification every time it is used. After 3 wrong codes from one number, that number is "
                + "ignored for an hour (it is not told). The code is never put in a backup."));
        EditText code = edit("Secret code (at least 6 characters, no spaces)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        code.setText(SafetyStore.code(this));
        root.addView(code);
        SwitchCompat smsOn = new SwitchCompat(this);
        smsOn.setText("Answer SMS commands");
        smsOn.setTextColor(color(R.color.text_primary_dark));
        smsOn.setTextSize(16);
        smsOn.setPadding(0, dp(8), 0, dp(8));
        smsOn.setChecked(SafetyStore.smsCommandsOn(this) && SmsCommandParser.isValidCode(SafetyStore.code(this)));
        root.addView(smsOn);
        root.addView(button("Save find-my-phone settings", v -> {
            String c = code.getText().toString().trim();
            if ((smsOn.isChecked() || !c.isEmpty()) && !SmsCommandParser.isValidCode(c)) {
                toast("The code needs at least " + SmsCommandParser.MIN_CODE_LENGTH + " characters and no spaces");
                return;
            }
            SafetyStore.setCode(this, c);
            SafetyStore.setSmsCommandsOn(this, smsOn.isChecked());
            toast(smsOn.isChecked() ? "Find my phone is on" : "Find my phone is off");
            if (smsOn.isChecked()) requestSafetyPermissions();
        }));

        root.addView(heading("Recent find-my-phone requests"));
        findHistory = new LinearLayout(this);
        findHistory.setOrientation(LinearLayout.VERTICAL);
        root.addView(findHistory);
        root.addView(button("Clear this list and any blocks", v -> {
            FindPhoneStore.clearHistoryAndBlocks(this);
            renderFindHistory();
            toast("Cleared");
        }));

        root.addView(heading("Permissions"));
        permissionStatus = note("");
        root.addView(permissionStatus);
        root.addView(button("Allow SMS and location", v -> requestSafetyPermissions()));
        root.addView(note("To answer \"locate\" while Jarvis is in the background, set Location to \"Allow all the time\" "
                + "in the app's permission settings."));
        root.addView(button("Open app permission settings", v -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
            try {
                startActivity(i);
            } catch (Exception ignored) {
            }
        }));
    }

    private void renderContacts() {
        contactList.removeAllViews();
        List<SafetyStore.EmergencyContact> list = SafetyStore.contacts(this);
        if (list.isEmpty()) {
            contactList.addView(note("No emergency contacts yet. Add up to " + SafetyStore.MAX_CONTACTS + "."));
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            SafetyStore.EmergencyContact e = list.get(i);
            int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(4), 0, dp(4));
            TextView t = text((i + 1) + ". " + e.name + "  ·  " + e.number, 16, R.color.text_primary_dark);
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(button("Remove", v -> {
                SafetyStore.removeContact(this, index);
                renderContacts();
            }));
            contactList.addView(row);
        }
    }

    /** The last 20 locate / ring requests and blocks, newest first. Only on this phone. */
    private void renderFindHistory() {
        if (findHistory == null) return;
        findHistory.removeAllViews();
        List<FindPhoneHistory.Entry> list = FindPhoneStore.history(this).entries();
        if (list.isEmpty()) {
            findHistory.addView(note("No requests yet."));
            return;
        }
        java.util.TimeZone zone = java.util.TimeZone.getDefault();
        for (FindPhoneHistory.Entry e : list) findHistory.addView(note(FindPhoneHistory.listLine(e, zone)));
    }

    private void renderPermissions() {
        List<String> missing = new ArrayList<>();
        if (!SafetyDevice.granted(this, Manifest.permission.SEND_SMS)) missing.add("send SMS");
        if (!SafetyDevice.granted(this, Manifest.permission.RECEIVE_SMS)) missing.add("receive SMS");
        if (!Locator.hasPermission(this)) missing.add("location");
        else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q
                && !SafetyDevice.granted(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
            missing.add("location all the time (keeps your last location fresh for an SOS)");
        }
        StringBuilder status = new StringBuilder(missing.isEmpty() ? "All set: SMS and location are allowed."
                : "Not allowed yet: " + String.join(", ", missing) + ".");
        status.append(com.example.voiceassistant.services.AssistantAccessibilityService.isRunning()
                ? "\nIf Location is off during an SOS, Jarvis switches it on from quick settings."
                : "\nTurn on Jarvis's accessibility service so an SOS can switch Location on by itself.");
        LocationFix last = LocationCache.last(this);
        long now = System.currentTimeMillis();
        status.append(last == null ? "\nNo saved location yet: it is used when Location is off."
                : "\nLast saved location: " + SafetyText.when(last.timeMs, java.util.TimeZone.getDefault(), now)
                + " (sent if Location is off).");
        permissionStatus.setText(status.toString());
    }

    private void requestSafetyPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.SEND_SMS);
        perms.add(Manifest.permission.RECEIVE_SMS);
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), REQ_SAFETY);
    }

    private void findContacts() {
        String q = search.getText().toString().trim();
        results.removeAllViews();
        if (q.isEmpty()) return;
        if (SafetyText.looksLikeNumber(q)) {
            results.addView(button("Add number " + q, v -> add(q, q)));
            return;
        }
        if (!ContactHelper.hasPermission(this)) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
            return;
        }
        results.addView(note("Searching…"));
        float min = ConfigManager.getMinSimilarity(this);
        Executors.newSingleThreadExecutor().execute(() -> {
            List<Contact> found;
            try {
                found = ContactHelper.findMatches(this, q, min);
            } catch (Exception e) {
                found = new ArrayList<>();
            }
            List<Contact> matches = found;
            runOnUiThread(() -> showMatches(matches));
        });
    }

    private void showMatches(List<Contact> matches) {
        if (isFinishing()) return;
        results.removeAllViews();
        if (matches == null || matches.isEmpty()) {
            results.addView(note("No contact found. Try another spelling, or type the phone number."));
            return;
        }
        int shown = 0;
        for (Contact c : matches) {
            if (c.getPhoneNumber() == null || c.getPhoneNumber().isEmpty()) continue;
            results.addView(button("Add " + c.getName() + " (" + c.getPhoneNumber() + ")",
                    v -> add(c.getName(), c.getPhoneNumber())));
            if (++shown >= 6) break;
        }
    }

    private void add(String name, String number) {
        String error = SafetyStore.addContact(this, name, number);
        if (error != null) {
            toast(error);
            return;
        }
        search.setText("");
        results.removeAllViews();
        renderContacts();
        toast(name + " added");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CONTACTS && ContactHelper.hasPermission(this)) findContacts();
        renderPermissions();
    }

    // --- small view helpers ---

    private TextView heading(String s) {
        TextView t = text(s, 19, R.color.text_primary_dark);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(6));
        return t;
    }

    private TextView note(String s) {
        TextView t = text(s, 14, R.color.text_secondary_dark);
        t.setPadding(0, dp(2), 0, dp(6));
        return t;
    }

    private TextView text(String s, int sp, int colorRes) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color(colorRes));
        return t;
    }

    private EditText edit(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setTextColor(color(R.color.text_primary_dark));
        e.setHintTextColor(color(R.color.text_secondary_dark));
        return e;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int color(int res) {
        return ContextCompat.getColor(this, res);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
