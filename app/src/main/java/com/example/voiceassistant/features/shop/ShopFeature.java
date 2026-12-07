package com.example.voiceassistant.features.shop;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.cards.DetailCard;
import com.example.voiceassistant.features.ledger.Account;
import com.example.voiceassistant.features.ledger.LedgerBook;
import com.example.voiceassistant.features.ledger.LedgerStore;
import com.example.voiceassistant.utils.Conversation;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * Shopping and food-ordering help. "I need to purchase a Poco M8 phone", "compare prices for X", "cheapest X", "order X from
 * Flipkart", "I want a burger", "what offers on Swiggy", "how much will my shopping list cost", "buy my grocery list on
 * Blinkit", "I have an HDFC credit card ending 1234", "my cards", "which card should I use". Jarvis opens each app's own search,
 * reads the results through the accessibility service, ranks them, and helps up to the payment step: it presses Add to cart only
 * after a yes and never Buy now, Place order or Pay, and never handles a PIN, OTP, CVV or full card number.
 */
public class ShopFeature implements Feature {
    private static final Pattern STOP = Pattern.compile("^(?:stop|cancel|never mind|nevermind|stop searching|stop checking|cancel that|stop it)$");

    @Override
    public String id() {
        return "shop";
    }

    @Override
    public boolean matches(String command) {
        String c = command == null ? "" : command.toLowerCase(Locale.ROOT).trim();
        if (ShopEngine.isBusy() && STOP.matcher(c).matches()) return true;
        ShopIntent i = ShopIntent.parse(command);
        if (i == null) return false;
        if (i.type == ShopIntent.Type.CAPTURE) return com.example.voiceassistant.BuildConfig.DEBUG;
        return !ShopIntent.isFollowUp(i) || ShopSession.fresh();
    }

    /** Before the built-ins: "sort by price" and "which card should I use" have no other owner, and "stop" only while a scan runs. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        String low = command == null ? "" : command.toLowerCase(Locale.ROOT).trim();
        if (ShopEngine.isBusy() && STOP.matcher(low).matches()) {
            ShopEngine.cancel();
            c.reply(c.t("சரி, நிறுத்துகிறேன்.", "Okay, stopping."));
            return;
        }
        ShopIntent i = ShopIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (i.type) {
            case COMPARE:
            case ORDER:
            case FOOD:
                search(c, i);
                break;
            case HUNGRY:
                hungry(c);
                break;
            case APP_OFFERS:
                appOffers(c, i.platform);
                break;
            case GROCERY:
                grocery(c, i);
                break;
            case CARD_ADD:
                cardAdd(c, i);
                break;
            case CARD_LIST:
                cardList(c);
                break;
            case CARD_REMOVE:
                cardRemove(c, i);
                break;
            case CARD_SEED:
                cardSeed(c);
                break;
            case WHICH_CARD:
                whichCard(c);
                break;
            case SORT:
                if (!ShopSession.fresh()) noScan(c);
                else present(c, ShopSession.resort(i.sort), true);
                break;
            case ANOTHER:
                searchAnother(c);
                break;
            case OPEN_PICK:
                openPick(c, i.platform);
                break;
            case ADD_TO_CART:
                addToCart(c, null);
                break;
            case CART_ON:
                CartGate.set(c.context(), true);
                c.reply(CartGate.onLine(c.tamil()));
                break;
            case CART_OFF:
                CartGate.set(c.context(), false);
                c.reply(CartGate.offDoneLine(c.tamil()));
                break;
            case CART_STATUS:
                c.reply(CartGate.statusLine(CartGate.on(c.context()), c.tamil()));
                break;
            case ADD_NUMBER:
                addNumber(c, i.number);
                break;
            case OPEN_CART:
                openCart(c);
                break;
            case CAPTURE:
                capture(c);
                break;
            case SHOW_LIST:
                if (!ShopSession.fresh()) noScan(c);
                else {
                    showScreen(c.context(), ShopSession.result(), c.tamil());
                    c.reply(c.t("பட்டியலைக் காட்டுகிறேன்.", "Here is the list."));
                }
                break;
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    /** "I'm hungry": offers, then searches only on a yes. */
    private void hungry(Conversation c) {
        c.ask(c.t("பசிக்கிறதா? Swiggy, Zomato இல் சாப்பிட ஏதாவது தேடட்டுமா?", "Hungry? Shall I find something to eat on Swiggy or Zomato?"), reply -> {
            if (c.isYes(reply)) {
                ShopIntent i = new ShopIntent(ShopIntent.Type.FOOD);
                i.query = "meals";
                i.sort = Ranker.Sort.RATING;
                search(c, i);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, வேண்டுமானால் சொல்லுங்கள்.", "Okay, tell me if you change your mind."));
                return true;
            }
            return false;
        });
    }

    private static void noScan(Conversation c) {
        c.reply(c.t("முதலில் ஒரு பொருளைத் தேடச் சொல்லுங்கள், எடுத்துக்காட்டாக: Poco M8 விலைகளை ஒப்பிடு.",
                "Ask me to look something up first, for example: compare prices for Poco M8."));
    }

    // ------------------------------------------------------------------ search and compare

    private void search(Conversation c, ShopIntent i) {
        Context ctx = c.context().getApplicationContext();
        // Batch 12 C1 (perf NEEDS 4): no multi-app scan while the phone is short of memory.
        String lowMemory = com.example.voiceassistant.features.perf.MemoryGuard.busy(ctx, c.tamil());
        if (lowMemory != null) { c.reply(lowMemory); return; }
        boolean food = i.type == ShopIntent.Type.FOOD;
        boolean ta = c.tamil();
        List<Platform> want = new ArrayList<>();
        StringBuilder pre = new StringBuilder();
        if (i.missing != null) {
            String name = i.missing.equals("shopee") ? null : i.missing;
            pre.append(name == null
                    ? c.t("ஷோபி இந்தியாவில் இயங்குவதில்லை. ", "Shopee doesn't operate in India. ")
                    : c.t(name + " இந்த போனில் இல்லை. ", name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1) + " isn't on this phone. "));
        }
        if (i.platform != null) want.add(i.platform);
        else if (food) want.addAll(Platform.foodFor(i.query)); // only apps that sell it: no "couldn't read Domino's" for a burger
        else {
            want.addAll(Platform.ofKind(Platform.Kind.SHOPPING));
            if (GroceryWords.looksGrocery(i.query)) want.add(Platform.BLINKIT); // groceries are also compared on Blinkit
        }
        if (ShopEngine.isBusy()) {
            c.reply(c.t("இன்னும் தேடிக்கொண்டிருக்கிறேன்.", "I'm still checking."));
            return;
        }
        List<Platform> have = ShopEngine.installed(ctx, want);
        AppHealth health = ShopSession.health(ctx);
        ScanPlan plan = ScanPlan.make(want, have, health, System.currentTimeMillis());
        if (have.isEmpty()) {
            // "Amazon isn't installed." (the named app, or every app of that kind)
            c.reply(pre + plan.notes(ta));
            return;
        }
        if (ShopEngine.phoneLocked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள், பிறகு மீண்டும் கேளுங்கள்.", "Unlock your phone first, then ask me again."));
            return;
        }
        if (!ShopScreen.available()) {
            Platform first = plan.firstOpenable();
            boolean opened = ShopEngine.open(ctx, first, i.query);
            c.launchAndEnd(opened, pre + c.t(first.label + " தேடலைத் திறக்கிறேன். அணுகல்தன்மை (Accessibility) இயக்கப்படவில்லை, அதனால் முடிவுகளைப் படிக்க முடியாது.",
                    "Opening " + first.label + " for " + i.query + ". Accessibility isn't on, so I can't read the results for you."));
            return;
        }
        if (plan.scan.isEmpty()) {
            Platform first = plan.firstOpenable();
            boolean opened = ShopEngine.open(ctx, first, i.query);
            c.launchAndEnd(opened, pre + plan.notes(ta) + c.t(" " + first.label + " ஐத் திறக்கிறேன்.", " Opening " + first.label + "."));
            return;
        }
        // Apps that changed since their screens were checked: said once per new version.
        StringBuilder updated = new StringBuilder();
        for (Platform p : plan.scan) {
            if (health.versionWarning(p, ShopEngine.installedVersion(ctx, p))) updated.append(ScanPlan.updated(p, ta)).append(' ');
        }
        if (updated.length() > 0) ShopSession.saveHealth(ctx, health);
        Ranker.Sort sort = i.sort;
        Platform.Kind kind = food ? Platform.Kind.FOOD : plan.scan.get(0).kind;
        c.progress(pre.toString() + updated + plan.intro(i.query, ta), () -> {
            ShopEngine.scan(ctx, i.query, plan.scan, true, new ShopEngine.Listener() {
                @Override
                public void between(Platform done, int rows, Platform next, int index, int total, Runnable go) {
                    if (done == null) go.run(); // the intro named the first app
                    else c.progress(ScanPlan.progress(done, rows, next, index, total, ta), go);
                }

                @Override
                public void done(List<Offer> rows, List<Platform> read, List<Platform> unreadable, ScanBudget.Stop stop, List<Platform> notReached) {
                    List<Platform> cannot = new ArrayList<>(unreadable);
                    ShopSession.store(i.query, rows, cannot, kind, sort);
                    if (stop == ScanBudget.Stop.USER) {
                        c.reply(c.t("நிறுத்திவிட்டேன்.", "Stopped."));
                        return;
                    }
                    String partial = ScanPlan.stopped(stop, notReached, ta);
                    Ranker.Result r = ShopSession.result();
                    if (r.rows.isEmpty()) {
                        StringBuilder s = new StringBuilder(c.t(i.query + " க்கு பொருத்தமான முடிவு எதுவும் படிக்க முடியவில்லை.", "I couldn't read a matching result for " + i.query + "."));
                        s.append(cannotLine(c, cannot));
                        if (!partial.isEmpty()) s.append(' ').append(partial);
                        c.reply(s.toString());
                        return;
                    }
                    present(c, r, false, cannot, i.type == ShopIntent.Type.ORDER, partial);
                }
            });
        });
    }

    private void searchAnother(Conversation c) {
        c.ask(c.t("எதைத் தேட வேண்டும்?", "What should I search for?"), reply -> {
            if (c.isNo(reply) || STOP.matcher(reply.toLowerCase(Locale.ROOT).trim()).matches()) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            ShopIntent i = ShopIntent.parse(reply);
            if (i != null && (i.type == ShopIntent.Type.COMPARE || i.type == ShopIntent.Type.ORDER || i.type == ShopIntent.Type.FOOD)) {
                search(c, i);
                return true;
            }
            ShopIntent plain = new ShopIntent(ShopSession.kind() == Platform.Kind.FOOD ? ShopIntent.Type.FOOD : ShopIntent.Type.COMPARE);
            plain.query = ShopIntent.clean(reply);
            if (plain.query.isEmpty() || plain.query.split(" ").length > 8) return false;
            if (plain.type == ShopIntent.Type.FOOD) plain.sort = Ranker.Sort.RATING;
            search(c, plain);
            return true;
        });
    }

    private static String cannotLine(Conversation c, List<Platform> cannot) {
        if (cannot.isEmpty()) return "";
        StringBuilder names = new StringBuilder();
        for (Platform p : cannot) {
            if (names.length() > 0) names.append(", ");
            names.append(p.label);
        }
        return c.t(" " + names + " ஐப் படிக்க முடியவில்லை.", " I couldn't read " + names + ".");
    }

    private void present(Conversation c, Ranker.Result r, boolean resorted) {
        present(c, r, resorted, ShopSession.unreadable(), false, "");
    }

    /** Says the pick (and the runner-ups), shows the compare screen and asks what next. */
    private void present(Conversation c, Ranker.Result r, boolean resorted, List<Platform> cannot, boolean orderMode, String partial) {
        boolean ta = c.tamil();
        Context ctx = c.context().getApplicationContext();
        StringBuilder say = new StringBuilder();
        if (!partial.isEmpty()) say.append(partial).append(' ');
        if (r.rows.isEmpty()) {
            c.reply(c.t("முடிவுகள் இல்லை.", "No results."));
            return;
        }
        if (resorted) {
            say.append(c.t("வரிசைப்படுத்தினேன்: ", "Sorted by " + sortName(r.sort, false) + ". "));
        }
        if (orderMode || r.sort == Ranker.Sort.BEST) say.append(Ranker.explain(r, ta));
        else say.append(Ranker.describe(r.pick(), ta, true)).append('.');
        if (orderMode && !r.food) {
            Offer cheap = null, fast = null;
            for (Offer o : r.rows) {
                if (o.relevance < 0.9) continue;
                if (o.hasPrice() && (cheap == null || o.price < cheap.price)) cheap = o;
                if (!Double.isNaN(o.deliveryHours) && (fast == null || o.deliveryHours < fast.deliveryHours)) fast = o;
            }
            if (fast != null && fast != r.pick()) say.append(c.t(" வேகமானது: ", " Fastest: ")).append(Ranker.describe(fast, ta, false)).append('.');
            if (cheap != null && cheap != r.pick() && cheap != fast) say.append(c.t(" மலிவானது: ", " Cheapest: ")).append(Ranker.describe(cheap, ta, false)).append('.');
        }
        if (r.food && r.rows.size() > 1) {
            Offer second = r.rows.get(1);
            say.append(c.t(" அடுத்து: ", " Next: ")).append(Ranker.describe(second, ta, true)).append('.');
        }
        say.append(cannotLine(c, cannot));
        showScreen(ctx, r, ta);
        List<Compare.Row> list = ShopSession.numbered();
        if (!r.food && !list.isEmpty() && !CartGate.on(ctx)) {
            // D6: adding to the cart is off; offer only what works (open, sort, search) and say how to switch it on.
            say.append(compareSummary(c, r, list)).append(' ').append(CartGate.offLine(ta));
            c.ask(say + c.t(" எதையாவது திறக்கவா, வரிசைப்படுத்தவா, வேறொன்றைத் தேடவா?", " Shall I open one, sort the list, or search something else?"), reply -> followUp(c, reply));
            return;
        }
        if (!r.food && !list.isEmpty()) {
            say.append(compareSummary(c, r, list));
            c.ask(say + c.t(" ஒன்றை கார்ட்டில் சேர்க்கவா? எண்ணைச் சொல்லுங்கள்.", " Shall I add one to the cart? Say the number."), reply -> followUp(c, reply));
            return;
        }
        Offer pick = r.pick();
        String q = r.food
                ? c.t(" " + pick.title + " ஐத் திறக்கவா, விலை, மதிப்பீடு அல்லது வேகத்தால் வரிசைப்படுத்தவா, வேறொன்றைத் தேடவா?",
                        " Shall I open " + pick.title + ", sort by rating, by fastest delivery, or search another?")
                : c.t(" " + pick.platform.label + " ஐத் திறக்கவா, விலை, மதிப்பீடு, வேகத்தால் வரிசைப்படுத்தவா, வேறொன்றைத் தேடவா?",
                        " Shall I open the " + pick.platform.label + " one, sort by rating, by price, by fastest delivery, or search something else?");
        c.ask(say + q, reply -> followUp(c, reply));
    }

    /** "I read 14 items on Flipkart, Shopsy and Meesho. The list is on screen: 1, ...; 2, ...". Similar and compatible rows are said as such. */
    static String compareSummary(Conversation c, Ranker.Result r, List<Compare.Row> list) {
        boolean ta = c.tamil();
        StringBuilder apps = new StringBuilder();
        for (Platform p : Ranker.platformsOf(r)) {
            if (apps.length() > 0) apps.append(", ");
            apps.append(p.label);
        }
        int similar = 0, compatible = 0;
        for (Compare.Row row : list) {
            if (row.label.equals("similar")) similar++;
            else if (row.label.equals("compatible")) compatible++;
        }
        StringBuilder s = new StringBuilder();
        s.append(c.t(" " + ShopSession.rowCount() + " பொருட்களைப் படித்தேன்" + (apps.length() == 0 ? "" : " (" + apps + ")") + ".",
                " I read " + ShopSession.rowCount() + " items" + (apps.length() == 0 ? "" : " across " + apps) + "."));
        if (similar + compatible > 0) {
            s.append(c.t(" ஒத்த " + similar + ", பொருந்தும் துணைப்பொருட்கள் " + compatible + " என்று குறிக்கப்பட்டுள்ளன.",
                    " " + similar + " similar and " + compatible + " compatible items are labelled in the list."));
        }
        s.append(c.t(" பட்டியல் திரையில் உள்ளது.", " The list is on screen."));
        int said = 0;
        for (Compare.Row row : list) {
            if (said++ >= 3) break;
            s.append(' ').append(Compare.sayRow(row, ta)).append('.');
        }
        return s.toString();
    }

    static String sortName(Ranker.Sort s, boolean ta) {
        switch (s) {
            case PRICE: return ta ? "விலை" : "price";
            case RATING: return ta ? "மதிப்பீடு" : "rating";
            case FAST: return ta ? "வேகம்" : "fastest delivery";
            default: return ta ? "சிறந்தது" : "best overall";
        }
    }

    /** Answers to "Shall I open ..., sort ..., or search another?". False when the reply is a new command. */
    private boolean followUp(Conversation c, String reply) {
        String low = reply.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        boolean cartMode = ShopSession.fresh() && !ShopSession.numbered().isEmpty() && CartGate.on(c.context());
        if (cartMode) {
            int n = ShopPick.answer(reply);
            if (n >= 0) {
                addNumber(c, n);
                return true;
            }
            if (c.isYes(reply)) {
                c.ask(c.t("எந்த எண்? 1 முதல் " + ShopSession.numbered().size() + " வரை சொல்லுங்கள்.", "Which number? Say 1 to " + ShopSession.numbered().size() + "."), again -> followUp(c, again));
                return true;
            }
        }
        if (c.isYes(reply) || low.matches("(?:open|open it|open that|open the first one|open the top one|the first one|first one|that one)")) {
            openPick(c, null);
            return true;
        }
        if (c.isNo(reply) || STOP.matcher(low).matches() || low.matches("(?:that s all|thats all|that is all|done|nothing|no thanks|ok thanks|thank you|thanks)")) {
            c.say(c.t("சரி.", "Okay."), false, null);
            return true;
        }
        ShopIntent i = ShopIntent.parse(reply);
        if (i != null && ShopIntent.isFollowUp(i) || (i != null && (i.type == ShopIntent.Type.COMPARE || i.type == ShopIntent.Type.ORDER || i.type == ShopIntent.Type.FOOD || i.type == ShopIntent.Type.WHICH_CARD))) {
            handle(c, reply);
            return true;
        }
        if (low.matches("(?:by )?(?:price|cost|amount|cheapest)")) { present(c, ShopSession.resort(Ranker.Sort.PRICE), true); return true; }
        if (low.matches("(?:by )?(?:rating|ratings|stars|best rated)")) { present(c, ShopSession.resort(Ranker.Sort.RATING), true); return true; }
        if (low.matches("(?:by )?(?:speed|delivery|fastest|fastest delivery|delivery time|quickest)")) { present(c, ShopSession.resort(Ranker.Sort.FAST), true); return true; }
        if (low.matches("(?:search )?(?:another|another one|something else|something different|search something else|one more)")) {
            searchAnother(c);
            return true;
        }
        Platform p = Platform.named(low);
        if (p != null) {
            openPick(c, p);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ open and cart

    private static Offer pickFor(Platform p) {
        Ranker.Result r = ShopSession.result();
        if (r == null) return null;
        if (p == null) return r.pick();
        for (Offer o : r.rows) if (o.platform == p) return o;
        return null;
    }

    private void openPick(Conversation c, Platform p) {
        if (!ShopSession.fresh()) {
            noScan(c);
            return;
        }
        Offer o = pickFor(p);
        Context ctx = c.context().getApplicationContext();
        if (o == null) {
            c.reply(c.t((p == null ? "அந்த" : p.label) + " முடிவு எதுவும் இல்லை.", "I have no result from " + (p == null ? "there" : p.label) + "."));
            return;
        }
        if (ShopEngine.phoneLocked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone first."));
            return;
        }
        c.progress(c.t(o.platform.label + " இல் திறக்கிறேன்...", "Opening it in " + o.platform.label + "..."), () -> ShopEngine.openItem(ctx, o, ok -> {
            if (!ok) {
                boolean opened = ShopEngine.open(ctx, o.platform, Ranker.shortTitle(o.title));
                c.reply(c.t(o.platform.label + " தேடலைத் திறந்தேன்; அந்தப் பொருளை நீங்களே தட்டுங்கள்.",
                        opened ? "I opened the " + o.platform.label + " search but couldn't tap that item; please tap it yourself." : "I couldn't open " + o.platform.label + "."));
                return;
            }
            if (o.isFood()) {
                // Swiggy's restaurant page lists dishes with prices (captured 2026-11-16): say the ones that match the request.
                String dishes = "";
                if (o.platform == Platform.SWIGGY) {
                    List<Offer> menu = Parsers.swiggyMenu(ShopScreen.read(o.platform.pkg));
                    List<Offer> hit = Dishes.matching(menu, ShopSession.query());
                    dishes = Dishes.say(hit.isEmpty() ? menu : hit, c.tamil());
                }
                c.say((dishes.isEmpty() ? "" : dishes + " ") + c.t("திறந்துவிட்டேன். ஆர்டர் செய்வது உங்கள் கையில்.", "It's open. Ordering and paying are your steps."), false, null);
                return;
            }
            if (!CartGate.on(ctx)) {
                c.say(c.t("திறந்துவிட்டேன். ", "It's open. ") + CartGate.offLine(c.tamil()), false, null);
                return;
            }
            c.ask(c.t("திறந்துவிட்டேன். கார்ட்டில் சேர்க்கவா?", "It's open. Shall I add it to your cart?"), reply -> {
                if (c.isYes(reply)) {
                    addToCart(c, o);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.say(c.t("சரி.", "Okay."), false, null);
                    return true;
                }
                return false;
            });
        }));
    }

    /** "Add number 2 to the cart": that row's app, that product, only Add to cart, then an honest report. */
    private void addNumber(Conversation c, int number) {
        if (!CartGate.on(c.context())) {
            c.reply(CartGate.offLine(c.tamil()));
            return;
        }
        Compare.Row row = ShopSession.fresh() ? ShopSession.row(number) : null;
        if (ShopSession.fresh() && !ShopSession.numbered().isEmpty() && row == null) {
            c.ask(AddReport.outOfRange(number, ShopSession.numbered().size(), c.tamil()), reply -> followUp(c, reply));
            return;
        }
        if (row == null) {
            noScan(c);
            return;
        }
        Offer o = row.offer;
        Context ctx = c.context().getApplicationContext();
        c.progress(c.t(o.platform.label + " இல் எண் " + number + " ஐ கார்ட்டில் சேர்க்கிறேன்...", "Adding number " + number + ", " + Ranker.shortTitle(o.title) + " on " + o.platform.label + ", to the cart..."),
                () -> ShopCart.add(ctx, number, c.tamil(), (result, say) -> afterAdd(c, o, result, say)));
    }

    private void afterAdd(Conversation c, Offer o, CartCheck.Result result, String say) {
        if (result == null || !AddReport.wentThrough(result)) {
            c.reply(say);
            return;
        }
        String rule = ShopSession.takePayRuleTurn()
                ? c.t(" பணம் செலுத்துவது எப்போதும் உங்கள் கையில்; நான் வாங்கு, ஆர்டர் அல்லது பணம் செலுத்து பட்டன்களை அழுத்த மாட்டேன்.",
                        " Buying and paying are always your step: I never press Buy, Place order or Pay.")
                : "";
        c.ask(say + rule + c.t(" கார்ட்டைத் திறக்கவா?", " Shall I open the cart?"), reply -> {
            if (c.isYes(reply)) {
                openCart(c, o.platform);
                return true;
            }
            if (c.isNo(reply)) {
                c.say(c.t("சரி.", "Okay."), false, null);
                return true;
            }
            return false;
        });
    }

    private void addToCart(Conversation c, Offer given) {
        if (!CartGate.on(c.context())) {
            c.reply(CartGate.offLine(c.tamil()));
            return;
        }
        Offer o = given != null ? given : (ShopSession.fresh() ? pickFor(null) : null);
        if (o == null || o.isFood()) {
            c.reply(o == null ? c.t("முதலில் ஒரு பொருளைத் தேடுங்கள்.", "Search for something first.") : c.t("உணவை நீங்களே உணவு ஆப்பில் சேர்க்க வேண்டும்.", "For food, add it in the food app yourself."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        c.progress(c.t("கார்ட்டில் சேர்க்கிறேன்...", "Adding it to the cart..."), () -> ShopEngine.addToCartChecked(ctx, o, r -> afterAdd(c, o, r, AddReport.say(r, o, c.tamil()))));
    }

    private void openCart(Conversation c) {
        Offer o = ShopSession.fresh() ? pickFor(null) : null;
        openCart(c, o == null ? Platform.FLIPKART : o.platform);
    }

    private void openCart(Conversation c, Platform p) {
        boolean ok = ShopEngine.openCart(c.context().getApplicationContext(), p);
        c.launchAndEnd(ok, c.t(p.label + " கார்ட்டைத் திறக்கிறேன். பணம் செலுத்துவது உங்கள் கையில்.", "Opening your " + p.label + " cart. Paying is your step."));
    }

    // ------------------------------------------------------------------ debug: capture a shop screen as a fixture

    /**
     * Debug builds only ("capture the shop screen"): saves the screen tree of the shop app that is open, as the accessibility
     * service sees it, to files/shop-captures (redacted by {@link ScreenDump}; at most 10 kept). Pull it with adb for a parser
     * or offer-matcher fixture.
     */
    private void capture(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        if (!com.example.voiceassistant.BuildConfig.DEBUG) {
            c.reply(c.t("இது டெவலப்பர் கட்டளை.", "That's a developer command."));
            return;
        }
        if (!ShopScreen.available()) {
            c.reply(c.t("அணுகல்தன்மை இயக்கப்படவில்லை.", "Accessibility isn't on, so I can't see the screen."));
            return;
        }
        Platform found = null;
        Node root = null;
        for (Platform p : Platform.values()) {
            root = ShopScreen.read(p.pkg);
            if (root != null) {
                found = p;
                break;
            }
        }
        if (found == null) {
            c.reply(c.t("திறந்திருக்கும் ஷாப்பிங் ஆப் எதுவும் இல்லை.", "No shopping or food app is open on the screen."));
            return;
        }
        try {
            java.io.File dir = new java.io.File(ctx.getFilesDir(), "shop-captures");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("no dir");
            java.io.File[] old = dir.listFiles();
            if (old != null && old.length >= 10) {
                java.util.Arrays.sort(old, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (int k = 0; k <= old.length - 10; k++) if (!old[k].delete()) break;
            }
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new java.util.Date());
            java.io.File f = new java.io.File(dir, found.name().toLowerCase(Locale.ROOT) + "-" + stamp + ".xml");
            try (java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), java.nio.charset.StandardCharsets.UTF_8)) {
                w.write(ScreenDump.xml(root, found.pkg));
            }
            c.reply(c.t(found.label + " திரையைச் சேமித்தேன், தனிப்பட்ட விவரங்கள் நீக்கப்பட்டன.", "Saved the " + found.label + " screen with personal details removed: " + f.getName() + "."));
        } catch (java.io.IOException | RuntimeException e) {
            c.reply(c.t("சேமிக்க முடியவில்லை.", "I couldn't save the screen."));
        }
    }

    // ------------------------------------------------------------------ the compare screen

    private static void showScreen(Context ctx, Ranker.Result r, boolean ta) {
        try {
            ctx.startActivity(new Intent(ctx, ShopActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        } catch (RuntimeException e) {
            // No window may be started from here: the pop-up card carries the same facts.
            try {
                DetailCard.show(ctx, ShopCards.compare(r, ta));
            } catch (RuntimeException ignored) {
                // spoken answer only
            }
        }
    }

    // ------------------------------------------------------------------ offers of one app

    private static final Pattern OFFER_LINE = Pattern.compile("(?i).*(?:\\d+\\s?% off|flat\\s?₹?\\s?\\d+|₹\\s?\\d+\\s?off|free delivery|use code|coupon|upto ₹|up to ₹|items? (?:at|@)).*");

    private void appOffers(Conversation c, Platform p) {
        Context ctx = c.context().getApplicationContext();
        if (!ShopEngine.installed(ctx, p)) {
            c.reply(c.t(p.label + " இந்த போனில் இல்லை.", p.label + " isn't on this phone."));
            return;
        }
        if (ShopEngine.phoneLocked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone first."));
            return;
        }
        if (!ShopScreen.available() || !p.canRead()) {
            boolean ok = ShopEngine.open(ctx, p, "");
            c.launchAndEnd(ok, c.t(p.label + " ஐத் திறக்கிறேன்; சலுகைகளை நான் படிக்க முடியாது.", "Opening " + p.label + ". I can't read its offers" + (p.canRead() ? " until accessibility is on." : ".")));
            return;
        }
        c.progress(c.t(p.label + " சலுகைகளைப் பார்க்கிறேன்...", "Looking at the offers on " + p.label + "..."), () -> ShopEngine.readHome(ctx, p, lines -> {
            List<String> offers = new ArrayList<>();
            if (lines != null) for (String s : lines) if (s.length() < 90 && OFFER_LINE.matcher(s).matches() && !offers.contains(s)) offers.add(s);
            ShopEngine.backOut(p, () -> {
                if (offers.isEmpty()) {
                    c.reply(c.t(p.label + " இல் சலுகை எதுவும் படிக்க முடியவில்லை; ஆப்பைத் திறந்து பாருங்கள்.", "I couldn't read any offer on " + p.label + "; open the app to see them."));
                    return;
                }
                StringBuilder s = new StringBuilder(c.t(p.label + " சலுகைகள்: ", p.label + " is showing: "));
                for (int k = 0; k < Math.min(5, offers.size()); k++) s.append(k == 0 ? "" : "; ").append(offers.get(k));
                c.reply(s + ".");
            });
        }));
    }

    // ------------------------------------------------------------------ grocery list

    static List<String> shoppingList(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            SharedPreferences p = ctx.getSharedPreferences("feature_lists", Context.MODE_PRIVATE);
            JSONArray a = new JSONArray(p.getString("list:shopping", "[]"));
            for (int k = 0; k < a.length(); k++) if (!a.optString(k).trim().isEmpty()) out.add(a.optString(k).trim());
        } catch (Exception ignored) {
            // empty list
        }
        return out;
    }

    private void grocery(Conversation c, ShopIntent i) {
        Context ctx = c.context().getApplicationContext();
        List<String> items = shoppingList(ctx);
        if (items.isEmpty()) {
            c.reply(c.t("உங்கள் ஷாப்பிங் பட்டியல் காலியாக உள்ளது.", "Your shopping list is empty."));
            return;
        }
        Platform p = i.platform != null ? i.platform : Platform.BLINKIT;
        if (p.kind != Platform.Kind.GROCERY) {
            c.reply(c.t("மளிகைக்கு Blinkit மட்டுமே இந்த போனில் உள்ளது.", "Only Blinkit is a grocery app on this phone."));
            return;
        }
        if (!ShopEngine.installed(ctx, p)) {
            c.reply(c.t(p.label + " இந்த போனில் இல்லை.", p.label + " isn't on this phone."));
            return;
        }
        if (!ShopScreen.available()) {
            boolean ok = ShopEngine.open(ctx, p, items.get(0));
            c.launchAndEnd(ok, c.t("அணுகல்தன்மை இயக்கப்படவில்லை, அதனால் விலைகளைப் படிக்க முடியாது; " + p.label + " ஐத் திறக்கிறேன்.", "Accessibility isn't on, so I can't read prices. Opening " + p.label + "."));
            return;
        }
        if (ShopEngine.phoneLocked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone first."));
            return;
        }
        if (ShopEngine.isBusy()) {
            c.reply(c.t("இன்னும் தேடிக்கொண்டிருக்கிறேன்.", "I'm still checking."));
            return;
        }
        c.progress(c.t(items.size() + " பொருட்களை " + p.label + " இல் தேடுகிறேன்...", "Checking " + items.size() + " items on " + p.label + "..."), () -> {
            List<Offer> found = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            checkItem(ctx, c, p, items, 0, found, missing, i.buyList);
        });
    }

    private void checkItem(Context ctx, Conversation c, Platform p, List<String> items, int k, List<Offer> found, List<String> missing, boolean buy) {
        if (k >= items.size()) {
            groceryDone(c, p, items, found, missing, buy);
            return;
        }
        String item = items.get(k);
        ShopEngine.scan(ctx, item, java.util.Collections.singletonList(p), false, new ShopEngine.Listener() {
            @Override
            public void between(Platform done, int rows, Platform next, int index, int total, Runnable go) {
                go.run();
            }

            @Override
            public void done(List<Offer> rows, List<Platform> read, List<Platform> unreadable, ScanBudget.Stop stop, List<Platform> notReached) {
                if (stop == ScanBudget.Stop.MEMORY) {
                    for (int j = k; j < items.size(); j++) missing.add(items.get(j) + c.t(" (நினைவகம் குறைவு, பார்க்கவில்லை)", " (not checked: the phone is low on memory)"));
                    groceryDone(c, p, items, found, missing, buy);
                    return;
                }
                if (stop == ScanBudget.Stop.USER) {
                    c.reply(c.t("நிறுத்திவிட்டேன்.", "Stopped."));
                    return;
                }
                Ranker.rank(item, rows, Ranker.Sort.BEST);
                Offer top = null;
                for (Offer o : rows) if (o.relevance >= 0.9 && !o.sponsored) {
                    top = o;
                    break;
                }
                if (top == null) for (Offer o : rows) if (o.relevance >= 0.9) {
                    top = o;
                    break;
                }
                if (top == null) missing.add(item);
                else found.add(top);
                checkItem(ctx, c, p, items, k + 1, found, missing, buy);
            }
        });
    }

    private void groceryDone(Conversation c, Platform p, List<String> items, List<Offer> found, List<String> missing, boolean buy) {
        boolean ta = c.tamil();
        double total = 0;
        StringBuilder s = new StringBuilder();
        for (Offer o : found) {
            total += o.price;
            s.append(Ranker.shortTitle(o.title)).append(o.size.isEmpty() ? "" : " " + o.size).append(' ').append(Money.num(o.price)).append("; ");
        }
        StringBuilder say = new StringBuilder();
        if (found.isEmpty()) {
            c.reply(c.t("பட்டியலில் எதுவும் " + p.label + " இல் கிடைக்கவில்லை அல்லது படிக்க முடியவில்லை.", "I couldn't find or read any of your list on " + p.label + "."));
            return;
        }
        say.append(ta ? found.size() + " பொருட்கள், மொத்தம் " + Money.say(total) + ". " : found.size() + " items come to " + Money.say(total) + " on " + p.label + ". ").append(s);
        if (!missing.isEmpty()) say.append(ta ? "கிடைக்கவில்லை: " : "Not found: ").append(String.join(", ", missing)).append(". ");
        Card.Builder card = Card.builder(ta ? "ஷாப்பிங் பட்டியல் விலை" : "Shopping list price").subtitle(p.label).tamil(ta);
        for (Offer o : found) card.row(Ranker.shortTitle(o.title) + (o.size.isEmpty() ? "" : " (" + o.size + ")"), Money.num(o.price));
        card.row(ta ? "மொத்தம்" : "Total", Money.num(total));
        if (!missing.isEmpty()) card.note((ta ? "கிடைக்கவில்லை: " : "Not found: ") + String.join(", ", missing));
        try {
            DetailCard.show(c.context().getApplicationContext(), card.build());
        } catch (RuntimeException ignored) {
            // spoken answer is enough
        }
        if (!buy) {
            c.reply(say.toString());
            return;
        }
        if (!CartGate.on(c.context())) {
            c.reply(say + CartGate.offLine(ta));
            return;
        }
        c.ask(say + (ta ? "இவற்றை " + p.label + " கார்ட்டில் சேர்க்கவா? பணம் செலுத்த மாட்டேன்." : "Shall I add these to your " + p.label + " cart? I won't pay."), reply -> {
            if (c.isNo(reply)) {
                c.say(c.t("சரி, சேர்க்கவில்லை.", "Okay, I won't add them."), false, null);
                return true;
            }
            if (!c.isYes(reply)) return false;
            addAll(c, p, found, 0, 0);
            return true;
        });
    }

    private void addAll(Conversation c, Platform p, List<Offer> found, int k, int added) {
        Context ctx = c.context().getApplicationContext();
        if (k >= found.size()) {
            String rule = c.t(" பணம் செலுத்துவது உங்கள் கையில்.", " Paying is your step.");
            ShopEngine.openCart(ctx, p);
            c.say(c.t(found.size() + " இல் " + added + " சேர்த்தேன்." + rule, "Added " + added + " of " + found.size() + " to your cart." + rule), false, null);
            return;
        }
        ShopEngine.addToCart(ctx, found.get(k), ok -> {
            ShopEngine.backOut(p, () -> addAll(c, p, found, k + 1, added + (ok ? 1 : 0)));
        });
    }

    // ------------------------------------------------------------------ cards

    private void cardAdd(Conversation c, ShopIntent i) {
        Context ctx = c.context().getApplicationContext();
        if (i.sensitive) {
            c.reply(c.t("முழு கார்டு எண், CVV, PIN அல்லது OTP ஐ என்னிடம் சொல்ல வேண்டாம். வங்கி, வகை, கடைசி 4 இலக்கம் மட்டும் போதும்.",
                    "Please don't tell me a full card number, CVV, PIN or OTP. The bank, the type and the last four digits are enough."));
            return;
        }
        PayCard card = i.card;
        if (card.isCard() && card.last4.length() != 4) {
            c.ask(c.t("கார்டின் கடைசி நான்கு இலக்கங்கள் என்ன?", "What are the last four digits of that card?"), reply -> {
                String digits = reply.replaceAll("[^0-9]", "");
                if (reply.toLowerCase(Locale.ROOT).matches(".*\\b(?:cvv|pin|otp)\\b.*") || digits.length() > 4) {
                    c.reply(c.t("நான்கு இலக்கங்கள் மட்டும் போதும்; மற்றவற்றைச் சொல்ல வேண்டாம்.", "Only the last four digits, nothing else please."));
                    return true;
                }
                if (digits.length() != 4) return false;
                saveCard(c, ctx, new PayCard(card.bank, card.type, card.network, card.name, digits));
                return true;
            });
            return;
        }
        saveCard(c, ctx, card);
    }

    private void saveCard(Conversation c, Context ctx, PayCard card) {
        CardBook b = ShopSession.cards(ctx);
        boolean fresh = b.add(card);
        ShopSession.saveCards(ctx, b);
        String label = card.label(true, c.tamil());
        c.reply(c.t(label + (fresh ? " சேர்த்துவிட்டேன்." : " புதுப்பித்தேன்.") + " வங்கி, வகை, கடைசி 4 இலக்கம் மட்டுமே சேமிக்கிறேன்.",
                (fresh ? "Saved your " : "Updated your ") + label + ". I keep only the bank, type and last four digits."));
    }

    private void cardList(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        CardBook b = ShopSession.cards(ctx);
        if (b.all().isEmpty()) {
            c.reply(c.t("உங்கள் கார்டுகள் எனக்குத் தெரியாது. \"எனக்கு HDFC கிரெடிட் கார்டு இருக்கு, முடிவு 1234\" என்று சொல்லுங்கள், அல்லது \"என் மெசேஜ்களிலிருந்து கார்டுகளைச் சேர்\" என்று சொல்லுங்கள்.",
                    "I don't know your cards yet. Say, for example: I have an HDFC credit card ending 1234, or: use the cards from my messages."));
            return;
        }
        StringBuilder s = new StringBuilder(c.t(b.all().size() + " கார்டுகள்: ", "You have " + b.all().size() + ": "));
        Card.Builder card = Card.builder(c.tamil() ? "என் கார்டுகள்" : "My cards").tamil(c.tamil());
        for (int k = 0; k < b.all().size(); k++) {
            PayCard p = b.all().get(k);
            s.append(k == 0 ? "" : "; ").append(p.label(true, c.tamil()));
            card.row(p.label(false, c.tamil()), p.network);
        }
        try {
            DetailCard.show(ctx, card.build());
        } catch (RuntimeException ignored) {
            // spoken list is enough
        }
        c.reply(s + ".");
    }

    private void cardRemove(Conversation c, ShopIntent i) {
        Context ctx = c.context().getApplicationContext();
        CardBook b = ShopSession.cards(ctx);
        if ("all".equals(i.query)) {
            c.ask(c.t("எல்லா கார்டுகளையும் நீக்கவா?", "Remove all your cards?"), reply -> {
                if (c.isYes(reply)) {
                    ShopSession.saveCards(ctx, new CardBook());
                    c.reply(c.t("எல்லாவற்றையும் நீக்கிவிட்டேன்.", "Removed all of them."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, keeping them."));
                    return true;
                }
                return false;
            });
            return;
        }
        List<PayCard> gone = b.remove(i.removeBank, i.removeType, i.card == null ? "" : i.card.last4);
        if (gone.isEmpty()) {
            c.reply(c.t("அப்படிப்பட்ட கார்டு என்னிடம் இல்லை.", "I don't have a card like that."));
            return;
        }
        ShopSession.saveCards(ctx, b);
        StringBuilder s = new StringBuilder();
        for (PayCard p : gone) s.append(s.length() == 0 ? "" : "; ").append(p.label(true, c.tamil()));
        c.reply(c.t(s + " நீக்கிவிட்டேன்.", "Removed " + s + "."));
    }

    /** Cards the money book knows from bank messages, not yet in the card list. */
    static List<PayCard> ledgerCards(Context ctx) {
        List<PayCard> out = new ArrayList<>();
        try {
            List<LedgerBook.AccountView> views = LedgerStore.read(ctx, b -> b.accounts(System.currentTimeMillis(), TimeZone.getDefault()));
            for (LedgerBook.AccountView v : views) {
                Account a = v.account;
                if (a.type != Account.Type.CREDIT_CARD && a.type != Account.Type.DEBIT_CARD) continue;
                if (a.bank.isEmpty() || a.last4.isEmpty()) continue;
                out.add(new PayCard(ShopIntent.display(a.bank), a.type == Account.Type.CREDIT_CARD ? PayCard.Type.CREDIT : PayCard.Type.DEBIT, "", "", a.last4));
            }
        } catch (RuntimeException ignored) {
            // no money book yet
        }
        return out;
    }

    private void cardSeed(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        CardBook b = ShopSession.cards(ctx);
        List<PayCard> news = new ArrayList<>();
        for (PayCard p : ledgerCards(ctx)) {
            boolean have = false;
            for (PayCard e : b.all()) if (CardBook.sameBank(e.bank, p.bank) && e.type == p.type && e.last4.equals(p.last4)) have = true;
            if (!have) news.add(p);
        }
        if (news.isEmpty()) {
            c.reply(c.t("உங்கள் வங்கி மெசேஜ்களில் புதிய கார்டு எதுவும் இல்லை.", "I found no new cards in your bank messages."));
            return;
        }
        StringBuilder s = new StringBuilder();
        for (PayCard p : news) s.append(s.length() == 0 ? "" : "; ").append(p.label(true, c.tamil()));
        c.ask(c.t("உங்கள் மெசேஜ்களில் இவை உள்ளன: " + s + ". சேர்க்கவா?", "Your bank messages mention: " + s + ". Shall I add them?"), reply -> {
            if (c.isYes(reply)) {
                for (PayCard p : news) b.add(p);
                ShopSession.saveCards(ctx, b);
                c.reply(c.t(news.size() + " கார்டுகளைச் சேர்த்தேன்.", "Added " + news.size() + "."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, not adding them."));
                return true;
            }
            return false;
        });
    }

    private void whichCard(Conversation c) {
        Context ctx = c.context().getApplicationContext();
        CardBook b = ShopSession.cards(ctx);
        if (b.all().isEmpty()) {
            List<PayCard> known = ledgerCards(ctx);
            if (!known.isEmpty()) {
                c.ask(c.t("உங்கள் கார்டுகள் எனக்குத் தெரியாது, ஆனால் உங்கள் மெசேஜ்களில் " + known.size() + " கார்டுகள் உள்ளன. சேர்க்கவா?",
                        "I don't know your cards yet, but your bank messages mention " + known.size() + ". Shall I add those?"), reply -> {
                    if (c.isYes(reply)) {
                        CardBook nb = new CardBook();
                        for (PayCard p : known) nb.add(p);
                        ShopSession.saveCards(ctx, nb);
                        whichCard(c);
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி. உங்கள் கார்டைச் சொல்லுங்கள்.", "Okay. Tell me a card, for example: I have an HDFC credit card ending 1234."));
                        return true;
                    }
                    return false;
                });
                return;
            }
            c.reply(BankOffer.advise(new ArrayList<>(), b.all(), 0, c.tamil()));
            return;
        }
        if (!ShopSession.fresh() || ShopSession.result() == null || ShopSession.result().pick() == null) {
            c.reply(c.t("முதலில் ஒரு பொருளைத் தேடுங்கள், பிறகு எந்த கார்டு என்று கேளுங்கள்.", "Search for a product first, then ask me which card to use."));
            return;
        }
        Offer pick = ShopSession.result().pick();
        if (ShopEngine.phoneLocked(ctx)) {
            c.reply(c.t("முதலில் போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone first."));
            return;
        }
        if (!ShopScreen.available()) {
            c.reply(c.t("சலுகைகளைப் படிக்க அணுகல்தன்மை இயக்கப்பட வேண்டும்.", "I need accessibility on to read the offers."));
            return;
        }
        c.progress(c.t(pick.platform.label + " இல் சலுகைகளைப் பார்க்கிறேன்...", "Reading the offers on the " + pick.platform.label + " page..."), () -> ShopEngine.readOfferLines(ctx, pick, lines -> {
            ShopEngine.backOut(pick.platform, () -> {
                if (lines == null) {
                    c.reply(c.t("அந்தப் பக்கத்தைத் திறக்க முடியவில்லை.", "I couldn't open that page."));
                    return;
                }
                List<BankOffer> offers = BankOffer.fromLines(lines);
                double price = pick.hasPrice() ? pick.price : Double.NaN;
                c.reply(BankOffer.advise(offers, b.all(), price, c.tamil(), !pick.platform.offerPageVerified()));
            });
        }));
    }
}
