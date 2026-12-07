package com.example.voiceassistant.features.vault;

/**
 * Review S6 seam: the vault's keys by alias, so the key migration ({@link VaultBox}) runs on the JVM with a fake.
 * The phone's implementation is {@link KeystoreKey}. No method throws; failures come back as a {@link Problem}.
 */
interface VaultKeys {

    /** Why a seal or open failed. */
    enum Problem {
        NONE,
        /** The phone is locked: the unlocked-only key can't be used now. Try again after an unlock. */
        LOCKED,
        /** The data can never be opened: its key is gone or invalidated, or the bytes are damaged. */
        UNREADABLE,
        /** Anything else (Keystore busy, odd error): try again later; nothing is lost. */
        FAILED
    }

    /** The bytes of a seal or open, or why there are none. */
    final class Crypt {
        final byte[] bytes;
        final Problem problem;

        private Crypt(byte[] bytes, Problem problem) {
            this.bytes = bytes;
            this.problem = problem;
        }

        static Crypt ok(byte[] bytes) {
            return new Crypt(bytes, Problem.NONE);
        }

        static Crypt fail(Problem problem) {
            return new Crypt(null, problem == Problem.NONE ? Problem.FAILED : problem);
        }

        boolean ok() {
            return problem == Problem.NONE && bytes != null;
        }
    }

    /** Whether a key exists under {@code alias} (never creates one). */
    boolean exists(String alias);

    /** Seals with the key under {@code alias}, creating it first if it is missing. */
    Crypt seal(String alias, byte[] plain);

    /** Opens with the existing key under {@code alias}; {@link Problem#UNREADABLE} when there is no such key. */
    Crypt open(String alias, byte[] sealed);

    /** Removes the key; true when it is gone (or never existed). */
    boolean delete(String alias);

    /**
     * Sorts a crypto failure. Pure (class names, no Android types) so it is tested on the JVM. A locked phone wins:
     * Keystore reports an unlocked-only key used while locked as UserNotAuthenticatedException (or a plain
     * InvalidKeyException on some builds), and none of that means the data is damaged.
     */
    static Problem classify(Throwable e, boolean lockedNow) {
        if (lockedNow) return Problem.LOCKED;
        for (Throwable t = e; t != null; t = t.getCause()) {
            String name = t.getClass().getSimpleName();
            if (name.equals("UserNotAuthenticatedException")) return Problem.LOCKED;
            if (name.equals("AEADBadTagException") || name.equals("KeyPermanentlyInvalidatedException")) return Problem.UNREADABLE;
            String msg = t.getMessage();
            if (msg != null && (msg.equals(VaultCipher.NOT_A_VAULT_FILE) || msg.equals(VaultCipher.BAD_IV))) return Problem.UNREADABLE;
            if (t.getCause() == t) break;
        }
        return Problem.FAILED;
    }
}
