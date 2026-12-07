package com.example.voiceassistant.features.comms;

import android.Manifest;
import android.content.ContentProviderOperation;
import android.content.Context;
import android.content.Intent;
import android.provider.ContactsContract;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;

/**
 * "What's Ravi's number" (reads it in digit groups, then offers to call) and
 * "save a new contact Ravi 98765 43210" (confirms, then saves or opens the prefilled contact screen).
 */
public class ContactInfoFeature implements Feature {
    @Override
    public String id() {
        return "comms.contacts";
    }

    @Override
    public boolean matches(String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        return cmd != null && (cmd.kind == CommsCommand.Kind.CONTACT_NUMBER || cmd.kind == CommsCommand.Kind.SAVE_CONTACT);
    }

    @Override
    public void handle(Conversation c, String command) {
        CommsCommand cmd = CommsCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        if (cmd.kind == CommsCommand.Kind.SAVE_CONTACT) save(c, Names.titleCase(cmd.name), cmd.number);
        else lookUp(c, cmd.name);
    }

    // ---------------------------------------------------------------- what's X's number

    private void lookUp(Conversation c, String spoken) {
        Context ctx = c.context();
        if (!ContactHelper.hasPermission(ctx)) {
            c.reply(c.t("உங்கள் தொடர்புகளைப் படிக்க அனுமதி வேண்டும். Settings, Apps, Jarvis, Permissions-இல் Contacts அனுமதியை கொடுங்கள்.",
                    "I need permission to read your contacts. Please allow Contacts for Jarvis under Settings, Apps, Jarvis, Permissions."));
            return;
        }
        CommsActions.background(() -> CommsActions.findContacts(ctx, spoken), matches -> {
            if (matches.isEmpty()) {
                String name = Names.titleCase(spoken);
                c.reply(c.t(name + " உங்கள் தொடர்புகளில் இல்லை.", "I couldn't find " + name + " in your contacts."));
                return;
            }
            if (CommsActions.ambiguous(ctx, spoken, matches)) {
                List<Contact> options = new ArrayList<>(matches.subList(0, Math.min(3, matches.size())));
                c.ask(c.t(CommsActions.optionNames(options, true) + " — யாருடைய எண் வேண்டும்?",
                        "I found " + CommsActions.optionNames(options, false) + ". Which one?"), reply -> {
                    Contact chosen = CommsActions.pick(reply, options);
                    if (chosen == null) return false;
                    tellNumber(c, displayName(ctx, spoken, chosen), chosen);
                    return true;
                });
                return;
            }
            tellNumber(c, displayName(ctx, spoken, matches.get(0)), matches.get(0));
        }, () -> c.reply(c.t("மன்னிக்கவும், தொடர்புகளைப் படிக்க முடியவில்லை.", "Sorry, I couldn't read your contacts.")));
    }

    private static String displayName(Context ctx, String spoken, Contact contact) {
        return ContactAliases.resolve(ctx, spoken) != null ? Names.titleCase(spoken.replaceAll("^(?i)my ", "")) : contact.getName();
    }

    private static void tellNumber(Conversation c, String name, Contact contact) {
        String number = contact.getPhoneNumber();
        if (number == null || PhoneDigits.digitsOnly(number).isEmpty()) {
            c.reply(c.t(name + " அவர்களுக்கு எண் சேமிக்கப்படவில்லை.", name + " has no phone number saved."));
            return;
        }
        CommsActions.confirmCall(c, name, number,
                c.t(name + " அவர்களின் எண் " + PhoneDigits.spoken(number, true) + ". அழைக்கட்டுமா?",
                        name + "'s number is " + PhoneDigits.spoken(number, false) + ". Shall I call " + name + "?"));
    }

    // ---------------------------------------------------------------- save a new contact

    private void save(Conversation c, String name, String number) {
        Context ctx = c.context();
        c.ask(c.t(name + " என்ற பெயரில் " + PhoneDigits.spoken(number, true) + " எண்ணை புதிய தொடர்பாக சேமிக்கட்டுமா?",
                "Save " + name + " with number " + PhoneDigits.spoken(number, false) + " as a new contact?"), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I won't save it."));
                return true;
            }
            if (!c.isYes(reply)) return false;
            if (!CommsActions.granted(ctx, Manifest.permission.WRITE_CONTACTS)) {
                c.launchAndEnd(openInsertScreen(ctx, name, number),
                        c.t("தொடர்பு திரையில் விவரங்களை நிரப்பியுள்ளேன். Save அழுத்துங்கள்.",
                                "I've filled in the new contact screen. Please tap Save."));
                return true;
            }
            CommsActions.background(() -> insert(ctx, name, number), ok -> {
                if (ok) {
                    c.reply(c.t(name + " தொடர்புகளில் சேமிக்கப்பட்டது.", "Saved " + name + " to your contacts."));
                } else {
                    c.launchAndEnd(openInsertScreen(ctx, name, number),
                            c.t("நேரடியாக சேமிக்க முடியவில்லை. தொடர்பு திரையில் Save அழுத்துங்கள்.",
                                    "I couldn't save it directly, so I've opened the new contact screen. Please tap Save."));
                }
            }, () -> c.reply(c.t("மன்னிக்கவும், தொடர்பைச் சேமிக்க முடியவில்லை.", "Sorry, I couldn't save the contact.")));
            return true;
        });
    }

    /** Inserts a phone-only contact (no sync account). Needs WRITE_CONTACTS. */
    private static boolean insert(Context ctx, String name, String number) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                .build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                .build());
        try {
            ctx.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** The system "new contact" screen with name and number filled in; the user taps Save. */
    private static boolean openInsertScreen(Context ctx, String name, String number) {
        Intent i = new Intent(ContactsContract.Intents.Insert.ACTION);
        i.setType(ContactsContract.RawContacts.CONTENT_TYPE);
        i.putExtra(ContactsContract.Intents.Insert.NAME, name);
        i.putExtra(ContactsContract.Intents.Insert.PHONE, number);
        i.putExtra(ContactsContract.Intents.Insert.PHONE_TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
