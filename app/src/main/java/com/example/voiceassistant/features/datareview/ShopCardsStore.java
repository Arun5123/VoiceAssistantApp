package com.example.voiceassistant.features.datareview;

import android.content.Context;

import com.example.voiceassistant.features.shop.CardBook;
import com.example.voiceassistant.features.shop.PayCard;
import com.example.voiceassistant.features.shop.ShopSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Shopping: the saved payment cards (bank, type, last 4 digits only; never a full number). */
public final class ShopCardsStore implements DataStore {
    @Override public String id() { return "shop_cards"; }

    @Override
    public String title(boolean tamil) {
        return tamil ? "சேமித்த கார்டுகள்" : "saved cards";
    }

    @Override
    public boolean timed() {
        return false;
    }

    @Override
    public List<DataItem> list(Context c) {
        List<DataItem> out = new ArrayList<>();
        try {
            for (PayCard p : ShopSession.cards(c).all()) out.add(new DataItem(id(), p.key(), "Your " + p.label(false, false), 0));
        } catch (RuntimeException ignored) {
            // unreadable store
        }
        return out;
    }

    @Override
    public int forget(Context c, List<DataItem> items) {
        Set<String> keys = Stores.keys(id(), items);
        CardBook b = ShopSession.cards(c);
        int before = b.all().size();
        b.all().removeIf(p -> keys.contains(p.key()));
        int n = before - b.all().size();
        if (n > 0) ShopSession.saveCards(c, b);
        return n;
    }

    @Override
    public int forgetAll(Context c) {
        int n = ShopSession.cards(c).all().size();
        ShopSession.saveCards(c, new CardBook());
        return n;
    }
}
