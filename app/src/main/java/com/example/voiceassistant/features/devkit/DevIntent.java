package com.example.voiceassistant.features.devkit;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a developer's sentence asks. Pure Java; input is the normalized English command (lower case, no
 * punctuation except : . ' @ /). Null when it isn't ours. Every pattern needs a developer word (log work,
 * stand-up, task/ticket, a tool name, "stack overflow"...), so everyday sentences stay where they were.
 */
public final class DevIntent {
    public enum Type {
        LOG_WORK, WORK_DAY, STANDUP, WEEK_SUMMARY, LOG_DELETE_LAST,
        BLOCKER_ADD, BLOCKERS_LIST, BLOCKER_CLEAR,
        TASK_ADD, TASK_LIST, TASK_DONE, TASK_DELETE, MORNING_TASKS_ON, MORNING_TASKS_OFF,
        CHEAT,
        BASE, EPOCH_TO_DATE, EPOCH_NOW, DATE_TO_EPOCH, BYTES, CRON, BASE64, URL_CODE, JSON_ESCAPE, ZONE, SPRINT,
        STACK_SEARCH, STATUS, VERSION,
        POMODORO, BREAKS_ON, BREAKS_OFF, END_DAY, EVENT_ADD, EVENT_LIST, EVENT_CANCEL, ONCALL_ON, ONCALL_STATUS, ONCALL_OFF
    }

    public final Type type;
    /** The text of a log entry, task, blocker, query, library, service or event. */
    public final String text;
    /** Minutes (log duration, break interval); 0 for none. */
    public final int minutes;
    /** Priority for tasks (1 high, 2 medium, 3 low) or 0 for none. */
    public final int priority;
    /** A day (work log day, task due date, event day) or null. */
    public final LocalDate date;
    /** Small words: "encode"/"decode", event kind, service, filter... */
    public final String word;
    /** The week offset for summaries: 0 this week, -1 last week. */
    public final int weekOffset;

    private DevIntent(Type type, String text, int minutes, int priority, LocalDate date, String word, int weekOffset) {
        this.type = type;
        this.text = text == null ? "" : text.trim();
        this.minutes = minutes;
        this.priority = priority;
        this.date = date;
        this.word = word == null ? "" : word;
        this.weekOffset = weekOffset;
    }

    private static DevIntent of(Type t) {
        return new DevIntent(t, "", 0, 0, null, "", 0);
    }

    private static DevIntent text(Type t, String text) {
        return new DevIntent(t, text, 0, 0, null, "", 0);
    }

    private static DevIntent word(Type t, String word) {
        return new DevIntent(t, "", 0, 0, null, word, 0);
    }

    private static DevIntent textWord(Type t, String text, String word) {
        return new DevIntent(t, text, 0, 0, null, word, 0);
    }

    public static DevIntent parse(String command) {
        return parse(command, LocalDate.now());
    }

    public static DevIntent parse(String command, LocalDate today) {
        if (command == null) return null;
        String c = Jargon.fix(command.trim().toLowerCase(Locale.ROOT)).replaceAll("^(?:hey |ok |okay )?(?:jarvis )?(?:please )?", "").trim();
        if (c.isEmpty()) return null;
        DevIntent i;
        if ((i = workRhythm(c, today)) != null) return i;
        if ((i = workLog(c, today)) != null) return i;
        if ((i = tasks(c, today)) != null) return i;
        if ((i = online(c)) != null) return i;
        if ((i = converters(c, today)) != null) return i;
        if (CheatSheet.lookup(c) != null) return of(Type.CHEAT);
        return null;
    }

    // ------------------------------------------------------------------ work log

    private static final Pattern LOG_A = Pattern.compile("^(?:log|add|put|write|record|note)(?: this| that| it| something)?(?: down)?(?: to| in| into| on)?(?: my| the)? work ?log(?: entry)?(?: that| about| saying)? ?:? ?(.+)$");
    private static final Pattern LOG_B = Pattern.compile("^(?:log|record|note|write down)(?: my)? work(?: done)?(?: that| about| today)?:? ?(.+)$");
    private static final Pattern LOG_C = Pattern.compile("^(?:log|record) (\\d+(?:\\.\\d+)?|an?|half an?|one|two|three|four) (hours?|hrs?|minutes?|mins?) (?:on|for|of|working on|spent on) (.+)$");
    private static final Pattern LOG_D = Pattern.compile("^timesheet entry:? (.+)$");
    private static final Pattern LOG_TAIL = Pattern.compile("(.*?)(?: for| took| taking)? (\\d+(?:\\.\\d+)?|an?|half an?|one|two|three|four) (hours?|hrs?|minutes?|mins?)$");

    private static int minutesOf(String n, String unit) {
        double v;
        switch (n) {
            case "a": case "an": case "one": v = 1; break;
            case "half a": case "half an": v = 0.5; break;
            case "two": v = 2; break;
            case "three": v = 3; break;
            case "four": v = 4; break;
            default: v = Double.parseDouble(n);
        }
        return (int) Math.round(unit.startsWith("h") ? v * 60 : v);
    }

    private static DevIntent logEntry(String text) {
        String t = text.trim().replaceAll("^(?:i |today i |that i )", "").trim();
        int minutes = 0;
        Matcher m = LOG_TAIL.matcher(t);
        if (m.matches() && !m.group(1).trim().isEmpty()) {
            minutes = minutesOf(m.group(2), m.group(3));
            t = m.group(1).trim();
        }
        if (t.isEmpty()) return null;
        return new DevIntent(Type.LOG_WORK, t, minutes, 0, null, "", 0);
    }

    private static final String DAY_NAMES = "monday|tuesday|wednesday|thursday|friday|saturday|sunday";

    /** The most recent such weekday strictly before today ("on monday" said on Wednesday is two days ago). */
    static LocalDate pastDay(DayOfWeek dow, LocalDate today) {
        return today.with(TemporalAdjusters.previous(dow));
    }

    private static DevIntent dayOf(String c, LocalDate today) {
        if (c.contains("yesterday")) return new DevIntent(Type.WORK_DAY, "", 0, 0, today.minusDays(1), "", 0);
        if (c.matches(".*\\b(?:today|this morning|so far)\\b.*")) return new DevIntent(Type.WORK_DAY, "", 0, 0, today, "", 0);
        if (c.contains("day before yesterday")) return new DevIntent(Type.WORK_DAY, "", 0, 0, today.minusDays(2), "", 0);
        Matcher m = Pattern.compile("\\b(?:on |last )?(" + DAY_NAMES + ")\\b").matcher(c);
        if (m.find()) return new DevIntent(Type.WORK_DAY, "", 0, 0, pastDay(DayOfWeek.valueOf(m.group(1).toUpperCase(Locale.ROOT)), today), "", 0);
        return null;
    }

    private static DevIntent workLog(String c, LocalDate today) {
        Matcher m;
        if ((m = LOG_C.matcher(c)).matches() && !c.contains(" list")) {
            return new DevIntent(Type.LOG_WORK, m.group(3).trim(), minutesOf(m.group(1), m.group(2)), 0, null, "", 0);
        }
        if ((m = LOG_A.matcher(c)).matches()) return logEntry(m.group(1));
        if ((m = LOG_B.matcher(c)).matches()) return logEntry(m.group(1));
        if ((m = LOG_D.matcher(c)).matches()) return logEntry(m.group(1));
        if (c.matches("^(?:delete|remove|undo|scratch)(?: my| the)? last (?:work ?log|log) entry$|^(?:delete|remove|undo) (?:my )?last work ?log(?: entry)?$")) return of(Type.LOG_DELETE_LAST);
        // stand-up
        if (c.matches("^(?:please )?(?:give me|prepare|get|write|draft|make|read|tell me|help me with|what(?:'s| is)|show me|do|ready|summari[sz]e|generate)(?: me)?(?: my| the| a| today's| our)?(?: daily)? (?:stand ?up|scrum)(?: notes| update| summary| report| prep| points| status)?(?: for today)?$")
                || c.matches("^(?:my |the )?(?:daily )?(?:stand ?up|scrum)(?: notes| update| summary| report| prep| points)$")
                || c.matches("^what (?:should|do) i (?:say|tell|report|share|present) (?:in|at|for|during) (?:the |my |our |today's )?(?:daily )?(?:stand ?up|scrum)$")
                || c.matches("^(?:prepare|ready|get) me for (?:the |my |our |today's )?(?:daily )?(?:stand ?up|scrum)$")) {
            return of(Type.STANDUP);
        }
        // week summary
        if (c.matches(".*\\b(?:weekly (?:work )?(?:summary|report|timesheet)|week(?:ly)? work summary|timesheet|(?:summari[sz]e|summary of|recap) (?:of )?my (?:work )?week|work summary (?:for|of) (?:the|this|last) week)\\b.*")
                || c.matches("^what (?:did|have) i (?:do|done|work on|worked on|get done|got done|achieve|achieved) (?:this|last) week$")
                || c.matches("^(?:show|give|read)(?: me)? my (?:work )?week(?:ly)?(?: summary| log)?$")) {
            int off = c.contains("last week") || c.contains("previous week") ? -1 : 0;
            return new DevIntent(Type.WEEK_SUMMARY, "", 0, 0, null, "", off);
        }
        // work log of a day
        if (c.matches("^what (?:did|have) i (?:do|done|work on|worked on|get done|got done|finish|finished|complete|completed|ship|shipped|code|log|logged)(?: (?:on|at|in) work)?(?: (?:yesterday|today|so far|this morning|on " + DAY_NAMES + "|last " + DAY_NAMES + "|day before yesterday))?$")
                || c.matches("^(?:show|read|open|give|what is|what's)(?: me)? (?:my )?work ?log(?: (?:for|of|from|on))?(?: (?:yesterday|today|" + DAY_NAMES + "|last " + DAY_NAMES + "))?$")
                || c.matches("^my work ?log(?: (?:for|of|from|on))?(?: (?:yesterday|today|" + DAY_NAMES + "|last " + DAY_NAMES + "))?$")
                || c.matches("^work ?log(?: (?:for|of|from|on))? (?:yesterday|today|" + DAY_NAMES + "|last " + DAY_NAMES + ")$")) {
            DevIntent d = dayOf(c, today);
            return d != null ? d : new DevIntent(Type.WORK_DAY, "", 0, 0, today, "", 0);
        }
        // blockers
        if ((m = Pattern.compile("^(?:i am|i'm|im|we are|we're|i'm currently|i am currently) (?:currently )?blocked (?:on|by|because of|because|due to|waiting for) (.+)$").matcher(c)).matches()) return text(Type.BLOCKER_ADD, m.group(1));
        if ((m = Pattern.compile("^(?:add|log|note|record|raise|create)(?: a| another| new)? blocker:? ?(?:is |that |for |about )?(.+)$").matcher(c)).matches()) return text(Type.BLOCKER_ADD, m.group(1));
        if ((m = Pattern.compile("^(?:remove|clear|resolve|resolved|delete|drop)(?: the| my)? blocker (?:on |for |about )?(.+)$").matcher(c)).matches()) return textWord(Type.BLOCKER_CLEAR, m.group(1), "one");
        if (c.matches("^(?:clear|remove|delete|resolve|reset) (?:all )?(?:my |the )?blockers$|^i(?:'m| am) (?:no longer|not) blocked(?: any ?more)?$|^no more blockers$|^i(?:'m| am) unblocked$")) return textWord(Type.BLOCKER_CLEAR, "", "all");
        if (c.matches("^(?:what (?:are|is) my|any|do i have any|list my|show my|read my|my) blockers?(?: today| now)?$|^what(?:'s| is) blocking me$")) return of(Type.BLOCKERS_LIST);
        return null;
    }

    // ------------------------------------------------------------------ tasks

    private static final String DEV_VOCAB = "pr|prs|pull request|pull requests|ticket|tickets|task|bug|bugfix|bug fix|review|merge|deploy|deployment|release|build|code|jira|issue|story|sprint|refactor|"
            + "unit tests?|tests?|hotfix|migration|api|endpoint|feature|branch|commit|ci|pipeline|documentation|spike|estimate|retro|design doc|code review";
    private static final Pattern PRI_HIGH = Pattern.compile("\\b(?:(?:high|top|urgent|critical|highest) priority|priority (?:is )?(?:high|top|urgent|1|one)|p1|urgent|critical|asap)\\b");
    private static final Pattern PRI_LOW = Pattern.compile("\\b(?:low priority|priority (?:is )?(?:low|3|three)|p3|when i get time|whenever|someday)\\b");
    private static final Pattern PRI_MED = Pattern.compile("\\b(?:(?:medium|normal|regular|mid) priority|priority (?:is )?(?:medium|normal|2|two)|p2)\\b");
    private static final Pattern ADD_TASK = Pattern.compile("^(?:add|create|new|make|put|log|raise|open|start)(?: me)?(?: a| an| another| the| one more)? ?(?:(?:high|low|medium|normal|urgent|critical|top|p1|p2|p3)(?: priority)?)?"
            + "(?: (?:high|low|medium|normal|urgent|critical|top)(?: priority)?)? ?(?:task|ticket|work item|jira ticket|jira|dev task|todo item)\\b(?: (?:for me|called|named|titled|to|that|about|saying|is|:))* ?:? ?(.*)$");
    private static final Pattern TASK_FIRST = Pattern.compile("^(?:new )?task:? (?!list\\b|manager\\b|bar\\b|killer\\b|switch)(.{3,})$");

    private static boolean notDevTask(String c) {
        return c.matches(".*\\b(?:list|lists|reminder|remind|calendar|event|appointment|note|notes|memo|shopping|grocery|groceries|habit|alarm|timer|bill)\\b.*");
    }

    private static DevIntent taskText(String raw, LocalDate today, int leadPriority) {
        String t = raw.trim();
        int pri = leadPriority;
        if (pri == 0 && PRI_HIGH.matcher(t).find()) pri = Tasks.HIGH;
        else if (pri == 0 && PRI_LOW.matcher(t).find()) pri = Tasks.LOW;
        else if (pri == 0 && PRI_MED.matcher(t).find()) pri = Tasks.MEDIUM;
        t = PRI_HIGH.matcher(t).replaceAll(" ");
        t = PRI_LOW.matcher(t).replaceAll(" ");
        t = PRI_MED.matcher(t).replaceAll(" ");
        DevDates.Found f = DevDates.find(t, today);
        LocalDate due = f == null ? null : f.date;
        if (f != null) t = DevDates.strip(t, f);
        t = t.replaceAll("\\b(?:due|deadline|by|before|on|and|with)\\s*$", "").replaceAll("^(?:to|that|about|:)\\s+", "").replaceAll("\\s+", " ").replaceAll("[,:]\\s*$", "").replaceAll("\\s+,", ",").trim();
        t = t.replaceAll("^[,:]\\s*", "").replaceAll("[,]\\s*$", "").trim();
        if (t.length() < 2) return null;
        return new DevIntent(Type.TASK_ADD, t, 0, pri == 0 ? Tasks.MEDIUM : pri, due, "", 0);
    }

    private static DevIntent tasks(String c, LocalDate today) {
        Matcher m;
        if (!notDevTask(c)) {
            if ((m = ADD_TASK.matcher(c)).matches() && !m.group(1).trim().isEmpty()) {
                // keep the priority said before the word "task" ("add a high priority task to ...")
                int at = c.indexOf(m.group(1).isEmpty() ? "\u0000" : m.group(1));
                String lead = c.substring(0, at < 0 ? c.length() : at);
                int leadPri = lead.matches(".*\\b(?:high|urgent|critical|top|p1)\\b.*") ? Tasks.HIGH : lead.matches(".*\\b(?:low|p3)\\b.*") ? Tasks.LOW : lead.matches(".*\\b(?:medium|normal|p2)\\b.*") ? Tasks.MEDIUM : 0;
                DevIntent t = taskText(m.group(1), today, leadPri);
                if (t != null) return t;
            }
            if ((m = TASK_FIRST.matcher(c)).matches()) {
                DevIntent t = taskText(m.group(1), today, 0);
                if (t != null) return t;
            }
        }
        if (c.matches("^(?:what(?:'s| is| all is)|whats) on my plate(?: today| now| this week| tomorrow)?$|^(?:show|read|tell)(?: me)? my plate$|^my plate$|^what(?:'s| is) on my (?:work )?plate(?: today| now)?$")) return of(Type.TASK_LIST);
        if (c.matches("^(?:what|which|list|show|read|give|tell)?(?: me)?(?: are| is| do i have| my| all)? ?(?:my |the )?(?:open |pending |high priority |urgent |today's |work |dev |developer |jira )*(?:work tasks|dev tasks|developer tasks|work items|jira tickets|(?:open|pending|work|dev|jira|developer|high priority|urgent) tickets)(?: do i have| i have| for today| today| left| pending| open)*$")
                || c.matches("^what (?:open |work |dev )?(?:tickets|dev tasks|work tasks) do i have(?: today| left| open)?$") && !c.contains("movie") && !c.contains("train") && !c.contains("flight")
                || c.matches("^(?:show|list|read)(?: me)? my (?:high priority|urgent) (?:work |dev )?tasks$")) {
            return word(Type.TASK_LIST, c.matches(".*\\b(?:high priority|urgent)\\b.*") ? "high" : "");
        }
        // "my tasks", "what are my tasks", "show my tasks", "task list": nobody else owned them (they used to end in a web search offer)
        if (c.matches("^(?:what(?: are|'s| is)|whats|show|list|read|tell|give)?(?: me)? ?(?:all )?my (?:open |pending |today's |current |remaining |outstanding )?(?:tasks|task list)(?: do i have| i have| for today| today| left| pending| open| now| please)*$")
                || c.matches("^(?:what(?:'s| is) on |show |read |open |check )?(?:my |the )?(?:task list|tasks)(?: please)?$") && !c.matches("^(?:the )?tasks$")
                || c.matches("^what(?:'s| is) (?:on )?my task list$")) {
            return word(Type.TASK_LIST, "");
        }
        // done
        if ((m = Pattern.compile("^(?:mark|set|tick|check)(?: off)?(?: the| my| that| this)? (?:task |ticket )?(.+?)(?: as| to| is)? (?:done|complete|completed|finished|closed)$").matcher(c)).matches() && hasDevWord(m.group(1) + " " + c)) {
            return text(Type.TASK_DONE, m.group(1));
        }
        if ((m = Pattern.compile("^(?:i )?(?:finished|completed|closed|wrapped up|done with|have finished|have completed|just finished|just completed|got done with)(?: the| my| that| with)? ?(?:task |ticket )?(.+)$").matcher(c)).matches() && hasDevWord(m.group(1))) {
            return text(Type.TASK_DONE, m.group(1));
        }
        if ((m = Pattern.compile("^(?:complete|close|finish|tick off|check off|done)(?: the| my)? (?:task|ticket) (.+)$").matcher(c)).matches()) return text(Type.TASK_DONE, m.group(1));
        if ((m = Pattern.compile("^(?:the |my )?(.+?) (?:task |ticket )?is (?:done|complete|completed|finished|merged|deployed)$").matcher(c)).matches() && hasDevWord(m.group(1)) && !notDevTask(c)) {
            return text(Type.TASK_DONE, m.group(1));
        }
        if ((m = Pattern.compile("^(?:delete|remove|cancel|drop|discard|scrap)(?: the| my)? (?:task|ticket) (?:called |named |about |for )?(.+)$").matcher(c)).matches() && !notDevTask(c)) return text(Type.TASK_DELETE, m.group(1));
        if (c.matches("^(?:turn on|start|enable|switch on|give me) (?:the )?(?:my )?morning task (?:summary|summaries|notes?|notifications?|carry ?over)(?: please)?$")) return of(Type.MORNING_TASKS_ON);
        if (c.matches("^(?:turn off|stop|disable|switch off|no more) (?:the )?(?:my )?morning task (?:summary|summaries|notes?|notifications?|carry ?over)(?: please)?$")) return of(Type.MORNING_TASKS_OFF);
        return null;
    }

    private static boolean hasDevWord(String s) {
        return Pattern.compile("\\b(?:" + DEV_VOCAB + ")\\b").matcher(s).find();
    }

    // ------------------------------------------------------------------ online

    private static final Pattern STACK = Pattern.compile("^(?:please )?(?:(?:search|ask|check|look up|look|find|google|query)(?: for| on| in| at)? )?(?:(?:on |in |at |from |with )?stack overflow)(?: for| about| on| says? about| answer for| answer to| answer on)? ?:? ?(.+)$");
    private static final Pattern STACK2 = Pattern.compile("^(?:search|ask|check|look up|find)(?: for)? (.+?) (?:on|in|at|from|with) stack overflow$");
    private static final Pattern STACK3 = Pattern.compile("^what does stack overflow say about (.+)$");

    static final String SERVICES = "github|git hub|npm|cloudflare|docker hub|docker|jira|bitbucket|atlassian|vercel|netlify|pypi|python package index|aws|amazon web services|azure|google cloud|gcp|slack|discord";
    private static final Pattern STATUS_IS = Pattern.compile("^(?:is|are) (" + SERVICES + ")(?: (?:registry|actions|pages|api|website|site|server|servers|services))? (?:down|up|working|okay|ok|having (?:issues|problems|trouble|an outage|outage)|facing (?:issues|problems|an outage)|not working|broken|slow|reachable|available)(?: right now| today| now| for everyone| for you)?$");
    private static final Pattern STATUS_OF = Pattern.compile("^(?:what is |what's |whats |check |show |give me |tell me )?(?:the )?(" + SERVICES + ") (?:status|outage|outages|incidents?)(?: page)?(?: right now| today| now)?$|^(?:any |is there an? )(?:outage|incident|issues?|problems?) (?:on|at|with|in) (" + SERVICES + ")(?: right now| today| now)?$|^(?:check|show|what is|what's) (?:the )?status of (" + SERVICES + ")$");
    private static final Pattern VERSION_A = Pattern.compile("^(?:what is |what's |whats |tell me |give me |find |check |show me )?(?:the )?(?:latest|newest|current|last)(?: stable| lts| release)? (?:version|release)(?: number)? (?:of|for) (.+?)(?: (?:in|on|from) (?:maven|npm|pypi|pip|maven central|node))?$");
    private static final Pattern VERSION_B = Pattern.compile("^(?:what is |what's |whats |tell me |give me |find |check |show me )?(?:the )?(?:latest|newest|current)(?: stable| lts)? (.+?) (?:version|release)(?: number)?(?: (?:in|on|from) (?:maven|npm|pypi|pip|maven central|node))?$");
    private static final Pattern VERSION_C = Pattern.compile("^(?:what is |what's |whats |which is |tell me )?(?:the )?(?:latest|newest) (?:version|release)$");
    private static final Pattern VERSION_D = Pattern.compile("^(?:what|which) version of (.+?) is (?:the )?(?:latest|newest|current|out)(?: now)?$|^(?:what|which) is the (?:latest|current|newest) (?:stable )?(.+?) (?:on|in|from) (?:maven|npm|pypi|pip)$");

    private static DevIntent online(String c) {
        Matcher m;
        String q = null;
        if (c.contains("stack overflow")) {
            if ((m = STACK3.matcher(c)).matches()) q = m.group(1);
            else if ((m = STACK2.matcher(c)).matches()) q = m.group(1);
            else if ((m = STACK.matcher(c)).matches()) q = m.group(1);
            if (q != null) {
                q = q.replaceAll("^(?:how|what)(?:'s| is)? (?:do i|do you|do we|can i|can you|to) ", "how to ").trim();
                if (q.length() >= 3) return text(Type.STACK_SEARCH, q);
            }
            if (c.matches("^(?:search|ask|check|use)(?: on)? stack overflow$")) return text(Type.STACK_SEARCH, "");
        }
        if ((m = STATUS_IS.matcher(c)).matches()) return text(Type.STATUS, m.group(1));
        if ((m = STATUS_OF.matcher(c)).matches()) return text(Type.STATUS, m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3));
        if ((m = VERSION_A.matcher(c)).matches()) return versionOf(m.group(1), c);
        if ((m = VERSION_B.matcher(c)).matches()) return versionOf(m.group(1), c);
        if ((m = VERSION_D.matcher(c)).matches()) return versionOf(m.group(1) != null ? m.group(1) : m.group(2), c);
        return null;
    }

    private static DevIntent versionOf(String lib, String whole) {
        String l = lib.replaceAll("\\b(?:the|library|package|framework|dependency|module|java|jar|release|stable|lts)\\b", " ").replaceAll("\\s+", " ").trim();
        String eco = whole.matches(".*\\b(?:npm|node|nodejs|javascript)\\b.*") ? "npm" : whole.matches(".*\\b(?:pypi|pip|python)\\b.*") ? "pypi" : whole.matches(".*\\bmaven\\b.*") ? "maven" : "";
        String original = lib.replaceAll("\\s+", " ").trim();
        if (l.isEmpty()) l = original;
        l = l.replaceAll("\\b(?:in|on|from|for) (?:maven|npm|pypi|pip|node)\\b", " ").replaceAll("\\s+", " ").trim();
        if (l.isEmpty() || l.length() > 40) return null;
        // an app such as "whatsapp" is not a library: only libraries, runtimes and named ecosystems are ours
        if (eco.isEmpty() && !Versions.recognizes(l)) return null;
        return textWord(Type.VERSION, l, eco);
    }

    // ------------------------------------------------------------------ converters

    private static DevIntent converters(String c, LocalDate today) {
        // sprint percentage
        if (c.matches(".*\\bsprint\\b.*") && c.matches(".*\\d+(?:\\.\\d+)? ?(?:out of|of|over|/) ?\\d+.*") && Convert.sprint(c) != null) return of(Type.SPRINT);
        // cron
        if (c.matches(".*\\bcron(?:tab)?\\b.*") && !c.matches(".*\\b(?:remind me|reminder|alarm)\\b.*")) {
            if (c.matches(".*\\b(?:explain|what does|what do|mean|means|meaning|decode|translate|expression|read|schedule|interpret|tell me|describe|write|create|generate|make|give|build|need|syntax|for)\\b.*")) return of(Type.CRON);
        }
        if (c.matches(".*\\b(?:every|at|on|daily|weekly) .*") && c.matches("^(?:write|create|generate|make|give me|build)(?: me)? (?:a |an |the )?(?:crontab|cron)(?: expression| schedule| entry| line| job)?\\b.*")) return of(Type.CRON);
        // base64 / url / json text codecs
        if (c.matches(".*\\bbase64\\b.*") && c.matches(".*\\b(?:encode|decode|encoding|decoding|convert|of|to|from)\\b.*")) {
            boolean dec = c.matches(".*\\b(?:decode|decoding|from base64|decrypt)\\b.*") || c.matches(".*\\bbase64 to (?:text|string|plain)\\b.*");
            return word(Type.BASE64, dec ? "decode" : "encode");
        }
        if (c.matches(".*\\b(?:url|percent) (?:encode|decode|encoding|decoding)\\b.*") || c.matches(".*\\b(?:encode|decode) (?:this |the |a )?(?:url|link)\\b.*") || c.matches(".*\\bpercent (?:encode|decode)\\b.*")) {
            return word(Type.URL_CODE, c.contains("decode") ? "decode" : "encode");
        }
        if (c.matches(".*\\bjson (?:escape|unescape|escaping|encode|string)\\b.*") || c.matches(".*\\b(?:escape|unescape) (?:this |the |a )?(?:text |string |it )?(?:for |as |in )?json\\b.*")) {
            return word(Type.JSON_ESCAPE, c.contains("unescape") ? "unescape" : "escape");
        }
        // epoch
        if (c.matches(".*\\b(?:epoch|unix time|unix timestamp|timestamp|unix epoch)\\b.*")) {
            if (c.matches(".*\\b\\d{9,13}\\b.*") && Convert.epochToDate(c) != null) return of(Type.EPOCH_TO_DATE);
            if (c.matches(".*\\b(?:now|current|right now|today|currently)\\b.*") && !c.matches(".*\\b(?:of|for) (?:tomorrow|yesterday|\\d).*") && !c.matches(".*\\b(?:" + String.join("|", new String[] {"january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"}) + ")\\b.*")) return of(Type.EPOCH_NOW);
            if (c.matches(".*\\b(?:what is|what's|whats|get|give me|show)(?: me)? the (?:current )?(?:epoch|unix|timestamp)(?: time| timestamp)?$") ) return of(Type.EPOCH_NOW);
            if (Convert.dateToEpoch(c, today) != null) return of(Type.DATE_TO_EPOCH);
            return null;
        }
        // bytes
        if (Convert.hasUnit(c) && c.matches(".*\\b(?:convert|how many|in|to|into)\\b.*") && Convert.bytes(c) != null && !c.matches(".*\\b(?:internet|data pack|plan|download speed|speed|bandwidth)\\b.*")) return of(Type.BYTES);
        // number bases
        if (c.matches(".*\\b(?:hex|hexadecimal|binary|octal|decimal)\\b.*") && c.matches(".*\\b(?:convert|to|in|into|as|what is|of)\\b.*") && Convert.base(c) != null) return of(Type.BASE);
        // time-zone meeting maths
        // only with a meeting word: plain "3 pm IST to EST" questions stay with the world clock
        if (c.matches(".*\\d.*") && c.matches(".*\\b(?:meeting|call|standup|stand up|sync|demo|scrum|retro|interview|catch up)\\b.*") && Convert.zoneConvert(c, today, PlaceLookup.fn()) != null) return of(Type.ZONE);
        return null;
    }

    // ------------------------------------------------------------------ work rhythm

    private static final Pattern POMO = Pattern.compile("^(?:start|begin|run|do|give me|let's do|lets do|set up|set)(?: a| an| the| my)? (?:pomodoro|focus session|focus time|pomodoro session)(?: timer)? (?:on|for|to work on|to finish|to fix|to do|to review|to write) (.+)$");
    private static final Pattern POMO2 = Pattern.compile("^(?:pomodoro|focus session) (?:on|for) (.+)$");
    private static final Pattern POMO3 = Pattern.compile("^(?:focus|work|concentrate) on (.+?) (?:with|using|in) (?:a )?(?:pomodoro|focus session)$");

    private static final String KINDS = "deploy(?:ment)?|release|code freeze|hotfix|go live|go-live|cutover|production push|production deployment|prod deployment|prod release";

    private static DevIntent workRhythm(String c, LocalDate today) {
        Matcher m;
        if ((m = POMO.matcher(c)).matches() || (m = POMO2.matcher(c)).matches() || (m = POMO3.matcher(c)).matches()) {
            String t = m.group(1).trim();
            if (!t.matches("^(?:\\d+|a|an|one|two|three|four|five|ten|twenty|twenty five|thirty|forty five|forty|fifty|sixty)? ?(?:minutes?|mins?|min|hours?|rounds?|hour|sessions?)(?: .*)?$") && t.length() >= 3) {
                return text(Type.POMODORO, t.replaceAll("^(?:the |my )", ""));
            }
        }
        if (c.matches(".*\\b(?:breaks?|stretch(?:es|ing)?|stretch breaks?|rest breaks?)\\b.*") && !c.matches(".*\\b(?:eye|eyes|water|sleep|bed|lunch|tea|coffee|dinner|break ?fast|spring|commercial|ad|jailbreak|prison)\\b.*")) {
            if (c.matches("^(?:stop|turn off|disable|cancel|no more|switch off)(?: the| my| all)? (?:work |stretch |rest |desk )?(?:break|stretch|stretching)(?: break)? ?reminders?(?: please)?$")) return of(Type.BREAKS_OFF);
            if ((m = Pattern.compile("^(?:remind me to |please remind me to |start |turn on |set |enable |give me |set up )?(?:take )?(?:a |some )?(?:work |stretch |rest |desk )?(?:breaks?|stretch(?:ing)?(?: breaks?)?)(?: reminders?)?(?: while i work| during work| at work| in office| at the office| during work hours| in work hours)? ?(?:every|each)(?: (\\d+|an?|one|two|half an?))? (minutes?|mins?|hours?|hrs?)(?: while i work| during work| at work| during work hours)?$").matcher(c)).matches()) {
                return new DevIntent(Type.BREAKS_ON, "", Math.max(20, Math.min(180, minutesOf(m.group(1) == null ? "one" : m.group(1), m.group(2)))), 0, null, "", 0);
            }
            if (c.matches("^(?:start|turn on|enable|set up|give me|set|begin)(?: the| my)? (?:work |stretch |rest |desk )?(?:break|stretch|stretching)(?: break)? ?reminders?(?: please)?$")
                    || c.matches("^remind me to (?:take|have) (?:a |some )?(?:regular |work |desk )?breaks?(?: while (?:i work|working)| during work| at work)$")
                    || c.matches("^remind me to (?:take|have) (?:regular )?(?:work )?breaks$")
                    || c.matches("^remind me to stretch(?: regularly| while i work| at work| during work)$")) {
                return new DevIntent(Type.BREAKS_ON, "", 50, 0, null, "", 0);
            }
        }
        if (c.matches("^(?:end|wrap up|finish|close|sign off from|shut down|call it)(?: my| the| for)? (?:work ?day|work for the day|day at work|day of work|workday)(?: now| please)?$")
                || c.matches("^(?:i(?:'m| am)|im) (?:done|finished|signing off|wrapping up)(?: with work)? (?:for the day|for today|with work today|working today|with work)$")
                || c.matches("^(?:wrapping up|wrap up) (?:work|for the day|my work)$|^sign(?:ing)? off for the day$|^end of day (?:summary|wrap ?up|wrap)(?: for work)?$|^(?:work )?day summary$|^end my work$")) {
            return of(Type.END_DAY);
        }
        // deploy / release / code freeze events
        if ((m = Pattern.compile("^(?:schedule|set|add|create|put|note|book|plan|log|save|remember)(?: up)?(?: a| an| the| my| our)? (" + KINDS + ")(?: reminder| alert| heads up| notification)?(?: for| at| on| by| is| to be| scheduled for| tomorrow| today| this| next)?( .*)$").matcher(c)).matches()) {
            return eventOf(m.group(1), m.group(2), c, today);
        }
        if ((m = Pattern.compile("^(?:the |my |our |a )?(" + KINDS + ")(?: of (.+?))? (?:is |will be |starts |starts at |goes out |is going out |is planned |is scheduled )?(?:scheduled |planned |set )?(?:for |at |on |by )?((?:tomorrow|today|tonight|this|next|on|at|by|monday|tuesday|wednesday|thursday|friday|saturday|sunday|\\d).*)$").matcher(c)).matches()
                && !c.matches("^(?:when|what|how|is|did|does|do|who|why|where).*")) {
            return eventOf(m.group(1), (m.group(2) == null ? "" : m.group(2) + " ") + m.group(3), c, today);
        }
        if ((m = Pattern.compile("^(?:i have|we have|there is|there's|we've got|i've got)(?: a| an| the)? (" + KINDS + ")( .*)$").matcher(c)).matches()) return eventOf(m.group(1), m.group(2), c, today);
        if (c.matches("^(?:what|which) (?:deploys|deployments|releases|code freezes|hotfixes)(?: do i have| are coming| are planned| are scheduled| are there| are on)?(?: this week| today| tomorrow)?$|^(?:my|upcoming|next) (?:deploys|deployments|releases)$|^when is (?:the |my |our )?(?:next )?(?:deploy|deployment|release|code freeze)$|^(?:any|are there any|do i have any) (?:deploys|deployments|releases)(?: today| tomorrow| this week| coming up| planned)?$|^(?:list|show|read) (?:my |the )?(?:upcoming )?(?:deploys|deployments|releases)$")) {
            return of(Type.EVENT_LIST);
        }
        if ((m = Pattern.compile("^(?:cancel|delete|remove|drop|clear)(?: the| my| all my| all)? (?:next |upcoming )?(" + KINDS + "|deploys|deployments|releases)(?: reminders?| alerts?)?(?: please)?$").matcher(c)).matches()) return word(Type.EVENT_CANCEL, kindOf(m.group(1)));
        // on call
        if ((m = Pattern.compile("^(?:i(?:'m| am)|im|i will be|i'll be|i'm going to be|i am going to be|my) (?:on call|on-call)(?: duty| rotation| shift)?( .*)?$").matcher(c)).matches() && onCallTail(m.group(1))) {
            return onCall(m.group(1) == null ? "" : m.group(1), today);
        }
        if (c.matches("^(?:i(?:'m| am)|im) (?:off call|off the on call|no longer on call|done with on call)(?: now)?$|^(?:end|stop|finish|cancel)(?: my)? on ?call(?: duty| rotation| shift)?(?: now)?$|^(?:my )?on ?call (?:is over|ended|is done|has ended|duty is over)$")) return of(Type.ONCALL_OFF);
        if (c.matches("^(?:am i|are we) on call(?: today| now| this week| tonight)?$|^(?:when|how long) (?:does|do|is) my on ?call (?:end|ends|over|left|last|lasts)?(?: end| ends)?$|^am i on ?call$|^(?:what is|what's|whats|check) my on ?call(?: status| duty| rotation)?$|^when does my on ?call end$")) return of(Type.ONCALL_STATUS);
        return null;
    }

    private static boolean onCallTail(String tail) {
        if (tail == null || tail.trim().isEmpty()) return true;
        return tail.trim().matches("^(?:this week|next week|from .*|till .*|until .*|through .*|today|tonight|tomorrow|for the week|for this week|for a week|for \\d+ days?|this weekend|for the weekend|all week|today and tomorrow|the whole week|starting .*|over the weekend|on (?:monday|tuesday|wednesday|thursday|friday|saturday|sunday).*|now|this sprint)$");
    }

    private static String kindOf(String k) {
        if (k.startsWith("deploy")) return "deploy";
        if (k.startsWith("release") || k.contains("release")) return "release";
        if (k.contains("freeze")) return "freeze";
        return "deploy";
    }

    private static DevIntent eventOf(String kind, String rest, String whole, LocalDate today) {
        String r = rest == null ? "" : rest.trim();
        DevDates.Found f = DevDates.find(whole, today);
        com.example.voiceassistant.utils.TimeParser.Clock clock = com.example.voiceassistant.utils.TimeParser.parseClock(whole);
        if (f == null && clock == null) return null;
        // the minutes field carries the minute of the day, -1 when no time was said
        int minuteOfDay = clock == null ? -1 : clock.hour * 60 + clock.minute;
        String detail = r;
        if (f != null) detail = DevDates.strip(detail, DevDates.find(detail, today));
        detail = detail.replaceAll("\\b(?:at|by|on|for|is|to be|scheduled|reminder|tomorrow|today|tonight)\\b", " ")
                .replaceAll("\\b\\d{1,2}(?::\\d{2})? ?(?:am|pm|a m|p m)\\b|\\bat \\d{1,2}(?::\\d{2})?\\b|\\bo'?clock\\b|\\b\\d{1,2}:\\d{2}\\b", " ")
                .replaceAll("\\s+", " ").trim();
        return new DevIntent(Type.EVENT_ADD, detail, minuteOfDay, 0, f == null ? null : f.date, kindOf(kind), 0);
    }

    private static DevIntent onCall(String tail, LocalDate today) {
        String t = tail.trim();
        LocalDate from = today;
        LocalDate to = null;
        Matcher m;
        if ((m = Pattern.compile("from (.+?) (?:to|till|until|through|thru)(?: the)? (.+)$").matcher(t)).find()) {
            LocalDate a = DevDates.parse(m.group(1), today);
            LocalDate b = DevDates.parse(m.group(2), a == null ? today : a);
            if (a != null) from = a;
            if (b != null) to = b;
        } else if ((m = Pattern.compile("(?:till|until|through|thru|to)(?: the)? (.+)$").matcher(t)).find()) {
            to = DevDates.parse(m.group(1), today);
        } else if (t.contains("next week")) {
            from = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            to = from.plusDays(6);
        } else if (t.contains("weekend")) {
            from = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
            to = from.plusDays(1);
        } else if (t.contains("tomorrow") && !t.contains("today")) {
            from = today.plusDays(1);
            to = from;
        } else if (t.contains("today and tomorrow")) {
            to = today.plusDays(1);
        } else if (t.matches(".*\\b(?:today|tonight|now)\\b.*") && !t.contains("week")) {
            to = today;
        } else if ((m = Pattern.compile("for (\\d+) days?").matcher(t)).find()) {
            to = today.plusDays(Integer.parseInt(m.group(1)) - 1L);
        } else if ((m = Pattern.compile("starting (.+)$").matcher(t)).find()) {
            LocalDate a = DevDates.parse(m.group(1), today);
            if (a != null) {
                from = a;
                to = a.plusDays(6);
            }
        }
        if (to == null) to = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        if (to.isBefore(from)) to = from;
        return new DevIntent(Type.ONCALL_ON, "", 0, 0, from, to.toString(), 0);
    }
}
