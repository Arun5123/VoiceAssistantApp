package com.example.voiceassistant.features.shop;

import com.example.voiceassistant.features.cards.Card;

/** The compare result as a pop-up card (used when the compare screen cannot be started from where Jarvis is). */
final class ShopCards {
    private ShopCards() {}

    static Card compare(Ranker.Result r, boolean ta) {
        Card.Builder b = Card.builder((ta ? "ஒப்பீடு: " : "Compare: ") + r.query).tamil(ta);
        java.util.List<Compare.Row> numbered = ShopSession.numbered();
        if (!r.food && !numbered.isEmpty()) {
            for (Compare.Row row : numbered) {
                b.row(row.number + ". " + row.offer.platform.label + " - " + Ranker.shortTitle(row.offer.title) + (row.label.isEmpty() ? "" : " (" + row.label + ")"),
                        row.offer.hasPrice() ? Money.num(row.offer.price) : "");
            }
            b.note(ta ? "ஒரு எண்ணைச் சொல்லுங்கள்: கார்ட்டில் சேர்க்கிறேன்." : "Say a number and I will add it to the cart.");
            return b.build();
        }
        int n = 0;
        for (Offer o : r.rows) {
            if (n++ >= 8) break;
            b.row(o.platform.label + " - " + Ranker.shortTitle(o.title), o.hasPrice() ? Money.num(o.price) : (Double.isNaN(o.rating) ? "" : o.rating + "*"));
        }
        return b.build();
    }
}
