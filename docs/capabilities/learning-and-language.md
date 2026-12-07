# Learning and language

## What it does
- **Translate (language):** on-device translation from English to Indian and world languages ("translate this to tamil").
  Speech is English by the time it reaches the router, so Tamil input is translated first.
- **Dictionary (language):** meaning, spelling, synonyms, opposites, word of the day.
- **Daily word and quick quiz (learning):** a new English or Tamil word at a time you pick; a quiz on words learned;
  "explain today's news simply".
- **Word quiz (wordquiz):** the day after a word of the day, Jarvis asks what it means (7 PM); "quiz me on my words" on demand.
- **Pronunciation practice (practice):** Jarvis says a sentence, you repeat it, it points out words it heard differently
  (with tips for v/w, th and z). The check is only as good as the phone's speech recognition.
- **Teaching names (vocabulary):** teaches Jarvis names it mishears, by spelling them out. Also in friend-and-persona.md (understand).
- **Knowledge (knowledge):** "tell me more" and "read more" on the last answer (encyclopedia extract); what happened on this day;
  air quality. All public pages, no key.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| language (translate) | "translate this to tamil", "translate to Hindi", "how do I say thank you in Tamil" |
| language (dictionary) | "teach me a new word", "define ubiquitous", "spell necessary", "word of the day", "opposite of brave" |
| learning | "quick quiz", "daily word at 8", "explain today's news simply", "teach me a Tamil word", "teach me a word" |
| wordquiz | "quiz me on my words", "word quiz", "revise my words", "vocabulary quiz" |
| practice | "practice english", "pronunciation practice", "improve my english", "speaking practice" |
| vocabulary | "learn a new name", "teach you a new name", "unlearn ezhil" |
| knowledge | "read it all", "tell me more", "keep going", "read more" |

## Code (packages)
`features/language/` (TranslateFeature, DictionaryFeature), `features/learning/`, `features/wordquiz/` (7 files),
`features/practice/` (PronunciationFeature), `features/vocabulary/` (11 files), `features/knowledge/` (KnowledgeFeature).

## Settings and permissions
- Translation uses on-device ML Kit; how the models are downloaded and whether it works offline is unverified per language.
- Microphone (speech) for pronunciation; notifications for the daily word and the quiz (POST_NOTIFICATIONS).
- Knowledge and dictionary answers use public pages (no key); the request is checked by OutboundGuard.

## Known limits
- Pronunciation scores are a guess from speech recognition; treat them as tips, not grades.
- Dictionary and encyclopedia answers are checked for sense (WikiGate); when unsure, Jarvis says so and offers a web search.
- Tamil output is limited to the phrases and translation models present; other Tamil questions are routed in English.
- "Tell me more" works only right after an answer; the subject is kept for that turn.
