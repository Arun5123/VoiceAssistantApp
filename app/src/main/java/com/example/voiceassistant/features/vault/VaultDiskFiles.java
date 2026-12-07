package com.example.voiceassistant.features.vault;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/** {@link VaultFiles} on a real folder (app-private {@code files/vault}). Plain java.io, so it is JVM-tested too. */
final class VaultDiskFiles implements VaultFiles {
    private final File dir;

    VaultDiskFiles(File dir) {
        this.dir = dir;
    }

    private File f(String name) {
        return new File(dir, name);
    }

    @Override
    public boolean exists(String name) {
        return f(name).isFile();
    }

    @Override
    public byte[] read(String name) {
        try {
            File file = f(name);
            return file.isFile() ? Files.readAllBytes(file.toPath()) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Override
    public boolean writeAtomic(String name, byte[] bytes) {
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        File tmp = f(name + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
                out.getFD().sync();
            }
            if (tmp.renameTo(f(name))) return true;
        } catch (IOException | RuntimeException e) {
            // fall through: remove the half-written copy
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        return false;
    }

    @Override
    public boolean rename(String from, String to) {
        try {
            return f(from).renameTo(f(to));
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean delete(String name) {
        try {
            File file = f(name);
            return !file.exists() || file.delete();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
