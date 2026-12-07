package com.example.voiceassistant.features.inbox;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Emails from the mail app's inbox rows (sender, date, subject, snippet, as
 * AssistantAccessibilityService.readInbox gives them) as {@link ListRow}s. Gmail names a thread's
 * people "Ravi, me 3": when "me" is last, the owner wrote the latest email.
 */
final class EmailRows {
    private EmailRows() {}

    private static final Pattern THREAD_COUNT = Pattern.compile("\\s*\\(?(\\d{1,3})\\)?$");
    private static final Pattern ADDRESS = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern DRAFT = Pattern.compile("(?i)^(?:draft|drafts)\\b.*");

    static ListRow of(String sender, String date, String subject, String snippet) {
        String s = ScreenWords.clean(sender);
        if (s.isEmpty() && ScreenWords.clean(subject).isEmpty()) return null;
        if (DRAFT.matcher(s).matches()) return null;
        int count = 0;
        Matcher c = THREAD_COUNT.matcher(s);
        if (c.find() && c.start() > 0) {
            count = Integer.parseInt(c.group(1));
            s = s.substring(0, c.start()).trim();
        }
        String address = null;
        Matcher a = ADDRESS.matcher(s);
        if (a.find()) address = a.group().toLowerCase(java.util.Locale.ROOT);
        String[] people = s.split("\\s*,\\s*|\\s+\\.\\.\\s+");
        String last = people[people.length - 1].trim();
        boolean fromMe = last.equalsIgnoreCase("me") || last.equalsIgnoreCase("you");
        // The name to say: the first person who isn't the owner.
        String title = s;
        for (String p : people) {
            if (!p.trim().equalsIgnoreCase("me") && !p.trim().equalsIgnoreCase("you") && !p.trim().isEmpty()) {
                title = p.trim();
                break;
            }
        }
        if (title.equalsIgnoreCase("me")) title = s;
        if (address != null && title.contains("<")) title = title.substring(0, title.indexOf('<')).trim();
        if (title.isEmpty() && address != null) title = address;
        boolean group = people.length > 2 || people.length == 2 && !fromMe && !people[0].equalsIgnoreCase("me");
        return new ListRow(title, ScreenWords.clean(snippet), null, ScreenWords.clean(date), 0, fromMe, group, false, false,
                ScreenWords.clean(subject), address);
    }
}
