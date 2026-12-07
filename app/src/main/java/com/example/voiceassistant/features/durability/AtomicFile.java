package com.example.voiceassistant.features.durability;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * A file write that cannot leave a half-written file in place (batch 13, A01): the new bytes go to a
 * temp file in the same folder, are fsynced, and only then replace the target with one rename. The
 * previous good copy is kept as {@code <name>.old}, so an interrupted write or a bad read can always
 * fall back. Pure java.io, so it is unit-testable off the phone.
 */
public final class AtomicFile {
    private AtomicFile() {}

    /** The previous good copy kept next to {@code target}. */
    public static File oldOf(File target) {
        return new File(target.getParentFile(), target.getName() + ".old");
    }

    public static void write(File target, byte[] data) throws IOException {
        try (InputStream in = new ByteArrayInputStream(data)) {
            write(target, in);
        }
    }

    /** Streams {@code in} into {@code target} atomically; the caller closes {@code in}. */
    public static void write(File target, InputStream in) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        File tmp = new File(dir, target.getName() + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
                out.getFD().sync();
            }
            if (target.exists()) {
                File old = oldOf(target);
                //noinspection ResultOfMethodCallIgnored
                old.delete();
                Files.move(target.toPath(), old.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw e;
        }
    }

    public static byte[] read(File file) throws IOException {
        return Files.readAllBytes(file.toPath());
    }

    /** True when {@code target} is missing or empty and the {@code .old} copy can take its place. */
    public static boolean recover(File target) throws IOException {
        boolean broken = !target.exists() || target.length() == 0;
        return broken && restoreOld(target);
    }

    /** Copies {@code <name>.old} over the target; the caller has already decided the target is damaged. */
    public static boolean restoreOld(File target) throws IOException {
        File old = oldOf(target);
        if (!old.isFile() || old.length() == 0) return false;
        File dir = target.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;
        Files.copy(old.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return true;
    }
}
