package com.example.voiceassistant.features.ledger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The book as plain text lines (one message per line, tab separated), so it can be tested without Android and
 * written to a private file. Account numbers are last-4 only by construction; OTP and personal messages have no text.
 */
public final class LedgerCodec {
    private LedgerCodec() {}

    static final String HEADER = "LEDGER1";

    public static String encode(LedgerBook book) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (Map.Entry<String, String> n : book.names().entrySet()) {
            sb.append("N\t").append(esc(n.getKey())).append('\t').append(esc(n.getValue())).append('\n');
        }
        for (Parsed p : book.all()) sb.append(encodeOne(p)).append('\n');
        return sb.toString();
    }

    public static LedgerBook decode(String text) {
        List<Parsed> list = new ArrayList<>();
        Map<String, String> names = new LinkedHashMap<>();
        if (text != null) {
            for (String line : text.split("\n")) {
                if (line.isEmpty() || line.equals(HEADER)) continue;
                if (line.startsWith("N\t")) {
                    String[] f = line.split("\t", -1);
                    if (f.length >= 3) names.put(unesc(f[1]), unesc(f[2]));
                    continue;
                }
                Parsed p = decodeOne(line);
                if (p != null) list.add(p);
            }
        }
        return new LedgerBook(list, names);
    }

    static String encodeOne(Parsed p) {
        String[] f = {
                "P", p.kind.name(), p.dir.name(), p.sub.name(), p.status.name(), Double.toString(p.amount), p.unknownAmount ? "1" : "0",
                p.account == null ? "" : p.account.key(), Double.isNaN(p.balance) ? "" : Double.toString(p.balance),
                Double.isNaN(p.limit) ? "" : Double.toString(p.limit), p.party, p.note, p.refHash, p.category, Long.toString(p.at),
                p.sender, p.snippet, p.id, Double.toString(p.emiPrincipal), Double.toString(p.emiInterest)};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < f.length; i++) {
            if (i > 0) sb.append('\t');
            sb.append(esc(f[i]));
        }
        return sb.toString();
    }

    static Parsed decodeOne(String line) {
        String[] f = line.split("\t", -1);
        if (f.length < 18 || !f[0].equals("P")) return null;
        try {
            Parsed p = new Parsed();
            p.kind = Parsed.Kind.valueOf(f[1]);
            p.dir = Parsed.Dir.valueOf(f[2]);
            p.sub = Parsed.Sub.valueOf(f[3]);
            p.status = Parsed.Status.valueOf(f[4]);
            p.amount = Double.parseDouble(f[5]);
            p.unknownAmount = f[6].equals("1");
            p.account = f[7].isEmpty() ? null : Account.fromKey(f[7]);
            p.balance = f[8].isEmpty() ? Double.NaN : Double.parseDouble(f[8]);
            p.limit = f[9].isEmpty() ? Double.NaN : Double.parseDouble(f[9]);
            p.party = unesc(f[10]);
            p.note = unesc(f[11]);
            p.refHash = unesc(f[12]);
            p.category = unesc(f[13]);
            p.at = Long.parseLong(f[14]);
            p.sender = unesc(f[15]);
            p.snippet = unesc(f[16]);
            p.id = unesc(f[17]);
            if (f.length >= 20) {
                p.emiPrincipal = Double.parseDouble(f[18]);
                p.emiInterest = Double.parseDouble(f[19]);
            }
            return p;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
