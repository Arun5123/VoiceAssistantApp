package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Round-5 note: naming an account by its last 4 digits must not rename two banks' accounts. */
public class SharedLast4Test {
    @Test
    public void banksSharingTheDigits() {
        List<Account> all = Arrays.asList(new Account(Account.Type.BANK, "HDFC", "1234"), new Account(Account.Type.BANK, "Kotak", "1234"),
                new Account(Account.Type.DEBIT_CARD, "HDFC", "1234"), new Account(Account.Type.BANK, "SBI", "9999"));
        assertEquals(Arrays.asList("HDFC", "Kotak"), LedgerFeature.banksSharing(all, "1234"));
        assertEquals(Arrays.asList("SBI"), LedgerFeature.banksSharing(all, "9999"));
        assertTrue(LedgerFeature.banksSharing(all, "0000").isEmpty());
        assertTrue(LedgerFeature.banksSharing(null, "1234").isEmpty());
    }
}
