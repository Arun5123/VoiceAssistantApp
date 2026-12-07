package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class FileFinderTest {
    private static final String WA_IMG = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/";
    private static final String WA_SENT = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/";
    private static final String WA_VID = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/";

    @Test
    public void folderNames() {
        assertEquals("Downloads", FileFinder.nameOf("Download/"));
        assertEquals("WhatsApp Video", FileFinder.nameOf(WA_VID));
        assertEquals("WhatsApp Images, Sent", FileFinder.nameOf(WA_SENT));
    }

    @Test
    public void biggestFolders() {
        List<MediaFile> files = new ArrayList<>();
        files.add(FixturesTest.file("a.mp4", WA_VID, 900, 10));
        files.add(FixturesTest.file("b.mp4", WA_VID, 600, 10));
        files.add(FixturesTest.file("c.jpg", WA_IMG, 3, 10));
        files.add(FixturesTest.file("d.zip", "Download/", 700, 10));
        List<FileFinder.Folder> big = FileFinder.biggestFolders(files, 2);
        assertEquals(2, big.size());
        assertEquals("WhatsApp Video", big.get(0).name);
        assertEquals(1500 * Sizes.MB, big.get(0).bytes);
        assertEquals(2, big.get(0).files);
        assertEquals("Downloads", big.get(1).name);
    }

    @Test
    public void oldBigDownloadsOnly() {
        List<MediaFile> files = new ArrayList<>();
        files.add(FixturesTest.file("old-big.zip", "Download/", 500, 200));
        files.add(FixturesTest.file("old-small.pdf", "Download/", 2, 200));
        files.add(FixturesTest.file("new-big.mkv", "Download/", 900, 10));
        files.add(FixturesTest.file("whatsapp-old.mp4", WA_VID, 500, 200));
        files.add(FixturesTest.file("older-bigger.iso", "Download/Linux/", 2000, 400));
        List<MediaFile> old = FileFinder.oldBigDownloads(files, FixturesTest.NOW);
        assertEquals(2, old.size());
        assertEquals("older-bigger.iso", old.get(0).name);
        assertEquals("old-big.zip", old.get(1).name);
    }

    @Test
    public void duplicatesNeedSameSizeAndFingerprintAndKeepTheOldest() {
        MediaFile first = new MediaFile("u1", "IMG-1.jpg", WA_IMG, 2 * Sizes.MB, 1000);
        MediaFile copy = new MediaFile("u2", "IMG-1 (1).jpg", WA_SENT, 2 * Sizes.MB, 5000);
        MediaFile sameSizeOther = new MediaFile("u3", "IMG-2.jpg", WA_IMG, 2 * Sizes.MB, 2000);
        MediaFile tiny = new MediaFile("u4", "s.webp", WA_IMG, 10, 1);
        MediaFile tinyCopy = new MediaFile("u5", "s2.webp", WA_IMG, 10, 2);
        MediaFile download = new MediaFile("u6", "IMG-1.jpg", "Download/", 2 * Sizes.MB, 3000);
        List<MediaFile> all = List.of(first, copy, sameSizeOther, tiny, tinyCopy, download);
        List<MediaFile> candidates = FileFinder.duplicateCandidates(all);
        assertEquals(3, candidates.size());
        assertTrue(!candidates.contains(download) && !candidates.contains(tiny));
        first.fingerprint = "abc";
        copy.fingerprint = "abc";
        sameSizeOther.fingerprint = "xyz";
        tiny.fingerprint = "t";
        tinyCopy.fingerprint = "t";
        download.fingerprint = "abc";
        List<MediaFile> dups = FileFinder.duplicates(all);
        assertEquals(1, dups.size());
        assertEquals("u2", dups.get(0).uri);
    }

    @Test
    public void noFingerprintNoDuplicate() {
        MediaFile a = new MediaFile("u1", "a.jpg", WA_IMG, 2 * Sizes.MB, 1000);
        MediaFile b = new MediaFile("u2", "b.jpg", WA_IMG, 2 * Sizes.MB, 2000);
        assertTrue(FileFinder.duplicates(List.of(a, b)).isEmpty());
    }
}
