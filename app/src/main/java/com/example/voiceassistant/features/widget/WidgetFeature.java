package com.example.voiceassistant.features.widget;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Pattern;

/**
 * The Jarvis home-screen widget by voice: "add the Jarvis widget to my home screen" (or "put
 * Jarvis on my home screen", "I want the Jarvis widget"), "refresh my widget", "remove the widget" or
 * "remove Jarvis from my home screen" (explains how). The widget
 * itself (Talk button, next reminder, water today, date) is {@link JarvisWidgetProvider}.
 */
public class WidgetFeature implements Feature {
    /** "home screen"; translated Tamil (முகப்புத் திரை) often comes back as "home page" or "main screen". */
    private static final String SCREEN = "(?:home ?screen|home ?page|main screen)";
    private static final String HOME = "(?: (?:to|on|onto|in) (?:my |the )?(?:" + SCREEN + "|phone|desktop))?";
    private static final Pattern ADD = Pattern.compile("^(?:please )?(?:(?:can|could|will) you )?"
            + "(?:add|put|place|pin|install|create|set up|setup|get)(?: me)? (?:the |a |my |your )?(?:jarvis |home ?screen )?widget"
            + HOME + "(?: please)?$"
            + "|^(?:please )?(?:add|put|place|pin) (?:jarvis|you|yourself) (?:to|on|onto) (?:my |the )?" + SCREEN + "(?: please)?$"
            + "|^i(?: want| need| would like|'d like| d like) (?:the |a )?(?:jarvis |home ?screen )?widget" + HOME + "$"
            + "|^(?:jarvis|home ?screen) widget$");
    private static final Pattern REFRESH = Pattern.compile("^(?:please )?(?:refresh|update|reload) (?:the |my )?(?:jarvis |home ?screen )?widgets?(?: please)?$");
    private static final Pattern REMOVE = Pattern.compile("^(?:how (?:do i|to|can i) )?(?:remove|delete|take off|get rid of) (?:the |my )?(?:jarvis |home ?screen )?widget"
            + "(?: from (?:my |the )?" + SCREEN + ")?$"
            + "|^(?:how (?:do i|to|can i) )?(?:remove|take off|get rid of) (?:jarvis|you|yourself) from (?:my |the )?" + SCREEN + "$");

    @Override
    public String id() {
        return "widget";
    }

    @Override
    public boolean matches(String command) {
        return kind(command) != null;
    }

    /** True: "add …" and "put …" are otherwise taken by lists and calendar. The patterns are anchored and narrow. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /** Which widget request {@code command} is, or null when it isn't one. */
    static WidgetFlow.Kind kind(String command) {
        String c = command == null ? "" : command.trim();
        if (ADD.matcher(c).find()) return WidgetFlow.Kind.ADD;
        if (REFRESH.matcher(c).find()) return WidgetFlow.Kind.REFRESH;
        if (REMOVE.matcher(c).find()) return WidgetFlow.Kind.REMOVE;
        return null;
    }

    @Override
    public void handle(Conversation c, String command) {
        WidgetFlow.Kind kind = kind(command);
        WidgetFlow.start(c, phone(c.context()), kind == null ? WidgetFlow.Kind.ADD : kind);
    }

    private static WidgetFlow.Home phone(Context context) {
        return new WidgetFlow.Home() {
            @Override public boolean canPin() { return WidgetUpdater.canPin(context); }
            @Override public int count() { return WidgetUpdater.widgetIds(context).length; }
            @Override public boolean pin() { return WidgetUpdater.requestPin(context); }
            @Override public void refresh() { WidgetUpdater.refresh(context); }
        };
    }
}
