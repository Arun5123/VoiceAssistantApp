package com.example.voiceassistant.utils;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Batch 12: the privacy gate is only a gate if nothing walks around it. Fails when any class other than OutboundGuard opens a
 * network connection itself (HttpURLConnection via openConnection, openStream, sockets, OkHttp, WebView page loads).
 */
public class OutboundGuardArchitectureTest {
    private static final String[] FORBIDDEN = {
            ".openConnection(", ".openStream(", "new Socket(", "new java.net.Socket(", "SSLSocket", "new URL(", "new java.net.URL(",
            "okhttp3.", "new OkHttpClient", "HttpsURLConnection", "new DatagramSocket(", "WebView.loadUrl", ".loadUrl(", "DownloadManager.Request", "new DownloadManager.Request"
    };

    static File mainSources() {
        for (String rel : new String[]{"src/main/java", "app/src/main/java", "../app/src/main/java"}) {
            File f = new File(rel);
            if (f.isDirectory()) return f;
        }
        throw new IllegalStateException("main sources not found from " + new File(".").getAbsolutePath());
    }

    @Test
    public void onlyTheGuardOpensConnections() throws IOException {
        List<String> offenders = new ArrayList<>();
        int scanned = 0;
        try (Stream<java.nio.file.Path> walk = Files.walk(mainSources().toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk.filter(x -> x.toString().endsWith(".java"))::iterator) {
                if (p.getFileName().toString().equals("OutboundGuard.java")) continue;
                scanned++;
                int n = 0;
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    n++;
                    String t = line.trim();
                    if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) continue;
                    for (String bad : FORBIDDEN) {
                        if (line.contains(bad)) offenders.add(p.getFileName() + ":" + n + " uses " + bad.trim());
                    }
                }
            }
        }
        assertTrue("scanned only " + scanned + " files", scanned > 300);
        assertTrue("these bypass OutboundGuard (use OutboundGuard.open): " + offenders, offenders.isEmpty());
    }

    @Test
    public void everyClientThatUsesHttpURLConnectionGetsItFromTheGuard() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<java.nio.file.Path> walk = Files.walk(mainSources().toPath())) {
            for (java.nio.file.Path p : (Iterable<java.nio.file.Path>) walk.filter(x -> x.toString().endsWith(".java"))::iterator) {
                if (p.getFileName().toString().equals("OutboundGuard.java")) continue;
                String all = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                if (all.contains("HttpURLConnection ") && !all.contains("OutboundGuard.open(") && !all.contains("Http.get(")) {
                    offenders.add(p.getFileName().toString());
                }
            }
        }
        assertTrue("HttpURLConnection without the guard: " + offenders, offenders.isEmpty());
    }
}
