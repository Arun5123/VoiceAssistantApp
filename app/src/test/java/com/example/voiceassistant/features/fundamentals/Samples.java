package com.example.voiceassistant.features.fundamentals;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Real replies captured on 2026-11-14 (app/src/test/resources/fundamentals). */
final class Samples {
    private Samples() {}

    static String read(String name) {
        try (InputStream in = Samples.class.getResourceAsStream("/fundamentals/" + name)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** TCS, INFY, HDFCBANK or TATAPOWER built from the captured replies (xbrl only for TCS and HDFCBANK). */
    static Fund fund(String code) {
        return FundParsers.build(code, read("y_" + code + ".json"), read("se_" + code + ".json"), read("sh_" + code + ".json"),
                read("xbrl_" + code + "_0.xml"), read("xbrl_" + code + "_1.xml"), read("pl_" + code + ".json"), read("allIndices.json"));
    }
}
