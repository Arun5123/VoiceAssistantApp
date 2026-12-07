package com.example.voiceassistant.features.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * One element of another app's screen, neutral between the live AccessibilityNodeInfo tree and a
 * uiautomator dump used in tests. Pure Java. {@link #handle} carries the live node at run time (null in tests).
 */
public final class Node {
    public String text = "";
    public String desc = "";
    public String cls = "";
    /** Resource id without the package prefix ("su_prepaid_price"), "" when none. */
    public String id = "";
    public int left, top, right, bottom;
    public boolean clickable;
    public boolean scrollable;
    public boolean editable;
    public Object handle;
    public Node parent;
    public final List<Node> children = new ArrayList<>();

    public Node add(Node child) {
        child.parent = this;
        children.add(child);
        return child;
    }

    /** Text if present, else the content description. */
    public String label() {
        return !text.isEmpty() ? text : desc;
    }

    public int width() {
        return Math.max(0, right - left);
    }

    public int height() {
        return Math.max(0, bottom - top);
    }

    /** Every node below this one (and this one) in document order. */
    public void walk(Consumer<Node> visit) {
        visit.accept(this);
        for (Node c : children) c.walk(visit);
    }

    public List<Node> all() {
        List<Node> out = new ArrayList<>();
        walk(out::add);
        return out;
    }

    /** The nearest clickable node at or above this one, or null. */
    public Node clickableAncestor() {
        for (Node n = this; n != null; n = n.parent) if (n.clickable) return n;
        return null;
    }

    /** The visible text of this subtree (text, else description), in order, without blanks. */
    public List<String> texts() {
        List<String> out = new ArrayList<>();
        walk(n -> {
            String l = n.label().trim();
            if (!l.isEmpty()) out.add(l);
        });
        return out;
    }

    @Override
    public String toString() {
        return (id.isEmpty() ? cls : id) + "[" + label() + "]";
    }
}
