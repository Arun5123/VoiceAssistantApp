# UI and look

## What it does
- **HUD look everywhere (2026-12-02, `features/hudkit/`):** one shared kit, styled after the owner's reference mockups. `HudFrame`
  (glass fill, glow outline, corner brackets for panels; SOLID for Call / End call / the chosen tab; lights up when pressed), `HudGlyph`
  (line icons drawn in code: mic, crossed mic, dialpad, speaker, pause, swap, star, backspace, in/out/missed arrows, chevron; "badge"
  mode puts the icon in a glowing circle that fills when on), `HudBackdrop` (navy gradient, faint grid, top glow, screen-corner braces;
  still), `ReactorRing` (turning tick/arc/dotted rings around any child, faster when busy), `SignalWave` (meter bars; decoration only,
  since Android gives no call-audio level). Rings and wave follow `HudKit.frameMs`: still with animations off, in battery saver, with
  the screen off or below 20% on battery; 15 fps on battery; 30 fps charging; stopped when hidden.
- **HUD battery modes (P12, batch 17, `HudPower`):** one shared power listener for every animated HUD view: the main HUD hero
  (`HudView`, and the mic button it redraws), both floating bubbles (`HudBubbleView`, `MascotBubbleView`), and the hudkit rings and
  wave. One receiver on the application context (battery level, charger, battery saver, screen on/off) is held while any of these
  views is attached and dropped with the last one; views follow changes live. Policy (`HudKit.frameMs`, pure): **still** (one frame,
  no frame callbacks or blink timer at all) with the screen off, in battery saver, below 20% on battery or with the system animator
  scale at 0; **15 fps max** on battery; **30 to 60 fps** while charging (`HudKit.paceMs` keeps each view's own rate between 16 and
  33 ms: hero 60 fps listening/thinking/speaking, 30 fps idle; HUD bubble 50 fps; mascot 60 fps). Nothing runs while a view is
  hidden or detached. The animator-scale setting has no broadcast, so it is re-read when a view is shown again. Logcat tag `HudPower`
  logs each policy change ("HUD frames: still" / "HUD frames: 15 fps max").
- **HUD skin for every other screen (round 2, `HudSkin`):** settings, permissions centre, what I can do, inbox, know your world,
  shop, money book, sheets, call answering, emergency SOS, voice tone, what Jarvis remembers, simple mode, keep-Jarvis-listening and
  the pop-ups are themed as they open, by rules in `HudSkinRules` (pure). Their own code and layouts are unchanged; a screen that
  draws its own HUD is listed in `HudSkin.OWN_LOOK`. AlertDialogs use the `HudDialog` theme; the home-screen widget uses HUD drawables.
- **Dialer and call screen (HUD look):** keypad keys show their letters; recents are cards with a direction icon, missed calls in a red
  card; contacts show an initial in a cyan ring; empty favourites show a "No favourites yet" card with "Browse contacts". In-call: the
  avatar sits in turning rings (green ringing, red emergency), a wave moves while connected and not muted, controls are round icons with
  labels. Tapping a list row still only fills the keypad; only Call places a call.
- **App theme:** accent `#2FE6FF`, navy surfaces and bars; `hud_card_bg` (corner brackets, top tick) and `chip_bg` (glow edge) restyle
  the main-screen cards and chips; the main screen uses `HudBackdrop`.
- **Technical HUD hero (hud, batch 14j):** default look of the main screen. Core of ~360 drifting particles, five rings (dashed white, cyan and purple arc segments, a dotted ring, an inner cyan arc) turning at different speeds and directions, four compass ticks and 36 minor ticks, symbol labels on the dotted ring, an outer particle haze, and a waveform line through the centre. Per state: standby/ready = slow rings and a dim line; listening = rings speed up, core pulses with the mic level, live wave; thinking = rings sweep with a bright scanner arc and the core spins; speaking = wave and core follow a speech beat (an imitation: the TTS engine gives no audio level); paused = grey, still; error = red flash. Header values are real (version name, network state, measured latency of the last spoken turn, VAD from the listening state); no number is invented. Status line shows the real stage; the mic button below taps like the talk button. Frames stop when hidden; a still picture with the screen off, in battery saver, below 20% on battery, when the animator scale is 0 or the mic is paused; 15 fps max on battery (see HUD battery modes); dots drop when frames run slow.
- **Look setting:** Settings "Look" button toggles Technical HUD (default) / Friendly buddy (particle mascot, big talk button). Voice: "use the HUD look", "use the technical look", "use the friendly look", "use the buddy look". The floating bubble swaps live (HUD: mini core with two arc rings; buddy: mascot).
- **Listening panel (listenviz, batch 14):** a graphic showing Jarvis's state: listening, thinking, speaking, paused,
  stepping aside. Shows on the main screen and the bubble; text labels in English and Tamil.
- **Mascot face (particles, batch 14):** a friendly particle mascot in the main screen's hero panel, with a tap to talk.
  Animates only when visible and the screen is on; drops dots if frames run slow. The loading spinner is a comet ring.
- **At a glance card (help/DashStatus, StatusModel, batch 14i):** main-screen card with seven status rows (call answering, phone app, screen reading,
  notification access, payment step-aside, companion/message saving, wake word). Chips show colour and ON/OFF text; "N things need you" counts the OFF
  rows that matter (screen reading, notification access, payment step-aside, wake word). Tap opens the setting; payment and message saving toggle with a
  toast. Collapsible; refreshed on resume. Tamil labels in Tamil mode.
- **Dashboard tiles:** the "Ask me with one tap" row starts with Phone (DialerActivity), Calls (CallSettingsActivity), Know your world (WorldActivity),
  Bills and Deliveries (run "any pending bills" / "any deliveries today") and "What I can do".
- **What I can do screen (help/CapabilitiesActivity, HelpAreas):** 15 areas matching the docs files; phrases come from FeatureExamples at runtime
  (HelpAreas maps every owner to an area, a test fails on an unmapped owner). Tap a phrase to run it. Opened by the tile and by "what can you do" when unlocked.
- **Floating bubble (services/FloatingWidgetService, MascotBubbleView):** a small mascot bubble over other apps that snaps to
  the screen edge. Hidden while payment apps are in front.
- **Pop-up cards (cards, billcards, delivery):** detail cards for portfolio, bills and deliveries, closed by voice ("close it").
- **Talk level (talklevel, batch 17):** one setting for how much Jarvis says: quiet, normal (default) or chatty. Quiet: the
  shortest answers (inbox, stocks, news and web answers keep one sentence plus every safety or caveat sentence; "tell me more" and
  the pop-up card still have all of it), no "Anything else?", no "Want the rest?" or "want to hear more?" offers, no nudges Jarvis
  starts by itself, and a softer volume (TTS volume 0.7). Normal: exactly the earlier behaviour (pinned by tests). Chatty: three
  sentences for inbox/stocks/news, a follow-up after every answer with a little warmth ("Happy to help. What else can I do?"),
  and "want to hear more about ...?" after every web answer. Safety replies are spoken as written at every level. One place:
  `TalkLevel` (policy) read by `ReplyPost` (budget), the follow-up and offer code in SpeechProcessor, the speaking volume and
  friend nudges. Settings: the "Talk level and voice" screen leads with the talk-level choice.
- **Voice tone presets (voicetone, batch 14):** deeper, female, cheerful, calm, soft, fast; the voice is picked offline per
  language. Speed phrases stay with the speech settings. Still work by voice and on the settings screen, below the talk level;
  male/female voice and speed are unchanged.
- **App icon (batch 14):** adaptive launcher icon: dot-particle face, voice arcs and an orbit ring, navy background.

- **Permissions centre (14k, `features/perms/`):** a dialog-style screen listing everything Jarvis can use in groups (hearing, people and calls,
  messages and diary, around you, screen and notifications, keeping Jarvis running, phone roles), each with a one-line why, a live ON/OFF
  status and a tick (recommended ones pre-ticked; default phone app, call screening and Do Not Disturb access are the owner's choice, unticked).
  "Allow selected": (1) ONE batched Android permission request for every ticked runtime permission; (2) Jarvis's own accessibility service and
  notification listener switched on directly when WRITE_SECURE_SETTINGS is granted (merge, never removing others), otherwise they join the
  guided list; (3) a guided "Step n of m" walk through the Settings-only items (usage access, display over other apps, battery unrestricted,
  exact alarms, full-screen alerts, Do Not Disturb, default phone app, call screening app): Open, Next (skip) and Stop; coming back from a
  Settings screen moves on by itself when the item is now on; already-granted items are skipped. Opens by itself on the first run, and then at
  most once a day while an item the owner chose is off (unticked items are never nagged about). Reached from Settings ("Allow feature
  permissions" now opens it), from the "N things need you" badge on the At-a-glance card, and by voice "fix my permissions". The Screen reading
  and Notification access rows on the card switch on directly when WRITE_SECURE_SETTINGS is granted.

## Music player screen (batch 18, `features/musicui/`)
Open it from the "🎵 Music" chip on the main screen (after Phone), the mini bar while a song is queued, the simple-mode
"🎵 பாட்டு / Music" tile (next to a big "⏹ Stop music" tile), or by voice ("open music player").
Jarvis's own player screen in the HUD look, all views built in code (own look: add `MusicPlayerActivity` to `HudSkin.OWN_LOOK`).
Tabs: **Now** (reactor ring with a live spectrum from `android.media.audiofx.Visualizer` on `MusicApi.audioSessionId()`, calm breathing
wave when RECORD_AUDIO is refused or fails; title, artist, group label, seek bar polled 4x/s only while the screen is shown, shuffle,
prev, play/pause, next, repeat, **Sound**, up-next list of 40), **Songs / Artists / Albums** (searchable; tap plays the visible list;
**Select** then **Add to group**, existing or new), **Groups** (create, open, play, shuffle, rename, delete with an on-screen
confirm, remove songs, drag the handle to reorder). **Sound** panel: presets, EQ sliders (hidden when the phone has no equalizer),
bass, surround, loudness, vocal boost, pitch -6..+6, speed 0.5..2.0 with reset, Vocal Normal / Quick karaoke / AI karaoke (AI first
time per song takes a minute or two). Without audio permission a message and an "Allow audio access" button ask for it.
`MiniPlayerView`: slim bar (song, play/pause, next; tap opens the screen; hidden when nothing is queued) for the main screen.
Say: "open music player", "show my music", "open my songs", "open play groups", "open equalizer", "show sound settings"
(`MusicScreenFeature`, id `musicui`; never "play ..."). Code: `MusicPlayerActivity`, `NowPlayingPane`, `LibraryPane`, `GroupsPane`,
`SoundPanel`, `VisualizerRing`, `MiniPlayerView`, `MusicUi` (builders), `MusicUiLogic` (pure, `MusicUiLogicTest`).
Unverified until a phone screenshot: layout, drag feel, spectrum look. Screen text is English only for now.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| talklevel | "talk less", "be brief", "you talk too much", "be more chatty", "talk more", "normal talk level", "what's your talk level", "open talk level settings"; "talk normally" (builtin:voice) also sets it back to normal. Not talklevel: "be quiet", "shut up" (stop words), "talk more about cricket" |
| voicetone | "speak in a deep voice", "use a female voice", "use a male voice", "sound more cheerful", "speak softly", "sound calm", "use the fast voice", "what voices do you have", "open voice tone settings", (built-in, not voicetone: "reset your voice", "change your voice") |
| cards | "show that again", "show me the details", "stop showing pop-ups", "show pop-ups again", "watchlist details", "show my portfolio in detail" |
| perms | "fix my permissions", "check my permissions", "open the permissions centre", "which permissions are missing" |
| hud | "use the hud look", "use the friendly look", "switch to the technical look", "use the buddy look" |
| listenviz, particles | no voice phrases (visual only) |

## Code (packages)
`features/hudkit/` (HudSkin + HudSkinRules (pure, `HudSkinRulesTest`), HudKit (pure, `HudKitTest`), HudPower (shared power listener), HudFrame, HudGlyph, HudBackdrop, ReactorRing, SignalWave, HudTicker); used by `features/dialer/DialerUi`, `DialerActivity`, `InCallActivity`, `activities/MainActivity`.
`features/hud/` (HudView, HudMicView, HudBubbleView, HudGeometry, HudAnim, HudParams, WaveBuffer, HudLatency, HudStage, HudLook, HudFeature); hooks: `VoiceAssistantService.onEndOfSpeech` and `SpeechProcessor.speak` (latency), `SpeechProcessor.processCommand` and `OutboundGuard.open` (stage). Host-side preview renderer (same geometry): `.jarvis-work/batch14/hud-preview/HudPreview.java`, output `.jarvis-work/batch14/ref/hud-preview.png`.
`features/perms/` (PermItem, PermCatalog, PermPlan, PermsPrompt, SecureList (pure); PermStatus, PermsPrefs, SecureGrant, PermissionsActivity, PermsFeature), `features/payguard/AutoReenable`, `features/help/` (HelpAreas, StatusModel, DashStatus, CapabilitiesActivity), `features/listenviz/` (ListenState, ListenMachine, ListenOrbView, ListenLabels, Pulse, ListenHaptics),
`features/particles/` (MascotModel, FaceSim, FaceBehaviour, ParticleFaceView, ParticleSpinnerView, MascotBubbleView, FrameBudget,
SpinnerMath), `features/voicetone/` (VoiceTone, VoicePick, VoiceTones, VoiceToneActivity, VoicePreview), `features/talklevel/` (TalkLevel,
TalkLevelCommands (pure, `TalkLevelTest`), TalkLevels, TalkLevelFeature; `utils/ReplyPostTalkLevelTest`), `features/cards/`,
`res/drawable/ic_launcher_*.xml` and `mipmap-anydpi/ic_launcher*.xml`; icon generators in `.jarvis-work/batch14/icon/`.

## Settings and permissions
- Vibration (VIBRATE) for the optional listening tick, which is OFF by default.
- Floating bubble needs "display over other apps" (SYSTEM_ALERT_WINDOW). Turn it off before paying (see safety-and-privacy.md).
- No new permissions for the face, the panel or the icon.
- WRITE_SECURE_SETTINGS (14k) is declared; Android never shows a dialog for it. The owner grants it once from a computer: `adb shell pm grant com.example.voiceassistant android.permission.WRITE_SECURE_SETTINGS`.

## Known limits
- HUD look (2026-12-02): dialer tabs and the main screen checked on the phone by screenshot; the in-call screen is checked by build only
  (needs a real call). Round 2 screens were checked by screenshot on the phone (15 screens). Round 3 (2026-12-02): camera (vision),
  photo grid, document scan (Google's own scanner screen), Settings > Calls and the bill pop-up with real bills checked by screenshot;
  the bill pop-up says "Looking at your bills..." while it loads and an empty photo grid says "No photos to show." Not looked at yet:
  find-my-phone (shows only while it is ringing, owner test O4) and the ask pop-up with a real question (owner session O3). The skin recolours text once per change, so a
  screen that draws text with coloured spans keeps those span colours.
- The HUD is checked by build, unit tests and a host-side render; the on-phone look and frame rate are unverified. The battery
  modes (P12) are checked by JVM tests of the policy (`HudKitTest`, `HudTest`) and a kit compile only; the live switch on charger,
  battery saver and screen off is unverified on the phone.
- Latency is measured only for spoken commands (typed ones have no end of speech). The stage line shows routing and web fetching; "local data" is not distinguished.
- The mascot and bubble were checked by build and unit tests; the on-phone look is unverified per screen.
- Minimum Android version is 8.0 (API 26): the icon uses adaptive icons; there are no PNG mipmaps.
- Haptics are optional and off.
- Voice presets depend on the voices installed on the phone; a missing voice falls back to the default (unverified).
- Talk level (batch 17): checked by JVM tests only; the quiet volume on the phone's TTS engine and the settings screen are unverified.
  Quiet shortens web answers in English only (a Tamil answer is translated after it is chosen).
