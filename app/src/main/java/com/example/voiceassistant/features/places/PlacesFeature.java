package com.example.voiceassistant.features.places;

import com.example.voiceassistant.features.MainThread;
import android.content.Context;
import android.location.Location;

import com.example.voiceassistant.assist.MessageFlow;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Location commands: where am I, navigation (incl. "take me home"), distance and driving time,
 * nearby places, and sharing the current location with a contact.
 */
public class PlacesFeature implements Feature {
    /** Network lookups (geocode + route, or two map services) finish well within this. */
    private static final long LOOKUP_TIMEOUT_MS = 25_000;
    private static final int NEARBY_COUNT = 3;
    /** Fixes less accurate than this are "approximate" (Wi-Fi/cell rather than GPS). */
    private static final float APPROXIMATE_METERS = 300;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private final MainThread main = MainThread.get();

    /** The last place we talked about, for "navigate there". */
    private static volatile String lastTarget;
    private static volatile String lastTargetName;

    @Override
    public String id() {
        return "places";
    }

    @Override
    public boolean matches(String command) {
        return PlacesIntent.parse(command) != null;
    }

    /**
     * Consulted before the built-ins: "send my location to Ravi on WhatsApp" would otherwise open the
     * message flow without a location, and "navigate to the meeting point" / "directions to the mail
     * office" would hit the calendar / email commands. Matching is narrow (see {@link PlacesIntent}).
     */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        PlacesIntent intent = PlacesIntent.parse(command);
        if (intent == null) {
            c.reply(c.t("மன்னிக்கவும், அதைப் புரிந்துகொள்ள முடியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (intent.kind) {
            case WHERE_AM_I: whereAmI(c); break;
            case NAVIGATE: navigateTo(c, intent.destination, GeocodeRules.titleCase(intent.destination)); break;
            case NAVIGATE_HOME: navigateHome(c); break;
            case NAVIGATE_THERE: navigateThere(c); break;
            case SET_HOME: setHome(c, intent.destination); break;
            case DISTANCE: distance(c, intent); break;
            case NEARBY: nearby(c, intent.category, intent.navigateNow); break;
            case SHARE: share(c, intent.contact, command); break;
        }
    }

    // ------------------------------------------------------------------ where am I

    private void whereAmI(Conversation c) {
        withLocation(c, location -> {
            boolean tamil = c.tamil();
            Context ctx = c.context();
            lookup(c, () -> {
                String area = new PlacesClient(ctx).areaName(location.getLatitude(), location.getLongitude(), tamil);
                return () -> {
                    if (area == null) {
                        c.reply(c.t("உங்கள் இருப்பிடம் கிடைத்தது, ஆனால் பகுதியின் பெயரைப் பெற முடியவில்லை. இணைய இணைப்பைச் சரிபார்க்கவும்.",
                                "I have your position, but I couldn't look up the area name. Please check the internet connection."));
                        return;
                    }
                    String approx = isApproximate(ctx, location) ? c.t(" இது தோராயமானது.", " That's approximate.") : "";
                    c.reply(c.t("நீங்கள் " + area + " அருகில் இருக்கிறீர்கள்.", "You're near " + area + ".") + approx);
                };
            });
        });
    }

    // ------------------------------------------------------------------ navigation

    private void navigateTo(Conversation c, String target, String spokenName) {
        lastTarget = target;
        lastTargetName = spokenName;
        c.launchAndEnd(Navigator.navigate(c.context(), target),
                c.t(spokenName + " க்கு வழிகாட்டல் தொடங்குகிறது.", "Starting navigation to " + spokenName + "."));
    }

    private void navigateHome(Conversation c) {
        String home = HomeStore.home(c.context());
        if (!home.isEmpty()) {
            homeNavigation(c, home);
            return;
        }
        c.ask(c.t("உங்கள் வீடு எங்கே உள்ளது? பகுதி அல்லது முகவரியைச் சொல்லுங்கள், நான் நினைவில் வைத்துக்கொள்கிறேன்.",
                "Where's home? Tell me the area or address and I'll remember it."), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            String address = cleanAddress(reply);
            // A new command ("what time is it") runs as a command instead of becoming the home address.
            if (address.isEmpty() || PlacesIntent.looksLikeCommand(address)) return false;
            HomeStore.setHome(c.context(), address);
            homeNavigation(c, address);
            return true;
        });
    }

    private void homeNavigation(Conversation c, String home) {
        lastTarget = home;
        lastTargetName = c.t("வீடு", "home");
        c.launchAndEnd(Navigator.navigate(c.context(), home),
                c.t("வீட்டுக்கு வழிகாட்டல் தொடங்குகிறது.", "Taking you home. Starting navigation."));
    }

    private void navigateThere(Conversation c) {
        if (lastTarget == null) {
            c.reply(c.t("எங்கே போக வேண்டும்? உதாரணமாக \"மெரினா பீச்சுக்கு வழி காட்டு\" என்று சொல்லுங்கள்.",
                    "Where to? For example, say \"navigate to Marina Beach\"."));
            return;
        }
        navigateTo(c, lastTarget, lastTargetName);
    }

    private void setHome(Conversation c, String address) {
        String clean = cleanAddress(address);
        HomeStore.setHome(c.context(), clean);
        String name = GeocodeRules.titleCase(clean);
        c.reply(c.t("சரி. " + name + " உங்கள் வீடாக நினைவில் வைத்துக்கொண்டேன்.",
                "Got it. I'll remember " + name + " as your home."));
    }

    private static String cleanAddress(String reply) {
        return reply.trim()
                .replaceFirst("(?i)^(?:my )?(?:home|house)(?: address)? is ", "")
                .replaceFirst("(?i)^(?:it's|its|it is|i live|we live)(?: in| at)? ", "")
                .replaceFirst("(?i)^(?:in|at) ", "")
                .trim();
    }

    // ------------------------------------------------------------------ distance and travel time

    private void distance(Conversation c, PlacesIntent intent) {
        Context ctx = c.context();
        String home = HomeStore.home(ctx);
        if ((PlacesIntent.HOME.equals(intent.destination) || PlacesIntent.HOME.equals(intent.origin)) && home.isEmpty()) {
            c.reply(c.t("உங்கள் வீடு எங்கே என்று எனக்கு இன்னும் தெரியாது. \"என் வீடு அண்ணா நகர்\" என்பது போல் சொல்லுங்கள்.",
                    "I don't know where your home is yet. Say something like \"set my home to Anna Nagar\"."));
            return;
        }
        String dest = PlacesIntent.HOME.equals(intent.destination) ? home : intent.destination;
        String destName = PlacesIntent.HOME.equals(intent.destination) ? c.t("உங்கள் வீடு", "your home")
                : GeocodeRules.titleCase(intent.destination);
        if (intent.origin != null) {
            String origin = PlacesIntent.HOME.equals(intent.origin) ? home : intent.origin;
            String originName = PlacesIntent.HOME.equals(intent.origin) ? c.t("உங்கள் வீடு", "your home")
                    : GeocodeRules.titleCase(intent.origin);
            measure(c, null, origin, originName, dest, destName, intent.travelTime);
            return;
        }
        // From here: needs a position; without one, measure from home if we know it.
        if (LocationFinder.status(ctx) != LocationFinder.Status.OK) {
            if (!home.isEmpty()) {
                measure(c, null, home, c.t("உங்கள் வீடு", "your home"), dest, destName, intent.travelTime);
            } else {
                withLocation(c, location -> measure(c, location, null, null, dest, destName, intent.travelTime));
            }
            return;
        }
        LocationFinder.find(ctx, location -> {
            if (location != null) {
                measure(c, location, null, null, dest, destName, intent.travelTime);
            } else if (!home.isEmpty()) {
                measure(c, null, home, c.t("உங்கள் வீடு", "your home"), dest, destName, intent.travelTime);
            } else {
                noFix(c);
            }
        });
    }

    /** Either {@code here} or {@code origin} is set. */
    private void measure(Conversation c, Location here, String origin, String originName, String dest,
                         String destName, boolean travelTime) {
        boolean tamil = c.tamil();
        PlacesClient client = new PlacesClient(c.context());
        lookup(c, () -> {
            double[] from;
            if (here != null) {
                from = new double[]{here.getLatitude(), here.getLongitude()};
            } else {
                Place o = client.geocode(origin, null);
                if (o == null) return notFound(c, originName);
                from = new double[]{o.lat, o.lon};
            }
            Place to = client.geocode(dest, from);
            if (to == null) return notFound(c, destName);
            double straight = GeoMath.distanceMeters(from[0], from[1], to.lat, to.lon);
            if (straight < 300) {
                return () -> c.reply(here != null
                        ? c.t("நீங்கள் ஏற்கனவே " + destName + " அருகில் இருக்கிறீர்கள்.", "You're already at " + destName + ".")
                        : c.t("அவை இரண்டும் ஒரே இடம்.", "Those are the same place."));
            }
            double[] road = client.route(from[0], from[1], to.lat, to.lon);
            String text = PlacesText.distance(destName, here != null ? null : originName,
                    road == null ? -1 : road[0], road == null ? 0 : road[1], straight, travelTime, tamil);
            return () -> {
                lastTarget = to.navigationTarget();
                lastTargetName = destName;
                c.reply(text);
            };
        });
    }

    private static Runnable notFound(Conversation c, String name) {
        return () -> c.reply(c.t("மன்னிக்கவும், " + name + " ஐ வரைபடத்தில் கண்டுபிடிக்க முடியவில்லை.",
                "Sorry, I couldn't find " + name + " on the map."));
    }

    // ------------------------------------------------------------------ nearby places

    private void nearby(Conversation c, PlaceCategory category, boolean navigateNow) {
        Context ctx = c.context();
        if (navigateNow && LocationFinder.status(ctx) != LocationFinder.Status.OK) {
            // Maps can still find "petrol bunk near me" with its own location access.
            c.launchAndEnd(Navigator.search(ctx, category.label + " near me"),
                    c.t("அருகிலுள்ள " + category.tamilLabel + " தேட மேப்ஸ் திறக்கப்படுகிறது.",
                            "Opening Maps to find a " + category.label + " near you."));
            return;
        }
        withLocation(c, location -> {
            boolean tamil = c.tamil();
            boolean approximate = isApproximate(ctx, location);
            lookup(c, () -> {
                List<Place> found = new PlacesClient(ctx).nearby(category, location.getLatitude(),
                        location.getLongitude(), tamil, NEARBY_COUNT);
                return () -> {
                    if (found == null) {
                        networkError(c);
                    } else if (found.isEmpty()) {
                        c.reply(PlacesText.noneFound(category, tamil));
                    } else if (navigateNow) {
                        goToPlace(c, found.get(0), category);
                    } else {
                        offerNavigation(c, category, found, approximate);
                    }
                };
            });
        });
    }

    private void offerNavigation(Conversation c, PlaceCategory category, List<Place> places, boolean approximate) {
        lastTarget = places.get(0).navigationTarget();
        lastTargetName = PlacesText.name(places.get(0), category, c.tamil());
        List<String> names = new ArrayList<>();
        for (Place p : places) names.add(p.name);
        c.ask(PlacesText.nearbyList(category, places, approximate, c.tamil()), reply -> {
            int pick = ReplyChoice.pick(reply, names);
            if (pick >= 0) {
                goToPlace(c, places.get(pick), category);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            if (c.isYes(reply) || wantsNavigation(reply)) {
                goToPlace(c, places.get(0), category);
                return true;
            }
            return false;
        });
    }

    /**
     * "Navigate", "take me there", "yes, directions please". Before, "take me home" or "directions to the office" said
     * instead started navigation to the nearest ATM/hospital that was just listed.
     */
    static boolean wantsNavigation(String reply) {
        if (reply == null) return false;
        return reply.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("[.!,]", "").matches(
                "^(?:yes |yeah |ok |okay |sure )?(?:please )?(?:navigate|take me|go|directions|show me the way|get directions)"
                        + "(?: there| to it| to that| to the (?:first|nearest|closest) one)?(?: please| now)?$");
    }

    private void goToPlace(Conversation c, Place p, PlaceCategory category) {
        String name = PlacesText.name(p, category, c.tamil());
        lastTarget = p.navigationTarget();
        lastTargetName = name;
        String away = p.distance >= 0 ? GeoMath.spokenDistance(p.distance, c.tamil()) : "";
        c.launchAndEnd(Navigator.navigate(c.context(), p.navigationTarget()),
                c.t(name + (away.isEmpty() ? "" : ", " + away + " தொலைவில்") + " - வழிகாட்டல் தொடங்குகிறது.",
                        "Taking you to " + name + (away.isEmpty() ? "" : ", " + away + " away") + "."));
    }

    // ------------------------------------------------------------------ share location

    private void share(Conversation c, String contactName, String command) {
        Context ctx = c.context();
        if (!ContactHelper.hasPermission(ctx)) {
            c.reply(c.t("அதற்கு தொடர்புகள் அனுமதி தேவை. ஆப்பின் அமைப்புகளில் Contacts அனுமதியை அனுமதிக்கவும்.",
                    "I need contacts permission for that. Please allow Contacts for Jarvis in its settings."));
            return;
        }
        if (contactName == null || contactName.isEmpty()) {
            c.ask(c.t("உங்கள் இருப்பிடத்தை யாருக்கு அனுப்ப வேண்டும்?", "Who should I send your location to?"), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                String name = reply.trim().replaceFirst("(?i)^(?:to|send (?:it )?to|share (?:it )?with|with) ", "").trim();
                if (name.isEmpty()) return false;
                resolveContact(c, name, command);
                return true;
            });
            return;
        }
        resolveContact(c, contactName, command);
    }

    private void resolveContact(Conversation c, String name, String command) {
        Context ctx = c.context();
        List<Contact> matches = ContactHelper.findMatches(ctx, name, ConfigManager.getMinSimilarity(ctx));
        if (matches.isEmpty()) {
            c.reply(c.t(name + " உங்கள் தொடர்புகளில் இல்லை.", "I couldn't find " + name + " in your contacts."));
            return;
        }
        if (!ContactHelper.isAmbiguous(ctx, name, matches)) {
            sendLocation(c, matches.get(0), command);
            return;
        }
        List<Contact> options = matches.subList(0, Math.min(3, matches.size()));
        List<String> names = new ArrayList<>();
        for (Contact m : options) names.add(m.getName());
        String list = String.join(c.t(" அல்லது ", " or "), names);
        c.ask(c.t(list + " - யாருக்கு அனுப்ப வேண்டும்?", "Did you mean " + list + "?"), reply -> {
            int pick = ReplyChoice.pick(reply, names);
            if (pick >= 0) {
                sendLocation(c, options.get(pick), command);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private void sendLocation(Conversation c, Contact contact, String command) {
        withLocation(c, location -> {
            String link = GeoMath.mapsLink(location.getLatitude(), location.getLongitude());
            String body = isApproximate(c.context(), location)
                    ? "I'm around here (approximate): " + link
                    : "I'm here: " + link;
            // MessageFlow asks which app (unless named), reads the text back and confirms before sending.
            MessageFlow.start(c, contact, body, MessageFlow.appNamedIn(c, command));
        });
    }

    // ------------------------------------------------------------------ shared helpers

    /** Runs {@code then} with a position, or explains (one reply) why there is none. */
    private void withLocation(Conversation c, Consumer<Location> then) {
        Context ctx = c.context();
        switch (LocationFinder.status(ctx)) {
            case NO_PERMISSION:
                c.reply(c.t("அதற்கு இருப்பிட அனுமதி தேவை. ஆப்பின் அமைப்புகளில் Location அனுமதியை அனுமதிக்கவும்.",
                        "I need location permission for that. Please allow Location for Jarvis from the Settings button in the app."));
                return;
            case DISABLED:
                c.ask(c.t("உங்கள் போனில் லொகேஷன் அணைக்கப்பட்டுள்ளது. லொகேஷன் அமைப்பைத் திறக்கட்டுமா?",
                        "Your phone's location is switched off. Shall I open the location settings?"), reply -> {
                    if (c.isYes(reply)) {
                        c.launchAndEnd(Navigator.openLocationSettings(ctx),
                                c.t("லொகேஷன் அமைப்பு திறக்கப்படுகிறது. அதை ஆன் செய்யுங்கள்.",
                                        "Opening location settings. Please switch Location on."));
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    return false;
                });
                return;
            default:
                LocationFinder.find(ctx, location -> {
                    if (location == null) noFix(c);
                    else then.accept(location);
                });
        }
    }

    private static void noFix(Conversation c) {
        c.reply(c.t("இப்போது உங்கள் இருப்பிடத்தைப் பெற முடியவில்லை. சிறிது நேரம் கழித்து, முடிந்தால் ஜன்னல் அருகில் இருந்து மீண்டும் முயற்சிக்கவும்.",
                "I couldn't get a location fix right now. Please try again in a moment, ideally near a window."));
    }

    private static void networkError(Conversation c) {
        c.reply(c.t("மன்னிக்கவும், வரைபட சேவையை அணுக முடியவில்லை. இணைய இணைப்பைச் சரிபார்க்கவும்.",
                "Sorry, I couldn't reach the map service. Please check the internet connection."));
    }

    private static boolean isApproximate(Context ctx, Location location) {
        return !LocationFinder.hasFine(ctx) || !location.hasAccuracy() || location.getAccuracy() > APPROXIMATE_METERS;
    }

    /**
     * Runs blocking work off the main thread; the Runnable it returns (the reply) runs on the main
     * thread. Exactly one reply is spoken, also on errors and when the services are too slow.
     */
    private void lookup(Conversation c, Supplier<Runnable> work) {
        AtomicBoolean done = new AtomicBoolean();
        Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) {
                c.reply(c.t("மன்னிக்கவும், வரைபட சேவை மிகவும் தாமதமாகிறது. சிறிது நேரம் கழித்து முயற்சிக்கவும்.",
                        "Sorry, the map service is taking too long. Please try again in a little while."));
            }
        };
        main.postDelayed(timeout, LOOKUP_TIMEOUT_MS);
        EXECUTOR.execute(() -> {
            Runnable result;
            try {
                result = work.get();
            } catch (RuntimeException e) {
                result = () -> networkError(c);
            }
            Runnable reply = result;
            main.post(() -> {
                if (done.compareAndSet(false, true)) {
                    main.removeCallbacks(timeout);
                    reply.run();
                }
            });
        });
    }
}
