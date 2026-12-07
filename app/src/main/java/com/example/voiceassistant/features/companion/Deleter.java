package com.example.voiceassistant.features.companion;

import android.content.Context;

import java.util.List;

/**
 * WhatsApp deletion, behind a seam so this package compiles and tests on its own. The real one is
 * {@code features.companion.wadelete.WaDelete} (bound in {@link Wiring}). Callbacks come on the main thread; never throws.
 */
public interface Deleter {
    interface Done {
        void done(int deleted, List<String> failed, String spokenSummary);
    }

    /** Whole chats by exact title ("Delete chat", not "Delete for everyone"). At most 20. */
    void deleteChats(Context ctx, List<String> chatTitles, boolean business, Done done);

    /** Messages of one chat by their text ("Delete for me" only). At most 20. */
    void deleteMessages(Context ctx, String chatTitle, List<String> messageTexts, boolean business, Done done);
}
