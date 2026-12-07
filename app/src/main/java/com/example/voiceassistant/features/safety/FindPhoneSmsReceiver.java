package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Find my phone by SMS: "<code> locate" texts back a map link and the battery level; "<code> ring"
 * rings at full alarm volume for a minute and blinks the torch. Every other SMS is ignored silently,
 * and replies never contain the code. An SMS handler called first by receivers/SmsInbox (no longer a receiver of its own).
 *
 * <p>Review S10: the owner gets a notification and a history line for every locate, ring and block
 * ({@link FindPhoneNotify}); 3 wrong codes from one number block that number for an hour ({@link FindPhoneGuard}),
 * silently, so the sender learns nothing.
 */
public final class FindPhoneSmsReceiver {
    private static final String TAG = "FindPhoneSms";
    /** goAsync() allows about 10 s; leave room to send the reply. */
    private static final long LOCATE_WAIT_MS = 7_000;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private FindPhoneSmsReceiver() {}

    /**
     * Main thread, from the SMS inbox.
     *
     * @param hold keeps the broadcast alive (goAsync): run the returned Runnable once the locate reply is sent
     */
    public static void onSms(Context context, String from, String body, Supplier<Runnable> hold) {
        Context ctx = context.getApplicationContext();
        if (!SafetyStore.smsCommandsOn(ctx)) return;
        // Ordinary texts are not looked at further: nothing counted, nothing stored.
        if (!SmsCommandParser.looksLikeCommand(body)) return;
        String code = SafetyStore.code(ctx);
        if (!SmsCommandParser.isValidCode(code)) return;
        SmsCommandParser.Command cmd = SmsCommandParser.parse(body, code, true);
        long now = System.currentTimeMillis();
        // Review S10: 3 wrong codes from one number block it for an hour. The sender is never told anything either way.
        FindPhoneGuard.Decision d = FindPhoneStore.decide(ctx, from, cmd != SmsCommandParser.Command.NONE, now);
        if (d == FindPhoneGuard.Decision.BLOCKED_NOW) {
            FindPhoneNotify.record(ctx, new FindPhoneHistory.Entry(now, FindPhoneHistory.Kind.BLOCKED, from, "", false));
            return;
        }
        if (d != FindPhoneGuard.Decision.ALLOW) return;
        switch (cmd) {
            case LOCATE:
                if (from == null || from.isEmpty()) return;
                locate(ctx, from, hold.get());
                break;
            case RING:
                ring(ctx);
                FindPhoneNotify.record(ctx, new FindPhoneHistory.Entry(now, FindPhoneHistory.Kind.RING, from, "", false));
                break;
            default:
                break;
        }
    }

    private static void locate(Context ctx, String from, Runnable done) {
        Locator locator = new Locator(ctx);
        locator.start(LOCATE_WAIT_MS);
        // Falls back to the last known / saved location when Location is off, labelled with its time.
        locator.whenDone(LOCATE_WAIT_MS, choice -> {
            String reply = SafetyText.buildLocateReply(choice.fix, SafetyDevice.batteryPercent(ctx), TimeZone.getDefault(),
                    System.currentTimeMillis());
            IO.execute(() -> {
                try {
                    boolean sent = SafetyDevice.sendSms(ctx, from, reply);
                    if (!sent) Log.w(TAG, "Couldn't send the locate reply");
                    // Tell the owner on every locate (review S10); the lock screen shows no number or location.
                    FindPhoneNotify.record(ctx, new FindPhoneHistory.Entry(System.currentTimeMillis(),
                            FindPhoneHistory.Kind.LOCATE, from, reply, sent));
                } catch (RuntimeException e) {
                    Log.w(TAG, "Locate reply failed: " + e.getClass().getSimpleName());
                } finally {
                    done.run(); // Always release the broadcast, or the system ANRs it.
                }
            });
        });
    }

    private static void ring(Context ctx) {
        PhoneRinger.start(ctx);
        // "Display over other apps" lets us open the stop screen from the background.
        Intent i = new Intent(ctx, FindPhoneActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            ctx.startActivity(i);
        } catch (Exception e) {
            Log.w(TAG, "Couldn't show the stop screen: " + e.getMessage());
        }
    }
}
