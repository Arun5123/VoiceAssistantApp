package com.example.voiceassistant.features.lists;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Named lists: "add milk and eggs to my shopping list", "what's on my to-do list", "remove eggs
 * from the shopping list", "I bought milk", "clear my shopping list", "create a list called
 * packing", "what lists do I have".
 *
 * Runs before the built-ins because item names ("alarm clock", "call the bank", "torch light")
 * would otherwise trigger the alarm/call/torch commands; the patterns are anchored to the whole
 * sentence so nothing else is caught.
 */
public class ListsFeature implements Feature {
    private static final int MAX_READ = 15;

    @Override
    public String id() {
        return "lists";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        ListCommand cmd = ListsParser.parse(command);
        if (cmd == null) return false;
        if (!cmd.onlyIfListed) return true;
        ListBook cached = ListsStore.cached();
        if (cached == null) return false;
        for (String item : cmd.items) if (cached.listContaining(null, item) != null) return true;
        return false;
    }

    @Override
    public void handle(Conversation c, String command) {
        ListCommand cmd = ListsParser.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், எந்த பட்டியல் என்று புரியவில்லை.", "Sorry, I didn't catch which list."));
            return;
        }
        Context ctx = c.context();
        ListBook book = ListsStore.load(ctx);
        switch (cmd.action) {
            case ADD: add(c, ctx, book, cmd); break;
            case READ: read(c, book, cmd.list); break;
            case REMOVE: remove(c, ctx, book, cmd, false); break;
            case DONE: remove(c, ctx, book, cmd, true); break;
            case CLEAR: clear(c, ctx, cmd.list); break;
            case CREATE: create(c, ctx, book, cmd.list); break;
            case SHOW_LISTS: default: showLists(c, book); break;
        }
    }

    private void add(Conversation c, Context ctx, ListBook book, ListCommand cmd) {
        String list = cmd.list != null ? cmd.list : ListsParser.guessList(cmd.items);
        boolean isNew = !book.exists(list);
        List<String> added = book.add(list, cmd.items);
        ListsStore.save(ctx, book);
        List<String> dupes = new ArrayList<>();
        for (String i : cmd.items) if (!added.contains(i)) dupes.add(i);
        StringBuilder sb = new StringBuilder();
        if (!added.isEmpty()) {
            sb.append(isNew ? "I've started a new " + ListsParser.spoken(list) + " with " : "Added ")
                    .append(ListsParser.joinSpoken(added, "and"))
                    .append(isNew ? "" : " to your " + ListsParser.spoken(list)).append(".");
        }
        if (!dupes.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(ListsParser.joinSpoken(dupes, "and"))
                    .append(dupes.size() == 1 ? " is" : " are").append(" already on your ")
                    .append(ListsParser.spoken(list)).append(added.isEmpty() ? "." : ".");
        }
        sb.append(" It now has ").append(count(book.items(list).size())).append('.');
        Say.reply(c, sb.toString());
    }

    private void read(Conversation c, ListBook book, String list) {
        if (list == null) {
            // "What's on my list": read the only non-empty list, else say which lists have items.
            List<String> nonEmpty = new ArrayList<>();
            for (Map.Entry<String, List<String>> e : book.all().entrySet()) if (!e.getValue().isEmpty()) nonEmpty.add(e.getKey());
            if (nonEmpty.isEmpty()) {
                c.reply(c.t("உங்கள் பட்டியல்கள் எல்லாம் காலியாக உள்ளன.", "All your lists are empty."));
                return;
            }
            if (nonEmpty.size() == 1) {
                read(c, book, nonEmpty.get(0));
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (String name : nonEmpty) sb.append(readOne(name, book.items(name))).append(' ');
            Say.reply(c, sb.toString().trim());
            return;
        }
        if (!book.exists(list)) {
            Say.reply(c, "You don't have a " + ListsParser.spoken(list) + ". Your lists are "
                    + ListsParser.joinSpoken(new ArrayList<>(book.all().keySet()), "and") + ".");
            return;
        }
        List<String> items = book.items(list);
        if (items.isEmpty()) {
            Say.reply(c, "Your " + ListsParser.spoken(list) + " is empty.");
            return;
        }
        Say.reply(c, readOne(list, items));
    }

    private static String readOne(String list, List<String> items) {
        if (items.isEmpty()) return "Your " + ListsParser.spoken(list) + " is empty.";
        List<String> shown = items.size() > MAX_READ ? items.subList(0, MAX_READ) : items;
        String s = "Your " + ListsParser.spoken(list) + " has " + count(items.size()) + ": "
                + ListsParser.joinSpoken(shown, "and") + ".";
        if (items.size() > MAX_READ) s += " And " + (items.size() - MAX_READ) + " more.";
        return s;
    }

    private void remove(Conversation c, Context ctx, ListBook book, ListCommand cmd, boolean done) {
        List<String> removed = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        String usedList = cmd.list;
        for (String item : cmd.items) {
            String list = book.listContaining(cmd.list, item);
            String r = list == null ? null : book.remove(list, item);
            if (r == null) {
                missing.add(item);
            } else {
                removed.add(r);
                usedList = list;
            }
        }
        if (!removed.isEmpty()) ListsStore.save(ctx, book);
        StringBuilder sb = new StringBuilder();
        if (!removed.isEmpty()) {
            sb.append(done ? "Ticked off " : "Removed ").append(ListsParser.joinSpoken(removed, "and"))
                    .append(done ? " from your " : " from your ").append(ListsParser.spoken(usedList)).append(".");
            int left = book.items(usedList).size();
            sb.append(left == 0 ? " The list is now empty." : " " + count(left) + " left.");
        }
        if (!missing.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append("I couldn't find ").append(ListsParser.joinSpoken(missing, "or"))
                    .append(cmd.list != null && book.exists(cmd.list) ? " on your " + ListsParser.spoken(cmd.list) : " on your lists")
                    .append(removed.isEmpty() ? "." : ".");
        }
        Say.reply(c, sb.toString());
    }

    private void clear(Conversation c, Context ctx, String list) {
        ListBook book = ListsStore.load(ctx);
        if (!book.exists(list)) {
            Say.reply(c, "You don't have a " + ListsParser.spoken(list) + ".");
            return;
        }
        int n = book.items(list).size();
        boolean custom = !ListBook.isDefault(list);
        if (n == 0 && !custom) {
            Say.reply(c, "Your " + ListsParser.spoken(list) + " is already empty.");
            return;
        }
        String question = custom
                ? "Delete your " + ListsParser.spoken(list) + (n == 0 ? "" : " and its " + count(n)) + "?"
                : "Clear all " + count(n) + " from your " + ListsParser.spoken(list) + "?";
        Say.ask(c, question, reply -> {
            if (c.isYes(reply)) {
                // Reload: the list may have changed while we waited for the answer.
                ListBook fresh = ListsStore.load(ctx);
                fresh.clear(list);
                ListsStore.save(ctx, fresh);
                Say.reply(c, custom ? "Done. I've deleted your " + ListsParser.spoken(list) + "."
                        : "Done. Your " + ListsParser.spoken(list) + " is now empty.");
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, பட்டியலை அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep the list as it is."));
                return true;
            }
            return false;
        });
    }

    private void create(Conversation c, Context ctx, ListBook book, String list) {
        if (book.exists(list)) {
            int n = book.items(list).size();
            Say.reply(c, "You already have a " + ListsParser.spoken(list)
                    + (n == 0 ? ", and it's empty." : " with " + count(n) + "."));
            return;
        }
        book.ensure(list);
        ListsStore.save(ctx, book);
        Say.reply(c, "Created your " + ListsParser.spoken(list) + ". Say 'add' followed by the items and 'to my "
                + ListsParser.spoken(list) + "'.");
    }

    private void showLists(Conversation c, ListBook book) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : book.all().entrySet()) {
            int n = e.getValue().size();
            parts.add(e.getKey() + (n == 0 ? ", which is empty" : " with " + count(n)));
        }
        Say.reply(c, "You have " + parts.size() + " lists: " + ListsParser.joinSpoken(parts, "and") + ".");
    }

    private static String count(int n) {
        return n == 1 ? "1 item" : n + " items";
    }
}
