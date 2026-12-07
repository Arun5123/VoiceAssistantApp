package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.ledger.Account;
import com.example.voiceassistant.features.ledger.LedgerStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Money book: the names the user gave accounts ("the account ending 1234 is my salary account"). Only the names: the
 * money book itself is deleted with "delete my money book" (its own confirmation).
 */
public final class LedgerNamesStore implements DataStore {
    @Override public String id() { return "account_names"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "கணக்குப் பெயர்கள்" : "account names";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            Map<String, String> names = LedgerStore.read(c, b -> new TreeMap<>(b.names()));
            for (Map.Entry<String, String> e : names.entrySet()) {
                String k = e.getKey();
                Account a = Account.fromKey(k);
                String which = k.startsWith("*|") ? "every account ending " + k.substring(2) : a != null ? a.label() : k;
                out.add(new DataItem(id(), k, "You call " + which + " your " + e.getValue(), 0));
            }
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        if (keys.isEmpty()) return 0;
        return LedgerStore.write(c, b -> {
            int n = 0;
            for (String k : keys) {
                if (b.names().containsKey(k)) {
                    b.setName(k, "");
                    n++;
                }
            }
            return n;
        });
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
