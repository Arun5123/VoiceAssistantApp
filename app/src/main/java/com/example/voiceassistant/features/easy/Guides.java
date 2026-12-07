package com.example.voiceassistant.features.easy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Step by step help, one short step at a time (pure Java data). Jarvis opens the right app where it can,
 * then waits for "next". No guide ever completes a payment or sends anything: the last money step always
 * says the person presses the final button themselves.
 */
public final class Guides {
    private Guides() {}

    public enum Topic { SEND_MONEY, RECHARGE, GAS, BALANCE, VIDEO_CALL, SEND_PHOTO }

    public static final class Guide {
        public final Topic topic;
        public final Say title;
        public final List<Say> steps;
        /** Package names to try opening (first installed wins); empty = none. */
        public final List<String> apps;

        Guide(Topic topic, Say title, List<String> apps, Say... steps) {
            this.topic = topic;
            this.title = title;
            this.apps = apps;
            this.steps = Arrays.asList(steps);
        }
    }

    private static Say s(String en, String ta) {
        return new Say(en, ta);
    }

    private static final List<String> UPI_APPS = Arrays.asList("com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp");

    public static Guide of(Topic t) {
        switch (t) {
            case SEND_MONEY:
                return new Guide(t, s("sending money", "பணம் அனுப்புவது"), UPI_APPS,
                        s("I am opening your payment app, Google Pay or PhonePe. Say next when you can see it.", "உங்கள் பணம் அனுப்பும் ஆப்பைத் திறக்கிறேன், Google Pay அல்லது PhonePe. தெரிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Tap the button that says Pay, or To mobile number. Say next when done.", "Pay அல்லது To mobile number என்ற பொத்தானை அழுத்துங்கள். முடிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Choose the person from your list, or type their phone number. Check the name that shows. Say next.", "பட்டியலில் அந்த நபரைத் தேர்ந்தெடுங்கள், அல்லது போன் எண்ணை அடியுங்கள். வரும் பெயரைச் சரிபாருங்கள். அடுத்து என்று சொல்லுங்கள்."),
                        s("Type how much money, then tap the arrow or Proceed. Say next.", "எவ்வளவு பணம் என்று அடித்து, அம்புக்குறி அல்லது Proceed அழுத்துங்கள். அடுத்து."),
                        s("Look again at the name and the amount. If both are right, you enter your own secret PIN and press Pay. I will not do this part for you. Never tell anyone your PIN.",
                                "பெயரையும் தொகையையும் மறுபடி பாருங்கள். இரண்டும் சரி என்றால் உங்கள் ரகசிய PIN ஐ நீங்களே போட்டு Pay அழுத்துங்கள். இந்தப் பகுதியை நான் செய்ய மாட்டேன். PIN யாரிடமும் சொல்லாதீர்கள்."));
            case RECHARGE:
                return new Guide(t, s("phone recharge", "போன் ரீசார்ஜ்"), UPI_APPS,
                        s("I am opening your payment app. Say next when you see it.", "உங்கள் பணம் செலுத்தும் ஆப்பைத் திறக்கிறேன். தெரிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Tap Recharge, or Mobile recharge. Say next.", "Recharge அல்லது Mobile recharge அழுத்துங்கள். அடுத்து."),
                        s("Your phone number is usually filled in. Check it is right, and check the company, Jio or Airtel. Say next.", "உங்கள் போன் எண் பொதுவாக ஏற்கனவே இருக்கும். சரியா என்றும், ஜியோ அல்லது ஏர்டெல் சரியா என்றும் பாருங்கள். அடுத்து."),
                        s("Pick a plan. The plan shows how many days it works and how much money. Say next.", "ஒரு பிளானைத் தேர்ந்தெடுங்கள். எத்தனை நாள், எவ்வளவு பணம் என்று அதில் இருக்கும். அடுத்து."),
                        s("Check the amount. If it is right, you enter your own PIN and press Pay. I will not pay for you.", "தொகையைப் பாருங்கள். சரி என்றால் உங்கள் PIN ஐ நீங்களே போட்டு Pay அழுத்துங்கள். உங்களுக்காக நான் பணம் கட்ட மாட்டேன்."));
            case GAS:
                return new Guide(t, s("booking a gas cylinder", "கேஸ் சிலிண்டர் புக் செய்வது"), new ArrayList<>(),
                        s("Keep your gas book or your gas customer number with you. It is printed on the book. Say next.", "உங்கள் கேஸ் புத்தகம் அல்லது கேஸ் வாடிக்கையாளர் எண்ணை எடுங்கள். புத்தகத்தில் அச்சிட்டிருக்கும். அடுத்து."),
                        s("Open the app or website of your gas company: Indane, HP Gas or Bharat Gas. If you do not have it, ask someone to help you install it. Say next.", "உங்கள் கேஸ் நிறுவனத்தின் ஆப் அல்லது இணையதளத்தைத் திறங்கள்: இண்டேன், HP கேஸ் அல்லது பாரத் கேஸ். இல்லையென்றால் யாரிடமாவது உதவி கேட்டு போடுங்கள். அடுத்து."),
                        s("Log in with your phone number that the gas agency has. Choose Book Cylinder or Refill. Say next.", "கேஸ் ஏஜென்சியில் கொடுத்த போன் எண்ணால் உள்ளே செல்லுங்கள். Book Cylinder அல்லது Refill தேர்ந்தெடுங்கள். அடுத்து."),
                        s("You will pay when the cylinder comes, or you can pay in the app yourself. You can also ask your gas agency to book it for you. I will not pay for you.", "சிலிண்டர் வரும்போது பணம் கொடுக்கலாம், அல்லது ஆப்பிலேயே நீங்களே கட்டலாம். கேஸ் ஏஜென்சியிடம் சொல்லியும் புக் செய்யலாம். உங்களுக்காக நான் பணம் கட்ட மாட்டேன்."));
            case BALANCE:
                return new Guide(t, s("checking your bank balance", "வங்கி இருப்பைப் பார்ப்பது"), UPI_APPS,
                        s("I am opening your payment app. Say next when you see it.", "உங்கள் பணம் செலுத்தும் ஆப்பைத் திறக்கிறேன். தெரிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Look for Check bank balance, or Bank accounts. Tap it. Say next.", "Check bank balance அல்லது Bank accounts என்பதைத் தேடி அழுத்துங்கள். அடுத்து."),
                        s("Choose your bank. The app will ask for your UPI PIN. Only you type it, here and nowhere else. Never tell it to anybody.", "உங்கள் வங்கியைத் தேர்ந்தெடுங்கள். ஆப் உங்கள் UPI PIN கேட்கும். நீங்கள் மட்டுமே அடியுங்கள், இங்கே மட்டும். யாரிடமும் சொல்லாதீர்கள்."),
                        s("Your balance is shown on the screen. Checking balance is free and does not send any money.", "உங்கள் இருப்புத் தொகை திரையில் தெரியும். இருப்பு பார்ப்பது இலவசம், பணம் எதுவும் போகாது."));
            case VIDEO_CALL:
                return new Guide(t, s("a video call", "வீடியோ கால் செய்வது"), Arrays.asList("com.whatsapp", "com.whatsapp.w4b"),
                        s("I am opening WhatsApp. Say next when you see it.", "வாட்ஸ்அப்பைத் திறக்கிறேன். தெரிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Tap the person's name. If you cannot see it, tap the green chat button at the bottom and look for the name. Say next.", "அந்த நபரின் பெயரை அழுத்துங்கள். தெரியவில்லை என்றால் கீழே உள்ள பச்சை சாட் பொத்தானை அழுத்தி பெயரைத் தேடுங்கள். அடுத்து."),
                        s("At the top right there is a small picture of a video camera. Tap it. Say next.", "மேலே வலது பக்கம் வீடியோ கேமரா படம் இருக்கும். அதை அழுத்துங்கள். அடுத்து."),
                        s("It will ring for them. Hold the phone in front of your face, and speak when they answer.", "அவர்களுக்கு மணி அடிக்கும். போனை முகத்துக்கு நேராகப் பிடித்து, அவர்கள் எடுத்ததும் பேசுங்கள்."));
            default:
                return new Guide(Topic.SEND_PHOTO, s("sending a photo", "போட்டோ அனுப்புவது"), Arrays.asList("com.whatsapp", "com.whatsapp.w4b"),
                        s("I am opening WhatsApp. Say next when you see it.", "வாட்ஸ்அப்பைத் திறக்கிறேன். தெரிந்ததும் அடுத்து என்று சொல்லுங்கள்."),
                        s("Tap the person's name to open the chat. Say next.", "அந்த நபரின் பெயரை அழுத்தி சாட்டைத் திறங்கள். அடுத்து."),
                        s("Tap the small pin or the plus sign near the typing box, then tap Gallery. Say next.", "எழுதும் இடத்துக்கு அருகில் உள்ள சிறிய பின் அல்லது பிளஸ் குறியை அழுத்தி, Gallery அழுத்துங்கள். அடுத்து."),
                        s("Tap the photo you want. Look at the photo once more to be sure it is the right one. Say next.", "வேண்டிய போட்டோவை அழுத்துங்கள். சரியான போட்டோதானா என்று ஒருமுறை பாருங்கள். அடுத்து."),
                        s("Tap the green arrow to send. You press this yourself; I will not send it for you.", "அனுப்ப பச்சை அம்புக்குறியை அழுத்துங்கள். இதை நீங்களே அழுத்துங்கள்; உங்களுக்காக நான் அனுப்ப மாட்டேன்."));
        }
    }

    private static Pattern p(String re) {
        return Pattern.compile(re);
    }

    /** The topic a sentence is about, or null. */
    public static Topic topicOf(String t) {
        if (p("\\b(?:send|transfer|give|pay|paying|sending)\\b.*\\b(?:money|rupees|gpay|google pay|phonepe|upi)\\b|\\b(?:google pay|gpay|phonepe|paytm|upi)\\b.*\\b(?:use|send|pay)\\b|\\bpay (?:someone|a person|ravi|my)\\b|\\bsend money\\b|\\bpay by phone\\b").matcher(t).find()) return Topic.SEND_MONEY;
        if (p("\\brecharge\\b").matcher(t).find()) return Topic.RECHARGE;
        if (p("\\b(?:gas|cylinder|lpg)\\b").matcher(t).find()) return Topic.GAS;
        if (p("\\b(?:check|see|know|find|know my|view|show)\\b.*\\bbalance\\b|\\bbank balance\\b|\\bbalance check\\b").matcher(t).find()) return Topic.BALANCE;
        if (p("\\bvideo call\\b|\\bvideo calling\\b").matcher(t).find()) return Topic.VIDEO_CALL;
        if (p("\\b(?:send|share)\\b.*\\b(?:photo|photos|picture|pictures|pic)\\b").matcher(t).find()) return Topic.SEND_PHOTO;
        return null;
    }
}
