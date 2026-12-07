package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;

public class VoiceScriptTest {
    @Test
    public void picksLanguageFromScript() {
        assertEquals("hi-IN", SpeechProcessor.scriptLanguageTag("नमस्ते, आप कैसे हैं"));
        assertEquals("te-IN", SpeechProcessor.scriptLanguageTag("ధన్యవాదాలు"));
        assertEquals("kn-IN", SpeechProcessor.scriptLanguageTag("ಧನ್ಯವಾದಗಳು"));
        assertEquals("ml-IN", SpeechProcessor.scriptLanguageTag("നന്ദി"));
        assertEquals("bn-IN", SpeechProcessor.scriptLanguageTag("ধন্যবাদ"));
        assertEquals("gu-IN", SpeechProcessor.scriptLanguageTag("આભાર"));
        assertEquals("ar", SpeechProcessor.scriptLanguageTag("شكرا"));
        assertEquals("ru-RU", SpeechProcessor.scriptLanguageTag("Спасибо"));
        assertEquals("ko-KR", SpeechProcessor.scriptLanguageTag("감사합니다"));
        assertEquals("zh-CN", SpeechProcessor.scriptLanguageTag("谢谢"));
        assertEquals("ja-JP", SpeechProcessor.scriptLanguageTag("ありがとう"));
        assertEquals("ja-JP", SpeechProcessor.scriptLanguageTag("日本語でありがとう"));
    }

    @Test
    public void latinAndTamilKeepTheirOwnVoice() {
        assertNull(SpeechProcessor.scriptLanguageTag("Good morning, sir."));
        assertNull(SpeechProcessor.scriptLanguageTag("Bonjour"));
        assertNull(SpeechProcessor.scriptLanguageTag("வணக்கம் சார்"));
        assertNull(SpeechProcessor.scriptLanguageTag("12:30"));
        assertNull(SpeechProcessor.scriptLanguageTag(null));
    }

    @Test
    public void mostlyEnglishWithOneForeignWordStaysEnglish() {
        assertNull(SpeechProcessor.scriptLanguageTag("The Hindi word for water is पानी, sir, and it is used everywhere."));
    }

    @Test
    public void splitsTranslationReplyIntoTwoVoices() {
        List<String> parts = SpeechProcessor.voiceSegments("In Hindi: नमस्ते");
        assertEquals(2, parts.size());
        assertEquals("In Hindi:", parts.get(0));
        assertEquals("नमस्ते", parts.get(1));

        parts = SpeechProcessor.voiceSegments("இந்தி மொழியில்: नमस्ते");
        assertEquals(2, parts.size());
        assertEquals("नमस्ते", parts.get(1));
    }

    @Test
    public void followUpAfterTranslationGoesBackToTheReplyVoice() {
        List<String> parts = SpeechProcessor.voiceSegments("In Hindi: शुभ रात्रि. Anything else, sir?");
        assertEquals(3, parts.size());
        assertEquals("In Hindi:", parts.get(0));
        assertEquals("शुभ रात्रि.", parts.get(1));
        assertEquals("Anything else, sir?", parts.get(2));
    }

    @Test
    public void sameScriptIsNotSplit() {
        assertEquals(1, SpeechProcessor.voiceSegments("Note: the time is 5 pm.").size());
        assertEquals(1, SpeechProcessor.voiceSegments("In French: Bonjour").size());
        assertEquals(1, SpeechProcessor.voiceSegments("Hello").size());
    }
}
