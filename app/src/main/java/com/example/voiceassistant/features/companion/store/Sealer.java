package com.example.voiceassistant.features.companion.store;

/** Encrypts and decrypts the store's file. Returns null on failure (never throws). */
public interface Sealer {
    byte[] seal(byte[] plain);

    byte[] open(byte[] sealed);
}
