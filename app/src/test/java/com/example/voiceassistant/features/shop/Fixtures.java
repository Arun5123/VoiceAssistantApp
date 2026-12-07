package com.example.voiceassistant.features.shop;

import java.io.File;
import java.util.List;
import java.util.TimeZone;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Loads uiautomator dumps captured on the phone (scrubbed) as {@link Node} trees. */
final class Fixtures {
    private Fixtures() {}

    static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    /** 2026-11-14 12:00 IST: the day the screens were captured. */
    static final long NOW = 1_794_637_800_000L;

    static File dir() {
        String d = System.getenv("SHOP_RES");
        return new File(d != null ? d : "app/src/test/resources/shop");
    }

    static Node load(String name) {
        try {
            java.io.InputStream in = Fixtures.class.getResourceAsStream("/shop/" + name + ".xml");
            if (in == null) in = new java.io.FileInputStream(new File(dir(), name + ".xml"));
            org.w3c.dom.Document doc;
            try {
                doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            } finally {
                in.close();
            }
            Element root = doc.getDocumentElement();
            Node top = new Node();
            NodeList kids = root.getChildNodes();
            for (int i = 0; i < kids.getLength(); i++) if (kids.item(i) instanceof Element) top.add(convert((Element) kids.item(i)));
            return top;
        } catch (Exception e) {
            throw new IllegalStateException("fixture " + name, e);
        }
    }

    private static Node convert(Element e) {
        Node n = new Node();
        n.text = e.getAttribute("text");
        n.desc = e.getAttribute("content-desc");
        n.cls = e.getAttribute("class");
        String id = e.getAttribute("resource-id");
        n.id = id.contains("/") ? id.substring(id.indexOf('/') + 1) : id;
        n.clickable = "true".equals(e.getAttribute("clickable"));
        n.scrollable = "true".equals(e.getAttribute("scrollable"));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]").matcher(e.getAttribute("bounds"));
        if (m.find()) {
            n.left = Integer.parseInt(m.group(1));
            n.top = Integer.parseInt(m.group(2));
            n.right = Integer.parseInt(m.group(3));
            n.bottom = Integer.parseInt(m.group(4));
        }
        NodeList kids = e.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) if (kids.item(i) instanceof Element) n.add(convert((Element) kids.item(i)));
        return n;
    }

    static List<Offer> parse(Platform p, String fixture) {
        return Parsers.parse(p, load(fixture), NOW, IST);
    }
}
