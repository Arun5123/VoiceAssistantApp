package com.example.voiceassistant.features.companion.wadelete;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** A hand-built screen element for the JVM tests. */
final class FakeNode implements UiNode {
    String text;
    String desc;
    String id;
    String cls = "android.view.View";
    int l;
    int t;
    int r = 1000;
    int b = 100;
    boolean clickable;
    boolean longClickable;
    boolean checkable;
    boolean checked;
    boolean scrollable;
    boolean editable;
    boolean visible = true;
    Runnable onClick;
    Runnable onLong;
    Predicate<Boolean> onScroll;
    FakeNode parent;
    final List<UiNode> kids = new ArrayList<>();

    static FakeNode of(String text, int top, int bottom) {
        FakeNode n = new FakeNode();
        n.text = text;
        n.t = top;
        n.b = bottom;
        return n;
    }

    FakeNode id(String id) {
        this.id = id;
        return this;
    }

    FakeNode add(FakeNode c) {
        c.parent = this;
        kids.add(c);
        return this;
    }

    FakeNode bounds(int l, int t, int r, int b) {
        this.l = l;
        this.t = t;
        this.r = r;
        this.b = b;
        return this;
    }

    public String text() { return text; }
    public String desc() { return desc; }
    public String id() { return id; }
    public String className() { return cls; }
    public int left() { return l; }
    public int top() { return t; }
    public int right() { return r; }
    public int bottom() { return b; }
    public boolean clickable() { return clickable; }
    public boolean longClickable() { return longClickable; }
    public boolean checkable() { return checkable; }
    public boolean checked() { return checked; }
    public boolean scrollable() { return scrollable; }
    public boolean editable() { return editable; }
    public boolean visible() { return visible; }
    public List<UiNode> children() { return kids; }
    public UiNode parent() { return parent; }
}
