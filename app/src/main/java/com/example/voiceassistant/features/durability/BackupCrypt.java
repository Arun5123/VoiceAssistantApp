package com.example.voiceassistant.features.durability;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password encryption for the backup file (review S2, 2026-12-02). Pure Java, so it runs in JVM tests.
 *
 * <p>The file is encrypted in 64 KB chunks so a large backup (voice notes) never has to sit in memory whole on the
 * 3.5 GB phone. Layout: header = {@code "JVBK"}, version (1 byte), PBKDF2 iterations (int), salt (16 bytes), nonce
 * prefix (8 bytes). Then chunks: final flag (1 byte), ciphertext length (int), AES-256-GCM ciphertext with its tag.
 * Chunk i uses nonce = prefix + i, and authenticates header + i + final flag, so chunks cannot be changed, reordered,
 * dropped, or the file cut short (the last chunk is always marked final). The key comes from the owner's password
 * through PBKDF2-HMAC-SHA256. Nothing here throws: setup failures return null; a wrong password or a changed byte
 * makes reading fail with an IOException at the first bad chunk, and no unverified plaintext is ever returned.
 * (The two stream classes keep {@code throws IOException} only because the InputStream/OutputStream API requires it.)
 */
public final class BackupCrypt {
    private BackupCrypt() {}

    static final byte[] MAGIC = {'J', 'V', 'B', 'K'};
    static final byte VERSION = 2;
    /** PBKDF2 rounds for new backups: about a second on the owner's phone, slow for anyone guessing. */
    public static final int ITERATIONS = 310_000;
    /** The shortest password accepted for a backup. */
    public static final int MIN_PASSWORD = 8;
    static final int SALT_BYTES = 16;
    static final int PREFIX_BYTES = 8;
    static final int TAG_BYTES = 16;
    static final int CHUNK = 64 * 1024;
    /** Bounds for an iteration count read from a file, so a crafted header cannot stall the phone. */
    static final int MIN_ITERATIONS = 1_000;
    static final int MAX_ITERATIONS = 5_000_000;
    public static final int HEADER_BYTES = MAGIC.length + 1 + 4 + SALT_BYTES + PREFIX_BYTES;

    /** True when a password is long enough for a backup. */
    public static boolean passwordOk(char[] password) {
        return password != null && password.length >= MIN_PASSWORD;
    }

    /** True when the first bytes of a file are an encrypted Jarvis backup. */
    public static boolean isEncrypted(byte[] head) {
        if (head == null || head.length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (head[i] != MAGIC[i]) return false;
        return true;
    }

    /** Reads up to the first four bytes of a stream (the caller closes it) and says whether it is an encrypted backup. */
    public static boolean isEncrypted(InputStream in) {
        if (in == null) return false;
        try {
            byte[] head = new byte[MAGIC.length];
            int n = 0;
            while (n < head.length) {
                int r = in.read(head, n, head.length - n);
                if (r < 0) break;
                n += r;
            }
            return n == head.length && isEncrypted(head);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Writes the header to {@code out} and returns a stream that encrypts into it. Closing the returned stream writes
     * the final chunk and closes {@code out}. Returns null if the password is too short or the cipher cannot start.
     */
    public static OutputStream encrypting(OutputStream out, char[] password) {
        return encrypting(out, password, ITERATIONS);
    }

    static OutputStream encrypting(OutputStream out, char[] password, int iterations) {
        if (out == null || !passwordOk(password)) return null;
        try {
            SecureRandom random = new SecureRandom();
            byte[] salt = new byte[SALT_BYTES];
            byte[] prefix = new byte[PREFIX_BYTES];
            random.nextBytes(salt);
            random.nextBytes(prefix);
            SecretKey key = key(password, salt, iterations);
            if (key == null) return null;
            byte[] header = ByteBuffer.allocate(HEADER_BYTES).put(MAGIC).put(VERSION).putInt(iterations)
                    .put(salt).put(prefix).array();
            out.write(header);
            return new Sealer(out, key, header, prefix);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Reads and checks the header from {@code in} and returns a stream of the decrypted zip. Returns null when the
     * stream is not an encrypted Jarvis backup or the header is damaged. A wrong password fails at the first chunk.
     */
    public static InputStream decrypting(InputStream in, char[] password) {
        if (in == null || password == null || password.length == 0) return null;
        try {
            DataInputStream data = new DataInputStream(in);
            byte[] header = new byte[HEADER_BYTES];
            data.readFully(header);
            if (!isEncrypted(header) || header[MAGIC.length] != VERSION) return null;
            ByteBuffer b = ByteBuffer.wrap(header, MAGIC.length + 1, HEADER_BYTES - MAGIC.length - 1);
            int iterations = b.getInt();
            if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) return null;
            byte[] salt = new byte[SALT_BYTES];
            byte[] prefix = new byte[PREFIX_BYTES];
            b.get(salt);
            b.get(prefix);
            SecretKey key = key(password, salt, iterations);
            if (key == null) return null;
            return new Opener(data, key, header, prefix);
        } catch (Exception e) {
            return null;
        }
    }

    private static SecretKey key(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        try {
            byte[] raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            SecretKey key = new SecretKeySpec(raw, "AES");
            Arrays.fill(raw, (byte) 0);
            return key;
        } catch (Exception e) {
            return null;
        } finally {
            spec.clearPassword();
        }
    }

    /** Runs one chunk: nonce = prefix + index; AAD = header + index + final flag. Null when the tag fails or the cipher can't run. */
    private static byte[] runChunk(int mode, SecretKey key, byte[] header, byte[] prefix, int index, boolean last,
                                   byte[] data, int len) {
        try {
            byte[] nonce = ByteBuffer.allocate(PREFIX_BYTES + 4).put(prefix).putInt(index).array();
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, key, new GCMParameterSpec(TAG_BYTES * 8, nonce));
            c.updateAAD(header);
            c.updateAAD(ByteBuffer.allocate(5).putInt(index).put((byte) (last ? 1 : 0)).array());
            return c.doFinal(data, 0, len);
        } catch (Exception e) {
            return null;
        }
    }

    /** Encrypting stream: buffers one chunk, seals it when full; close() seals the final (possibly empty) chunk. */
    private static final class Sealer extends OutputStream {
        private final OutputStream out;
        private final SecretKey key;
        private final byte[] header;
        private final byte[] prefix;
        private final byte[] buf = new byte[CHUNK];
        private int used;
        private int index;
        private boolean closed;

        Sealer(OutputStream out, SecretKey key, byte[] header, byte[] prefix) {
            this.out = out;
            this.key = key;
            this.header = header;
            this.prefix = prefix;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("closed");
            while (len > 0) {
                if (used == CHUNK) seal(false); // a full chunk goes out only when more data follows it
                int n = Math.min(len, CHUNK - used);
                System.arraycopy(b, off, buf, used, n);
                used += n;
                off += n;
                len -= n;
            }
        }

        private void seal(boolean last) throws IOException {
            byte[] sealed = runChunk(Cipher.ENCRYPT_MODE, key, header, prefix, index, last, buf, used);
            if (sealed == null) throw new IOException("Could not encrypt the backup");
            out.write(last ? 1 : 0);
            out.write(ByteBuffer.allocate(4).putInt(sealed.length).array());
            out.write(sealed);
            index++;
            used = 0;
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            try {
                seal(true);
                Arrays.fill(buf, (byte) 0);
            } finally {
                out.close();
            }
        }
    }

    /** Decrypting stream: reads and verifies one chunk at a time; returns plaintext only from verified chunks. */
    private static final class Opener extends InputStream {
        private final DataInputStream in;
        private final SecretKey key;
        private final byte[] header;
        private final byte[] prefix;
        private byte[] plain = new byte[0];
        private int pos;
        private int index;
        private boolean done;

        Opener(DataInputStream in, SecretKey key, byte[] header, byte[] prefix) {
            this.in = in;
            this.key = key;
            this.header = header;
            this.prefix = prefix;
        }

        private boolean fill() throws IOException {
            while (pos >= plain.length) {
                if (done) return false;
                int flag;
                int len;
                try {
                    flag = in.readUnsignedByte();
                    len = in.readInt();
                } catch (EOFException e) {
                    throw new IOException("The backup file is cut short", e);
                }
                if ((flag != 0 && flag != 1) || len < TAG_BYTES || len > CHUNK + TAG_BYTES) {
                    throw new IOException("The backup file is damaged");
                }
                byte[] sealed = new byte[len];
                in.readFully(sealed);
                boolean last = flag == 1;
                byte[] opened = runChunk(Cipher.DECRYPT_MODE, key, header, prefix, index, last, sealed, sealed.length);
                if (opened == null) throw new IOException("Wrong password, or the backup file was changed");
                plain = opened;
                pos = 0;
                index++;
                if (last) {
                    done = true;
                    if (in.read() != -1) throw new IOException("Unexpected data after the end of the backup");
                }
            }
            return true;
        }

        @Override
        public int read() throws IOException {
            if (!fill()) return -1;
            return plain[pos++] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (!fill()) return -1;
            int n = Math.min(len, plain.length - pos);
            System.arraycopy(plain, pos, b, off, n);
            pos += n;
            return n;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}
