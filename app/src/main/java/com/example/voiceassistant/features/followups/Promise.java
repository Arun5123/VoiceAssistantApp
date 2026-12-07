package com.example.voiceassistant.features.followups;

import java.time.LocalDateTime;

/**
 * One thing someone said they'd do ("Ravi will send the document by Friday"), or one the user
 * promised ("I told Ravi I'd call him tomorrow"). Plain fields so the store can save it as JSON.
 */
public final class Promise {
    /** What kind of thing was promised; decides what counts as "it arrived". */
    public enum Kind { SEND, PAY, CALL, REPLY, DO }

    /** THEIRS: someone promised the user (from a message, or "remind me if Ravi doesn't..."). MINE: the user promised. */
    public enum Side { THEIRS, MINE }

    public enum Status { OPEN, DONE, DROPPED }

    public String id = "";
    /** The person, as the app or the user named them ("Ravi Kumar"). */
    public String who = "";
    /** A group chat's name when it was said in a group, else "". */
    public String group = "";
    /** The app it came from (package name), "" when the user told Jarvis by voice. */
    public String app = "";
    public Kind kind = Kind.DO;
    public Side side = Side.THEIRS;
    public Status status = Status.OPEN;
    /** English verb phrase for speech: "send the document", "call you", "pay the rent". */
    public String what = "";
    /** The thing itself for drafts: "the document", "the money", "" when only "it". */
    public String thing = "";
    /** The message as received (for "what did he say exactly" and Tamil drafts). */
    public String quote = "";
    /** True when the message was Tamil script; Tanglish when Latin-script Tamil. */
    public boolean tamilScript;
    public boolean tanglish;
    public LocalDateTime madeAt;
    public LocalDateTime dueAt;
    public boolean timed;
    public boolean vague;
    /** When Jarvis last brought it up (null: not yet); a snooze clears it. */
    public LocalDateTime alertedAt;
    /** A snooze ("remind me tomorrow"): check then instead; the deadline as said stays for speech. */
    public LocalDateTime recheckAt;
    /** How many times Jarvis has brought it up. */
    public int alerts;
    /** When it was kept or dropped (null while open). */
    public LocalDateTime closedAt;
    /** When Jarvis sent them a reminder on the user's yes (null: never). */
    public LocalDateTime nudgedAt;
    /** The latest message from them after the promise (null: none), and its text. */
    public LocalDateTime heardAt;
    public String heardText = "";

    public Due due() {
        return new Due(dueAt, timed, vague);
    }

    /** When Jarvis should check it: a snooze's time, else the deadline (plus half an hour for a clock time). */
    public LocalDateTime checkAt() {
        return recheckAt != null ? recheckAt : due().checkAt();
    }

    public boolean open() {
        return status == Status.OPEN;
    }

    /** "Ravi" from "Ravi Kumar" / "Ravi 🙂". */
    public String firstName() {
        return People.firstName(who);
    }

    @Override
    public String toString() {
        return side + " " + kind + " " + who + ": " + what + " @" + dueAt + " " + status;
    }
}
