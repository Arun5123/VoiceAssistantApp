package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.List;

/** A parsed list command. {@code list} is the canonical list name, or null when none was said. */
public final class ListCommand {
    public enum Action { ADD, READ, REMOVE, DONE, CLEAR, CREATE, SHOW_LISTS }

    public final Action action;
    public final String list;
    public final List<String> items;
    /** "I bought X" with no list named: only ours when X is actually on a list. */
    public boolean onlyIfListed;

    public ListCommand(Action action, String list, List<String> items) {
        this.action = action;
        this.list = list;
        this.items = items == null ? new ArrayList<>() : items;
    }

    @Override
    public String toString() {
        return action + " " + list + " " + items;
    }
}
