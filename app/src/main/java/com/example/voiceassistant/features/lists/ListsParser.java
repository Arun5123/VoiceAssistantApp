package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses list commands ("add milk and eggs to my shopping list"). Patterns are anchored to the
 * whole utterance so an item name like "alarm clock" or "call charger" can't be stolen by other
 * commands and general questions are never matched.
 */
public final class ListsParser {
    public static final String SHOPPING = "shopping";
    public static final String TODO = "to-do";

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please |can you |could you |kindly )?";
    private static final String TAIL = "(?: please| for me| sir| now)*$";
    private static final String OWNER = "(?:my|the|our|a|that)";
    /** People often drop "my": "add milk to shopping list", "clear grocery list". */
    private static final String OWNER_OPT = "(?:" + OWNER + " )?";
    /** A list name: 1-3 words before "list" ("shopping", "to do", "weekend packing"). */
    private static final String NAME = "((?:[\\p{L}\\p{N}'-]+ ){0,2}?[\\p{L}\\p{N}'-]+)";

    private static final Pattern ADD = Pattern.compile(LEAD
            + "(?:add|put|include|write|append) (.+?) (?:to|on|in|into|onto) " + OWNER_OPT + NAME + " list" + TAIL);
    private static final Pattern ADD_UNNAMED = Pattern.compile(LEAD
            + "(?:add|put|include|append) (.+?) (?:to|on|in|into|onto) my list" + TAIL);
    private static final Pattern READ = Pattern.compile(LEAD
            + "(?:what's|whats|what is|what are|what all is|what all are|what items are|what do i have|what have i got) "
            + "(?:on|in) " + OWNER_OPT + "(?:" + NAME + " )?list" + TAIL);
    private static final Pattern READ2 = Pattern.compile(LEAD
            + "(?:read|read out|show|show me|tell me|open|check|go through)(?: me)? " + OWNER_OPT + "(?:" + NAME + " )?list" + TAIL);
    private static final Pattern REMOVE = Pattern.compile(LEAD
            + "(?:remove|delete|take|strike|cross|scratch|erase) (.+?) (?:off|from|out of)(?: of)? " + OWNER_OPT
            + "(?:" + NAME + " )?list" + TAIL);
    private static final Pattern MARK_DONE = Pattern.compile(LEAD
            + "(?:mark|tick|tick off|check off) (.+?) (?:as )?(?:done|complete|completed|finished|bought|purchased|ticked|checked)"
            + "(?: (?:on|in) " + OWNER + " " + NAME + " list)?" + TAIL);
    private static final Pattern TICK_OFF = Pattern.compile(LEAD
            + "(?:tick|check|cross) off (.+?)(?: (?:on|in|from) " + OWNER + " " + NAME + " list)?" + TAIL);
    private static final Pattern BOUGHT = Pattern.compile(
            "^(?:i |i have |i've |ive |i just |i have just |i've just |i already )"
                    + "(?:bought|purchased|picked up) (.+?)"
                    + "(?: (?:on|from|in) " + OWNER + " " + NAME + " list)?" + TAIL);
    private static final Pattern CLEAR = Pattern.compile(LEAD
            + "(?:clear|empty|delete|erase|wipe|reset|remove|clean)(?: out| up)?(?: everything (?:on|in|from)| all items (?:on|in|from)| all)? "
            + OWNER_OPT + NAME + " list" + TAIL);
    private static final Pattern CREATE = Pattern.compile(LEAD
            + "(?:create|make|start|begin|new|open)(?: me)?(?: a| an)?(?: new)? list (?:called|named|for|titled) (.+?)" + TAIL);
    private static final Pattern CREATE2 = Pattern.compile(LEAD
            + "(?:create|make|start|begin)(?: me)?(?: a| an)(?: new)? " + NAME + " list" + TAIL);
    private static final Pattern SHOW_LISTS = Pattern.compile(LEAD
            + "(?:what|which) lists (?:do i have|have i got|have i made|are there|do you have(?: for me)?)" + TAIL
            + "|" + LEAD + "(?:what are|show|show me|read|tell me|list) (?:all )?(?:of )?my lists" + TAIL);

    /** Words that are never items on their own. */
    private static final Set<String> ITEM_FILLER = new HashSet<>(Arrays.asList(
            "some", "a", "an", "the", "more", "also", "too", "as", "well", "please", "packet", "of"));

    private ListsParser() {}

    /** The command, or null when the utterance isn't a list command. */
    public static ListCommand parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        Matcher m;
        if ((m = SHOW_LISTS.matcher(c)).matches()) return new ListCommand(ListCommand.Action.SHOW_LISTS, null, null);
        if ((m = ADD_UNNAMED.matcher(c)).matches()) return items(ListCommand.Action.ADD, null, m.group(1));
        if ((m = ADD.matcher(c)).matches()) {
            String list = canonical(m.group(2));
            if (list != null) return items(ListCommand.Action.ADD, list, m.group(1));
        }
        if ((m = READ.matcher(c)).matches() || (m = READ2.matcher(c)).matches()) {
            return new ListCommand(ListCommand.Action.READ, canonical(m.group(1)), null);
        }
        if ((m = CLEAR.matcher(c)).matches()) {
            String list = canonical(m.group(1));
            // "delete milk from shopping list" removes an item; it never clears a list called "milk from shopping".
            if (list != null && !list.matches(".*\\b(?:from|off|of|on|in|out)\\b.*")) return new ListCommand(ListCommand.Action.CLEAR, list, null);
        }
        if ((m = REMOVE.matcher(c)).matches()) return items(ListCommand.Action.REMOVE, canonical(m.group(2)), m.group(1));
        if ((m = MARK_DONE.matcher(c)).matches() || (m = TICK_OFF.matcher(c)).matches()) {
            return items(ListCommand.Action.DONE, canonical(m.group(2)), m.group(1));
        }
        if ((m = BOUGHT.matcher(c)).matches()) {
            // "I bought a new phone" is small talk unless the thing is on a list.
            ListCommand cmd = items(ListCommand.Action.DONE, canonical(m.group(2)), m.group(1));
            if (cmd != null && cmd.list == null) cmd.onlyIfListed = true;
            return cmd;
        }
        if ((m = CREATE.matcher(c)).matches() || (m = CREATE2.matcher(c)).matches()) {
            String list = canonical(m.group(1));
            if (list != null) return new ListCommand(ListCommand.Action.CREATE, list, null);
        }
        return null;
    }

    private static ListCommand items(ListCommand.Action action, String list, String raw) {
        List<String> items = splitItems(raw);
        return items.isEmpty() ? null : new ListCommand(action, list, items);
    }

    /**
     * Canonical list name: "grocery" / "groceries" -> shopping, "todo" / "to do" / "tasks" -> to-do.
     * Null for an empty name.
     */
    public static String canonical(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(Locale.ROOT).trim()
                .replaceAll("^(?:my|the|our|a|an|new)\\s+", "")
                .replaceAll("\\s+list$", "")
                .replaceAll("\\s+", " ").trim();
        if (n.isEmpty()) return null;
        switch (n) {
            case "shopping": case "grocery": case "groceries": case "grocery shopping": case "shop":
            case "shopping and grocery": case "market": case "provisions":
                return SHOPPING;
            case "to-do": case "to do": case "todo": case "to dos": case "to-dos": case "todos":
            case "task": case "tasks": case "things to do":
                return TODO;
            default:
                return n;
        }
    }

    /** "milk eggs and two loaves of bread" -> separate items; commas, "and", "plus", "&" split. */
    public static List<String> splitItems(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String part : raw.split("\\s*(?:,|;|&|\\band also\\b|\\band\\b|\\bplus\\b|\\balong with\\b)\\s*")) {
            String item = cleanItem(part);
            if (!item.isEmpty() && !containsIgnoreCase(out, item)) out.add(item);
        }
        return out;
    }

    static String cleanItem(String part) {
        String[] words = part.trim().toLowerCase(Locale.ROOT).split("\\s+");
        int start = 0, end = words.length;
        while (start < end && ITEM_FILLER.contains(words[start])) start++;
        while (end > start && ITEM_FILLER.contains(words[end - 1])) end--;
        return String.join(" ", Arrays.asList(words).subList(start, end)).trim();
    }

    static boolean containsIgnoreCase(List<String> list, String item) {
        for (String s : list) if (s.equalsIgnoreCase(item)) return true;
        return false;
    }

    /** Things you do rather than buy: "call the bank", "pay rent" belong on the to-do list. */
    private static final Pattern TODO_VERB = Pattern.compile("^(?:call|ring|phone|pay|book|send|email|mail|message|text|finish|"
            + "complete|clean|wash|fix|repair|meet|visit|submit|renew|return|cancel|check|read|write|prepare|study|"
            + "go|take|do|apply|file|reply|recharge|schedule|plan|water|iron|cook|collect|drop|post|print|update|learn|practice)\\b");

    /** Which default list "add X to my list" means: to-do when every item starts with an action verb. */
    public static String guessList(List<String> items) {
        if (items.isEmpty()) return SHOPPING;
        for (String i : items) if (!TODO_VERB.matcher(i).find()) return SHOPPING;
        return TODO;
    }

    /** "a", "a and b", "a, b and c". */
    public static String joinSpoken(List<String> items, String and) {
        if (items.isEmpty()) return "";
        if (items.size() == 1) return items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + and + " " + items.get(items.size() - 1);
    }

    /** Spoken form of a list name: "to-do" -> "to-do list", "packing" -> "packing list". */
    public static String spoken(String list) {
        return list + " list";
    }
}
