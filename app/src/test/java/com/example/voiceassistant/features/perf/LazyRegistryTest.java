package com.example.voiceassistant.features.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;

import org.junit.Test;

import java.util.List;

/** The lazy registry keeps the table's order and size, builds on first use only, and hands back the same object each time. */
public class LazyRegistryTest {
    /** The registry order before the lazy change (batch 12 snapshot). A new feature appends/inserts here on purpose. */
    private static final String[] ORDER = {
            "SosFeature",
            "TorchSosFeature",
            "SurvivalFeature",
            "FlightFeature", // batch 12 wave BC: decision 9 (recorder R2b), after survival
            "VoiceIdFeature",
            "CardsFeature",
            "DataReviewFeature", // batch 12 wave BC: decision 17 (owner NEEDS 1), before FriendFeature
            "FriendFeature",
            "EasyFeature",
            "PersonaFeature",
            "DayPlanFeature",
            "ShopFeature",
            "LockScreenFeature",
            "ShortcutsFeature",
            "UnderstandFeature",
            "VocabularyFeature",
            "VaultFeature",
            "ProfileFeature",
            "NicknameFeature",
            "DialerFeature", // batch 14h
            "CallAnswerFeature", // batch 14g
            "CallNotesFeature",
            "CallFollowFeature", // batch 14
            "GroupMsgFeature",
            "AutoDeclineFeature",
            "CallScreenFeature",
            "FamilyFeature",
            "CallLogFeature",
            "EmailFeature",
            "MissedFeature",
            "WorldFeature", // batch 14e
            "DigestFeature",
            "MeetingPrepFeature",
            "LearningFeature",
            "OtpFeature",
            "AutoReplyFeature",
            "SchedMsgFeature",
            "TriggersFeature",
            "DrivingModeFeature",
            "FocusFilterFeature",
            "VoiceNoteFeature",
            "RecorderFeature",
            "FollowUpFeature",
            "GeoFeature",
            "DevkitFeature",
            "HudFeature",
            "VoiceToneFeature", // batch 14d
            "SheetsFeature", // batch 14
            "HealthReminderFeature",
            "HourlyTimeFeature",
            "AlarmListFeature",
            "ReminderListFeature",
            "RecurringReminderFeature",
            "MedsFeature",
            "WorldClockFeature",
            "DateMathFeature",
            "StopwatchFeature",
            "FocusFeature",
            "FundFeature",
            "MarketsFeature", // batch 14e
            "TraderFeature",
            "TamilTimesFeature",
            "RainAlertFeature",
            "WishesFeature",
            "BirthdayFeature",
            "SplitBillFeature",
            "SchemesFeature",
            "InvestFeature",
            "BillCardsFeature", // batch 14f
            "BillPlanFeature",
            "SubscriptionsFeature",
            "BillCheckFeature",
            "UpiPayFeature",
            "PayGuardFeature", // batch 14
            "PermsFeature", // batch 14k
            "PlanFeature",
            "MailSweepFeature", // batch 14
            "CompanionFeature", // batch 14
            "LedgerFeature",
            "ExpensesFeature",
            "BillDueFeature",
            "DeliveryFeature", // batch 14f
            "SmsFeature",
            "MoneyFeature",
            "WidgetFeature",
            "WakeTrainingFeature",
            "PersonalSearchFeature",
            "ListsFeature",
            "MemoryFeature",
            "AskAiFeature",
            "InboxFeature",
            "WhatsAppFeature",
            "ChatReadFeature",
            "ReadAloudFeature",
            "ScreenFeature",
            "DiaryFeature",
            "MorningFeature",
            "WordQuizFeature",
            "HabitFeature",
            "DocScanFeature",
            "OnThisDayFeature",
            "PhotoSearchFeature",
            "VisionFeature",
            "TranslateFeature",
            "DictionaryFeature",
            "LeaveFeature",
            "PlacesFeature",
            "PhoneHealthFeature",
            "IrRemoteFeature",
            "DeviceEarlyFeature",
            "KaraokeFeature",
            "MusicScreenFeature",
            "PlaylistFeature",
            "PhoneFeature",
            "MusicFeature", // batch 14
            "MediaControlFeature",
            "KnowledgeFeature",
            "RecallFeature",
            "ContactInfoFeature",
            "BriefingFeature",
            "HealthFeature",
            "DeviceFeature",
            "TamilWisdomFeature",
            "GamesFeature",
            "PronunciationFeature",
            "TalkLevelFeature",
            "TtsVoicesFeature",
            "MediaPlayFeature"
    };

    @Test
    public void sameOrderAndSizeAsBefore() {
        List<Feature> all = FeatureRegistry.all();
        assertEquals("size", ORDER.length, all.size());
        assertEquals("size()", ORDER.length, FeatureRegistry.size());
        for (int i = 0; i < ORDER.length; i++) {
            assertEquals("slot " + i, ORDER[i], all.get(i).getClass().getSimpleName());
        }
    }

    @Test
    public void buildsOnFirstUseAndKeepsTheObject() {
        // package-private fresh list: the shared one may already be built by other tests in this JVM
        List<Feature> fresh = com.example.voiceassistant.features.perf.LazyProbe.fresh();
        assertEquals(0, com.example.voiceassistant.features.perf.LazyProbe.built(fresh));
        Feature a = fresh.get(3);
        assertEquals(1, com.example.voiceassistant.features.perf.LazyProbe.built(fresh));
        assertSame(a, fresh.get(3));
        assertEquals(1, com.example.voiceassistant.features.perf.LazyProbe.built(fresh));
        fresh.get(0);
        assertEquals(2, com.example.voiceassistant.features.perf.LazyProbe.built(fresh));
    }

    @Test
    public void earlyPassStopsAtTheFirstMatchWithoutBuildingTheRest() {
        List<Feature> fresh = LazyProbe.fresh();
        int walked = 0;
        for (Feature f : fresh) {
            walked++;
            if (f.matches("tell me a story about space")) break;
        }
        assertTrue("walked " + walked, LazyProbe.built(fresh) == walked);
    }

    @Test
    public void everyFeatureConstructsWithoutAndroid() {
        // the constructors must stay cheap: building all of them on a bare JVM (no Context) must not throw
        for (Feature f : FeatureRegistry.all()) assertTrue(f.id() != null && !f.id().isEmpty());
    }
}
