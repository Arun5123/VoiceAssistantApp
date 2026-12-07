package com.example.voiceassistant.features.durability;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/** The data-health view names its stores and flags an empty one, keeping no value from any store (A01). */
public class DataHealthTest {

    @Test
    public void listsOwnStoresAndFlagsAnEmptyOne() throws Exception {
        File data = Files.createTempDirectory("health").toFile();
        try {
            File prefs = new File(data, "shared_prefs");
            assertTrue(prefs.mkdirs());
            Files.write(new File(prefs, "feature_lists.xml").toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));
            Files.write(new File(prefs, "feature_money.xml").toPath(), new byte[0]);
            Files.write(new File(prefs, "com.google.mlkit.xml").toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));
            File notes = new File(data, "files/voice_notes");
            assertTrue(notes.mkdirs());
            Files.write(new File(notes, "n.m4a").toPath(), "abc".getBytes(StandardCharsets.UTF_8));
            File logs = new File(data, "files/logs");
            assertTrue(logs.mkdirs());
            Files.write(new File(logs, "today.txt").toPath(), "x".getBytes(StandardCharsets.UTF_8));

            List<DataHealth.Row> prefsRows = DataHealth.prefs(data);
            assertEquals(2, prefsRows.size());
            assertTrue(DataHealth.hasEmpty(prefsRows));

            List<DataHealth.Row> files = DataHealth.files(data);
            assertEquals(1, files.size());
            assertEquals("voice_notes/", files.get(0).name);
            assertEquals(3, files.get(0).bytes);

            String report = DurabilityReport.summary(DataHealth.all(data), false);
            assertTrue(report, report.contains("2 settings files"));
            assertTrue(report, report.contains("1 folder"));
            assertTrue(report, report.contains("empty"));
            assertTrue(DurabilityReport.summary(DataHealth.all(data), true).contains("காலியாக"));

            String detail = DurabilityReport.detail(DataHealth.all(data));
            assertTrue(detail, detail.contains("EMPTY  feature_money.xml"));
            assertFalse(detail, detail.contains("mlkit"));
            assertFalse(detail, detail.contains("logs"));
        } finally {
            BackupArchive.deleteTree(data);
        }
    }

    @Test
    public void aHealthyPhoneHasNothingToWarnAbout() throws Exception {
        File data = Files.createTempDirectory("health-ok").toFile();
        try {
            File prefs = new File(data, "shared_prefs");
            assertTrue(prefs.mkdirs());
            Files.write(new File(prefs, "feature_lists.xml").toPath(), "<map/>".getBytes(StandardCharsets.UTF_8));
            List<DataHealth.Row> rows = DataHealth.all(data);
            assertFalse(DataHealth.hasEmpty(rows));
            assertTrue(DurabilityReport.summary(rows, false).contains("Everything reads back correctly"));
            assertTrue(DurabilityReport.backupLine(true, 12, false).contains("verified"));
            assertTrue(DurabilityReport.backupLine(false, 12, false).contains("don't rely"));
        } finally {
            BackupArchive.deleteTree(data);
        }
    }
}
