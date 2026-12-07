package com.example.voiceassistant.features.companion.store;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** One encrypted text file, written atomically. Never throws. */
public final class SealedFile {
    private final File file;
    private final Sealer sealer;

    public SealedFile(File file, Sealer sealer) {
        this.file = file;
        this.sealer = sealer;
    }

    /** The text, "" when there is no file, null when it exists but can't be opened (key lost). */
    public String read() {
        try {
            if (!file.exists()) return "";
            byte[] plain = sealer.open(Files.readAllBytes(file.toPath()));
            return plain == null ? null : new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public boolean write(String text) {
        File dir = file.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
        File tmp = new File(dir, file.getName() + ".tmp");
        try {
            byte[] sealed = sealer.seal(text.getBytes(StandardCharsets.UTF_8));
            if (sealed == null) return false;
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(sealed);
                out.getFD().sync();
            }
            Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
    }

    public void delete() {
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
