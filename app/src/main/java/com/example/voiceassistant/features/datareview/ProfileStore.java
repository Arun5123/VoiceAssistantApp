package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.features.profile.ProfileText;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Profile: the owner's own details ("my blood group is B positive"). The name in Settings stays a Settings field. */
public final class ProfileStore implements DataStore {
    @Override public String id() { return "profile"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "உங்கள் விவரங்கள்" : "your details";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (Map.Entry<String, String> e : OwnerProfile.fields(c).entrySet()) {
                out.add(new DataItem(id(), e.getKey(), "Your " + ProfileText.label(e.getKey(), false) + ": " + e.getValue(), 0));
            }
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        int n = 0;
        for (String k : keys) {
            if (!OwnerProfile.get(c, k).isEmpty()) {
                OwnerProfile.set(c, k, "");
                n++;
            }
        }
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        return forget(c, list(c));
    }
}
