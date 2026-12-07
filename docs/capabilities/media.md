# Media

## What it does
- **Songs on the phone (music, batch 14):** plays local songs by mood, title, artist or genre. Mood comes from tags the
  owner set ("tag this song as happy") and then a keyword table (English and Tamil transliterations). Shuffles.
- **YouTube and YouTube Music:** searches by intent (no API) when asked ("play X on YouTube") or when nothing local matches.
- **Controls:** next, previous, pause, resume, stop, what's playing. Works while Jarvis's own music plays.
- **Player engine (batch 18):** Jarvis's own music player keeps a queue (shuffle, repeat off/all/one), seek, position,
  listeners (`MusicApi`), lock-screen / headset / Bluetooth buttons (framework MediaSession) and the existing notification.
  Sound effects on the player's audio session: equalizer presets (flat, bass, vocal, treble, tamil melody, kuthu, night,
  custom), bass boost, surround, loudness, vocal boost (lifts 1-4 kHz), pitch (-6..+6 semitones) and speed (0.5-2.0x via
  PlaybackParams). Settings are saved and re-applied to every song. Karaoke modes ask the installed SourceResolver for a
  voice-free copy; none installed = "Karaoke isn't ready yet". Repeat off now ends the queue after the last song.
- **Radio and other music apps (media):** Tamil FM, Radio Mirchi and similar stations; Spotify and other apps are
  opened by name.
- **Site-name cleanup:** download-site names and quality tags (for example "kbps", "HQ") are removed from titles.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| music | "play song", "play a happy song", "play some sad songs", "play my workout songs", "play songs by Anirudh", "play Kadhal Kadhal on YouTube", "play ilaiyaraaja on youtube music" |
| media (control) | "next song", "pause the music", "resume music", "previous song" |
| media (radio) | "tamil fm", "Radio Mirchi", "kiss fm", "play tamil radio" |
| media (play anything) | "play Anirudh songs on Spotify", "play Tamil FM" (normal pass, last; the first from the class header) |

Tag phrases ("tag this song as happy") match only while a song is playing, so they are not in the examples table.

### Say (player effects, while Jarvis's music plays unless noted)
"bass boost on/off", "set equalizer to tamil melody" (also works with no music), "vocal boost on", "increase / decrease the pitch",
"reset pitch", "play faster / slower", "normal speed", "surround on/off", "reset sound effects", "repeat this song",
"repeat all", "repeat off", "shuffle on/off", "go forward 30 seconds", "rewind 10 seconds", "karaoke mode on", "quick karaoke",
"turn off karaoke" (these three work with no music), "what effects are on".

## Code (packages)
`features/music/` (MusicFeature, MusicLibrary via MediaStore, MusicPlan, MusicMatch, MusicMoods, MusicPlayer, MusicReceiver; engine: MusicApi, FxState, FxPresets, FxCodec, MusicQueue, FxCommands, MusicFx, MusicSession),
`features/media/` (MediaControlFeature early pass, MediaFeature radio, RadioPlayer, MediaPlayFeature last).

## Settings and permissions
- READ_MEDIA_AUDIO (Android 13+; "Allow access to music and audio"), or the older storage permission on older phones.
- Notification permission for the ongoing player notification (Pause, Next, Stop).
- Audio focus and ducking are handled by the player; the wake word pauses while music plays.

## Known limits
- Effects, pitch/speed, MediaSession and the vocal-mode restart use Android audio APIs: JVM-tested only for the pure parts
  (presets, codec, queue, parsing); phone behaviour (some phones lack bass boost / surround / pitch) is unverified.
- Radio and plain http (review S7, 2026-12-02): an http-only station plays only when its host is in
  `res/xml/network_security_config.xml` (zeno.fm and the stream platforms Tamil stations use; zeno redirects to surfernetwork.com).
  Other http-only stations are skipped by `RadioQuery.pick`, which checks each host. To get a missing station back, add its stream host
  there (stream hosts only). On 2026-12-02, 19 of 184 Tamil directory stations were http-only. Phone-checked: AR Radio (https) and
  M S Viswanathan FM (http via zeno) both played.
- Only songs on the phone's media store are found; files outside it are not.
- Mood is a keyword match plus the owner's tags; it is a guess, not a music analysis.
- YouTube and Spotify are opened or searched, never played inside Jarvis; playback is up to the app.
- Radio, podcasts, news and games in other apps are deferred (not built).
- The live music library scan and first-play wait are verified only on the owner's phone build (unverified in general).

## Karaoke copies (batch 18, `features/karaoke`)
- Voice-free copy of a local song, made once and cached in app files `karaoke/copies/` (LRU, cap about 1.5 GB, excluded from backup). The player gets it through `MusicApi.SourceResolver` (`KaraokeResolver`): copy ready, it plays; otherwise the original plays while the copy is made in the background (one worker thread), then the player switches at the same spot.
- Quick (`VOCAL_QUICK_KARAOKE`): decode with MediaCodec, cancel what is identical in both channels (L-R), keep mono content under 150 Hz so bass survives. Seconds per song. Mono songs: Jarvis says quick karaoke cannot work.
- AI (`VOCAL_AI_KARAOKE`): on-device Spleeter 2-stems model in 15 s chunks with 1 s cross-fade (`AiPipeline`, behind the `StemEngine` seam). Needs the model download and the engine library; until both exist the original plays and "karaoke status" says what is missing.
- Voice: "download the karaoke model" (asks yes first, says the size), "karaoke status", "clear karaoke cache", "make karaoke version of this song" (say "AI karaoke" for the AI one). Turning karaoke on/off is the music engine's.
- Work waits under 20% battery when not charging. Only the model file is downloaded (https via OutboundGuard, SHA-256 checked); nothing about the owner or songs leaves the phone.

## Play groups (batch 18, `features/playlists`)
- Play groups are the owner's playlists: named groups of songs on the phone, kept in the feature's own store (`feature_playlists`, in backups). Songs are kept by content URI plus title and artist, so a group still finds its songs after a rescan changes the URI; songs gone from the phone are skipped.
- Voice: "create a group called Workout" (also "make a new play group named Car"), "list my play groups" ("list my groups" alone stays with group messages), "rename group Workout to Gym", "delete group Workout" (asks first; needs a spoken yes; the songs stay on the phone).
- Voice: "add this song to Workout" (the song playing now), "add Kadhal to my Workout group", "remove this song from Workout", "remove Kadhal from Workout".
- Voice: "play Workout", "play my Workout group", "play group Workout", "shuffle Workout", "play Kadhal from Workout" (starts at that song), "what's in Workout" (lists the first five songs).
- Names match loosely: "work out" finds "Workout", plurals and small slips count, "my car songs" finds "Car". Two close names give no guess (Jarvis asks again).
- Only a name that is an existing group takes the command. "play a happy song", "add milk to my shopping list", radio and YouTube requests keep their owners. A group named like a song or a mood wins its own phrase ("play happy" when a group "Happy" exists).
- Groups are only changed by voice or the player screen; nothing is sent off the phone.

## Player screen (batch 18, `features/musicui`)
Say "open music player", "open my songs", "open play groups" or "open equalizer", or tap the mini bar on the main screen. Details: `ui.md`, section "Music player screen".
