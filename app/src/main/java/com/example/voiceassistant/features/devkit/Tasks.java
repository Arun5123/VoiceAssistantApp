package com.example.voiceassistant.features.devkit;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The developer's task / ticket list with priority and due date; blockers live here too. Pure Java. */
public final class Tasks {
    private Tasks() {}

    public static final int HIGH = 1, MEDIUM = 2, LOW = 3;

    public static final class Task {
        public final long id;
        public final String text;
        public final int priority;
        /** Epoch day of the due date, or 0 for none. */
        public final long due;
        public final long createdDay;
        /** Epoch millis when finished, 0 while open. */
        public final long doneAt;
        public final boolean blocker;

        public Task(long id, String text, int priority, long due, long createdDay, long doneAt, boolean blocker) {
            this.id = id;
            this.text = WorkLog.clean(text);
            this.priority = priority < HIGH || priority > LOW ? MEDIUM : priority;
            this.due = due;
            this.createdDay = createdDay;
            this.doneAt = doneAt;
            this.blocker = blocker;
        }

        public boolean open() {
            return doneAt == 0;
        }

        public Task done(long at) {
            return new Task(id, text, priority, due, createdDay, at, blocker);
        }

        public Task reopened() {
            return new Task(id, text, priority, due, createdDay, 0, blocker);
        }
    }

    public static String encode(List<Task> tasks) {
        StringBuilder sb = new StringBuilder();
        for (Task t : tasks) {
            sb.append(t.id).append('\t').append(t.priority).append('\t').append(t.due).append('\t').append(t.createdDay).append('\t')
                    .append(t.doneAt).append('\t').append(t.blocker ? "B" : "T").append('\t').append(t.text).append('\n');
        }
        return sb.toString();
    }

    public static List<Task> decode(String text) {
        List<Task> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", 7);
            if (p.length < 7 || p[6].trim().isEmpty()) continue;
            try {
                out.add(new Task(Long.parseLong(p[0]), p[6], Integer.parseInt(p[1]), Long.parseLong(p[2]), Long.parseLong(p[3]), Long.parseLong(p[4]), p[5].equals("B")));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    /** Open tasks (not blockers), most urgent first: priority, then due date (none last), then oldest. */
    public static List<Task> open(List<Task> all) {
        List<Task> out = new ArrayList<>();
        for (Task t : all) if (t.open() && !t.blocker) out.add(t);
        Collections.sort(out, (a, b) -> {
            if (a.priority != b.priority) return Integer.compare(a.priority, b.priority);
            long da = a.due == 0 ? Long.MAX_VALUE : a.due;
            long db = b.due == 0 ? Long.MAX_VALUE : b.due;
            if (da != db) return Long.compare(da, db);
            return Long.compare(a.id, b.id);
        });
        return out;
    }

    public static List<Task> blockers(List<Task> all) {
        List<Task> out = new ArrayList<>();
        for (Task t : all) if (t.open() && t.blocker) out.add(t);
        return out;
    }

    public static boolean carriedOver(Task t, LocalDate today) {
        return t.open() && t.createdDay < today.toEpochDay();
    }

    private static final Set<String> STOP = new HashSet<>(java.util.Arrays.asList("the", "a", "an", "my", "task", "ticket", "to", "of", "for", "on", "in", "and",
            "as", "is", "it", "this", "that", "please", "done", "complete", "completed", "finished", "finish", "mark", "delete", "remove", "cancel", "drop"));

    private static String stem(String w) {
        if (w.length() > 4 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 3 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s")) return w.substring(0, w.length() - 1);
        return w;
    }

    private static Set<String> words(String s) {
        Set<String> out = new HashSet<>();
        for (String w : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").split(" ")) {
            if (w.isEmpty() || STOP.contains(w)) continue;
            out.add(stem(w));
        }
        return out;
    }

    /** The open task that best matches the words (at least half of them), or null. */
    public static Task find(List<Task> all, String query, boolean includeBlockers) {
        Set<String> q = words(query);
        if (q.isEmpty()) return null;
        Task best = null;
        double bestScore = 0;
        for (Task t : all) {
            if (!t.open() || (t.blocker && !includeBlockers)) continue;
            Set<String> w = words(t.text);
            int hit = 0;
            for (String x : q) if (w.contains(x)) hit++;
            double score = hit / (double) q.size();
            if (hit > 0 && score >= 0.5 && score > bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best;
    }

    public static Say priority(int p) {
        return p == HIGH ? new Say("high priority", "அதிக முன்னுரிமை") : p == LOW ? new Say("low priority", "குறைந்த முன்னுரிமை") : new Say("normal priority", "சாதாரண முன்னுரிமை");
    }

    public static Say added(Task t, LocalDate today) {
        String en = "Added task: " + t.text + ", " + priority(t.priority).en;
        String ta = "வேலை சேர்த்தேன்: " + t.text + ", " + priority(t.priority).ta;
        if (t.due != 0) {
            Say d = DevDates.say(LocalDate.ofEpochDay(t.due), today);
            en += ", due " + d.en;
            ta += ", " + d.ta + " வரை";
        }
        return new Say(en + ".", ta + ".");
    }

    private static Say line(Task t, LocalDate today) {
        String en = t.text;
        String ta = t.text;
        if (t.priority == HIGH) {
            en += ", high priority";
            ta += ", அதிக முன்னுரிமை";
        }
        if (t.due != 0) {
            LocalDate due = LocalDate.ofEpochDay(t.due);
            if (due.isBefore(today)) {
                en += ", overdue";
                ta += ", தாமதம்";
            } else {
                Say d = DevDates.say(due, today);
                en += ", due " + d.en;
                ta += ", " + d.ta + " வரை";
            }
        }
        return new Say(en, ta);
    }

    /** "What's on my plate": the top tasks in order, with carry-over mentioned. */
    public static Say plate(List<Task> all, LocalDate today, int max) {
        List<Task> open = open(all);
        if (open.isEmpty()) return new Say("Nothing is on your plate. Say add task, then the task, to add one.", "உங்கள் பட்டியலில் எதுவும் இல்லை. சேர்க்க \"add task\" என்று சொல்லி வேலையைக் கூறுங்கள்.");
        int shown = Math.min(open.size(), max);
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        int carried = 0;
        for (int i = 0; i < shown; i++) {
            Say l = line(open.get(i), today);
            en.add(l.en);
            ta.add(l.ta);
        }
        for (Task t : open) if (carriedOver(t, today)) carried++;
        String e = "You have " + open.size() + (open.size() == 1 ? " open task: " : " open tasks: ") + WorkLog.join(en, false) + "." + (open.size() > shown ? " And " + (open.size() - shown) + " more." : "");
        String t = "உங்களிடம் " + open.size() + " திறந்த வேலைகள்: " + WorkLog.join(ta, true) + "." + (open.size() > shown ? " மேலும் " + (open.size() - shown) + "." : "");
        if (carried > 0) {
            e += " " + carried + (carried == 1 ? " is" : " are") + " carried over from earlier days.";
            t += " " + carried + " முந்தைய நாட்களிலிருந்து தொடர்கின்றன.";
        }
        return new Say(e, t);
    }

    public static List<String> topLines(List<Task> all, LocalDate today, int max, boolean tamil) {
        List<Task> open = open(all);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, open.size()); i++) out.add(line(open.get(i), today).pick(tamil));
        return out;
    }
}
