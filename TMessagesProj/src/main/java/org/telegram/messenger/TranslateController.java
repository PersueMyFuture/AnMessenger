package org.telegram.messenger;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.res.Resources;
import android.icu.text.Collator;
import android.text.TextUtils;
import android.util.LongSparseArray;
import android.util.Pair;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;

import androidx.annotation.Nullable;

//import com.google.mlkit.common.model.RemoteModelManager;
//import com.google.mlkit.common.sdkinternal.MlKitContext;
//import com.google.mlkit.common.sdkinternal.SharedPrefManager;
//import com.google.mlkit.nl.translate.TranslateLanguage;
//import com.google.mlkit.nl.translate.TranslateRemoteModel;
//import com.google.mlkit.nl.translate.Translation;
//import com.google.mlkit.nl.translate.Translator;
//import com.google.mlkit.nl.translate.TranslatorOptions;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.TranslateAlert2;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PremiumPreviewFragment;
import org.telegram.ui.RestrictedLanguagesSelectActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public class TranslateController extends BaseController {

    public static final String UNKNOWN_LANGUAGE = "und";

    private static final int REQUIRED_TOTAL_MESSAGES_CHECKED = 6;
    private static final int REQUIRED_TOTAL_MESSAGES_CHECKED_AUTOTRANSLATE = 2;
    private static final float REQUIRED_PERCENTAGE_MESSAGES_TRANSLATABLE = .60F;
    private static final float REQUIRED_MIN_MESSAGES_TRANSLATABLE_AUTOTRANSLATE = 2;
    private static final float REQUIRED_MIN_PERCENTAGE_MESSAGES_UNKNOWN = .65F;
    private static final float REQUIRED_MIN_PERCENTAGE_MESSAGES_UNKNOWN_AUTOTRANSLATE = .80F;

    private static final int MAX_SYMBOLS_PER_REQUEST = 25000;
    private static final int MAX_MESSAGES_PER_REQUEST = 20;
    private static final int GROUPING_TRANSLATIONS_TIMEOUT = 80;

    private final LongSparseArray<Boolean> translatingDialogs = new LongSparseArray<>();
    private final Set<Long> translatableDialogs = new HashSet<>();
    private final HashMap<Long, TranslatableDecision> translatableDialogMessages = new HashMap<>();
    private final HashMap<Long, String> translateDialogLanguage = new HashMap<>();
    private final HashMap<Long, String> detectedDialogLanguage = new HashMap<>();
    private final HashMap<Long, HashMap<Integer, MessageObject>> keptReplyMessageObjects = new HashMap<>();
    private final Set<Long> hideTranslateDialogs = new HashSet<>();

    static class TranslatableDecision {
        Set<Integer> certainlyTranslatable = new HashSet<>();
        Set<Integer> unknown = new HashSet<>();
        Set<Integer> certainlyNotTranslatable = new HashSet<>();
    }

    private MessagesController messagesController;

    public TranslateController(MessagesController messagesController) {
        super(messagesController.currentAccount);
        this.messagesController = messagesController;

        AndroidUtilities.runOnUIThread(this::loadTranslatingDialogsCached, 150);
    }

    public boolean isFeatureAvailable() {
        return isChatTranslateEnabled() && UserConfig.getInstance(currentAccount).isPremium();
    }

    public boolean isFeatureAvailable(long dialogId) {
        if (!isChatTranslateEnabled()) {
            return false;
        }
        return hasDialogAccess(dialogId);
    }

    /**
     * Whether this user may translate the whole chat: with Premium, in a channel with autotranslation, or in one opened
     * from News translated (feed_translations_neighbors_nopremium).
     */
    public boolean hasDialogAccess(long dialogId) {
        if (getUserConfig().isPremium()) return true;
        final TLGen_Chat chat = getMessagesController().getChat(-dialogId);
        if (chat != null && chat.autotranslation) return true;
        return newsDialogs.contains(dialogId) && getMessagesController().newsNeighborsTranslationAllowed();
    }

    private Boolean chatTranslateEnabled;
    private Boolean contextTranslateEnabled;

    public boolean isChatTranslateEnabled() {
        if (!getMessagesController().isTranslationsAutoEnabled()) {
            return false;
        }
        if (chatTranslateEnabled == null) {
            chatTranslateEnabled = messagesController.getMainSettings().getBoolean("translate_chat_button", true);
        }
        return chatTranslateEnabled;
    }

    public boolean isContextTranslateEnabled() {
        if (!getMessagesController().isTranslationsManualEnabled()) {
            return false;
        }
        if (contextTranslateEnabled == null) {
            contextTranslateEnabled = messagesController.getMainSettings().getBoolean("translate_button", MessagesController.getGlobalMainSettings().getBoolean("translate_button", false));
        }
        return contextTranslateEnabled;
    }

    public void setContextTranslateEnabled(boolean enable) {
        messagesController.getMainSettings().edit().putBoolean("translate_button", contextTranslateEnabled = enable).apply();
    }

    public void setChatTranslateEnabled(boolean enable) {
        messagesController.getMainSettings().edit().putBoolean("translate_chat_button", chatTranslateEnabled = enable).apply();
    }

    public static boolean isSummarizable(MessageObject messageObject) {
        return (
            messageObject != null &&
            messageObject.messageOwner != null &&
            messageObject.messageOwner.summary_from_language != null &&
            !messageObject.isOutOwner() &&
            !messageObject.isRestrictedMessage &&
            !messageObject.isSponsored() &&
            (
                messageObject.type == MessageObject.TYPE_TEXT ||
                messageObject.type == MessageObject.TYPE_VIDEO ||
                messageObject.type == MessageObject.TYPE_PHOTO ||
//                messageObject.type == MessageObject.TYPE_VOICE ||
//                messageObject.type == MessageObject.TYPE_ROUND_VIDEO ||
                messageObject.type == MessageObject.TYPE_FILE ||
                messageObject.type == MessageObject.TYPE_MUSIC ||
                messageObject.type == MessageObject.TYPE_POLL
            ) && (
                !TextUtils.isEmpty(messageObject.messageOwner.message) &&
                messageObject.messageOwner.message.length() > 100
            )
        );
    }

    public static boolean isTranslatable(MessageObject messageObject) {
        return (
            messageObject != null &&
            messageObject.messageOwner != null &&
            !messageObject.isOutOwner() &&
            !messageObject.isRestrictedMessage &&
            !messageObject.isSponsored() &&
            !(MessageObject.getMedia(messageObject) instanceof TLRPC.TL_messageMediaWidget) &&
            (
                messageObject.type == MessageObject.TYPE_TEXT ||
                messageObject.type == MessageObject.TYPE_VIDEO ||
                messageObject.type == MessageObject.TYPE_PHOTO ||
                messageObject.type == MessageObject.TYPE_VOICE ||
                messageObject.type == MessageObject.TYPE_ROUND_VIDEO ||
                messageObject.type == MessageObject.TYPE_FILE ||
                messageObject.type == MessageObject.TYPE_MUSIC ||
                messageObject.type == MessageObject.TYPE_POLL ||
                messageObject.type == MessageObject.TYPE_ARTICLE
            ) && (
                !TextUtils.isEmpty(messageObject.messageOwner.message) ||
                MessageObject.getMedia(messageObject) instanceof TLRPC.TL_messageMediaPoll ||
                messageObject.messageOwner.rich_message != null ||
                (
                    messageObject.messageOwner.voiceTranscriptionOpen &&
                    !TextUtils.isEmpty(messageObject.messageOwner.voiceTranscription) &&
                    messageObject.messageOwner.voiceTranscriptionFinal
                )
            )
        );
    }

    public boolean isDialogTranslatable(long dialogId) {
        return (
            translatableDialogs.contains(dialogId) &&
            isFeatureAvailable(dialogId) &&
            !DialogObject.isEncryptedDialog(dialogId) &&
            getUserConfig().getClientUserId() != dialogId
            /* DialogObject.isChatDialog(dialogId) &&*/
        );
    }

    public boolean isTranslateDialogHidden(long dialogId) {
        if (hideTranslateDialogs.contains(dialogId)) {
            return true;
        }
        TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
        if (chatFull != null) {
            return chatFull.translations_disabled;
        }
        TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
        if (userFull != null) {
            return userFull.translations_disabled;
        }
        return false;
    }

    private boolean isChatAutoTranslated(long dialogId) {
        if (!isDialogTranslatable(dialogId)) {
            return false;
        }
        final TLGen_Chat chat = getMessagesController().getChat(-dialogId);
        return chat != null && chat.autotranslation;
    }

    public boolean isTranslatingDialog(long dialogId) {
        return isFeatureAvailable(dialogId) && translatingDialogs.get(dialogId, isChatAutoTranslated(dialogId));
    }

    public void toggleTranslatingDialog(long dialogId) {
        toggleTranslatingDialog(dialogId, !isTranslatingDialog(dialogId));
    }

    public boolean toggleTranslatingDialog(long dialogId, boolean value) {
        boolean currentValue = isTranslatingDialog(dialogId), notified = false;
        if (value && !currentValue) {
            translatingDialogs.put(dialogId, true);
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, true);
            notified = true;
        } else if (!value && currentValue) {
            translatingDialogs.put((Long) dialogId, false);
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, false);
            cancelTranslations(dialogId);
            notified = true;
        }
        saveTranslatingDialogsCache();
        return notified;
    }

    // MARK: [NEWS-TRANSLATE] a post opened from News translated

    private static class NewsTranslation {
        int editDate;
        String from, to;
        TLRPC.TL_textWithEntities text;
    }

    /** News's translations of the posts opened from it, by dialog and message: their chat shows them without asking again */
    private final java.util.LinkedHashMap<String, NewsTranslation> newsTranslations = new java.util.LinkedHashMap<String, NewsTranslation>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, NewsTranslation> eldest) {
            return size() > 100;
        }
    };

    /** Channels opened from News translated, this session: translated without Premium too, their requests marked as News's. Any thread. */
    private final Set<Long> newsDialogs = java.util.Collections.synchronizedSet(new HashSet<>());
    /** the ref of messages.translateText and translateRichMessage for these channels, for statistics only */
    private static final String NEWS_REF = "news";

    /**
     * A post News shows translated (from → to) is opened, or previewed, in its chat: its translation is kept for the
     * chat's copies of the message, and a channel with no translation choice of its own (never turned on or off, never
     * hidden) is translated, as long as Translate Entire Chats is on and the language isn't on Do Not Translate. Premium's, or
     * feed_translations_neighbors_nopremium's (then for this session: hasDialogAccess).
     */
    public void openedNewsTranslation(MessageObject post, String from, String to) {
        android.util.Log.d("NEWSTR", "opened " + (post == null ? null : post.getDialogId() + "_" + post.getId()) + " " + from + ">" + to + " text=" + (post != null && post.messageOwner.translatedText != null) + " tlang=" + (post == null ? null : post.messageOwner.translatedToLanguage) + " edit=" + (post == null ? 0 : post.messageOwner.edit_date));
        if (post == null || post.messageOwner == null || TextUtils.isEmpty(from) || TextUtils.isEmpty(to) || from.equals(to)) return;
        final TLRPC.Message m = post.messageOwner;
        if (m.translatedText == null || TextUtils.isEmpty(m.translatedText.text) || !to.equals(m.translatedToLanguage)) return;
        final long dialogId = post.getDialogId();
        final NewsTranslation t = new NewsTranslation();
        t.editDate = m.edit_date;
        t.from = from;
        t.to = to;
        t.text = m.translatedText;
        synchronized (newsTranslations) {
            newsTranslations.put(dialogId + "_" + m.id, t);
        }
        android.util.Log.d("NEWSTR", "premium=" + getUserConfig().isPremium() + " chatTr=" + isChatTranslateEnabled() + " avail=" + isFeatureAvailable(dialogId) + " hasSetting=" + translatingDialogs.indexOfKey(dialogId) + " hidden=" + isTranslateDialogHidden(dialogId) + " restricted=" + isLanguageRestricted(from) + " chatTo=" + getDialogTranslateTo(dialogId));
        if (!getMessagesController().newsNeighborsTranslationAllowed() || !isChatTranslateEnabled()) return;
        if (isTranslateDialogHidden(dialogId) || isLanguageRestricted(from)) return;
        final boolean wasTranslating = isTranslatingDialog(dialogId);
        newsDialogs.add(dialogId);
        if (translatingDialogs.indexOfKey(dialogId) >= 0) {
            // the channel's own choice stays; without Premium it may only now have come into effect
            if (!wasTranslating && isTranslatingDialog(dialogId)) {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, true);
            }
            return;
        }
        synchronized (this) {
            translatableDialogs.add(dialogId);
            detectedDialogLanguage.put(dialogId, from);
            // the chat goes on in the language News translated it into
            if (!to.equals(getDialogTranslateTo(dialogId))) translateDialogLanguage.put(dialogId, to);
            translatingDialogs.put(dialogId, true);
        }
        saveTranslatingDialogsCache();
        // the chat's list preview, if it is this post
        ArrayList<MessageObject> dialogMessages = messagesController.dialogMessage.get(dialogId);
        if (dialogMessages != null) {
            for (MessageObject dialogMessage : dialogMessages) {
                if (dialogMessage != null && applyNewsTranslation(dialogMessage.messageOwner) && dialogMessage.updateTranslation()) {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
                }
            }
        }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, true);
    }

    /**
     * A copy of a post opened from News translated (not edited since) takes News's translation when its chat is
     * translated into the same language, kept with the message; whether it took it. Any thread.
     */
    public boolean applyNewsTranslation(TLRPC.Message m) {
        if (m == null || m.id <= 0) return false;
        final NewsTranslation t;
        synchronized (newsTranslations) {
            if (newsTranslations.isEmpty()) return false;
            t = newsTranslations.get(MessageObject.getDialogId(m) + "_" + m.id);
        }
        android.util.Log.d("NEWSTR", "apply " + MessageObject.getDialogId(m) + "_" + m.id + " found=" + (t != null) + " edit=" + m.edit_date + "/" + (t == null ? 0 : t.editDate) + " has=" + (m.translatedText != null) + " tlang=" + m.translatedToLanguage + " chatTo=" + getDialogTranslateTo(MessageObject.getDialogId(m)) + " translating=" + isTranslatingDialog(MessageObject.getDialogId(m)));
        if (t == null || t.editDate != m.edit_date) return false;
        if (m.translatedText != null && t.to.equals(m.translatedToLanguage)) return false;
        // only into the language the chat is translated into
        if (!t.to.equals(getDialogTranslateTo(MessageObject.getDialogId(m)))) return false;
        m.translatedText = t.text;
        m.translatedToLanguage = t.to;
        m.translatedPoll = null;
        if (m.originalLanguage == null) m.originalLanguage = t.from;
        getMessagesStorage().updateMessageCustomParams(MessageObject.getDialogId(m), m);
        return true;
    }

    /** debug: the News translation kept for this message, if any */
    public TLRPC.TL_textWithEntities newsTranslationText(TLRPC.Message m) {
        synchronized (newsTranslations) {
            NewsTranslation t = newsTranslations.get(MessageObject.getDialogId(m) + "_" + m.id);
            return t == null ? null : t.text;
        }
    }

    private int hash(MessageObject messageObject) {
        if (messageObject == null) {
            return 0;
        }
        return Objects.hash(messageObject.getDialogId(), messageObject.getId());
    }

    public static String currentLanguage() {
        LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
        String lang = info != null ? info.pluralLangCode : null;
        if (lang != null) {
            String lower = lang.replace('_', '-').toLowerCase(Locale.US);
            if (lower.equals("zh") || lower.startsWith("zh-")) {
                if (lower.contains("hant") || lower.contains("tw") || lower.contains("hk") || lower.contains("mo")) {
                    return "zh-tw";
                }
                return "zh-cn";
            }
            lang = lang.split("_")[0];
        }
        return lang;
    }

    public String getDialogTranslateTo(long dialogId) {
        String lang = translateDialogLanguage.get(dialogId);
        if (lang == null) {
            lang = TranslateAlert2.getToLanguage();
            if (lang == null || lang.equals(getDialogDetectedLanguage(dialogId))) {
                lang = currentLanguage();
            }
        }
        if ("nb".equals(lang)) {
            lang = "no";
        }
        return lang;
    }

    public void setDialogTranslateTo(long dialogId, String language) {
        if (TextUtils.equals(getDialogTranslateTo(dialogId), language)) {
            return;
        }

        boolean wasTranslating = isTranslatingDialog(dialogId);

        if (wasTranslating) {
            AndroidUtilities.runOnUIThread(() -> {
                synchronized (TranslateController.this) {
                    translateDialogLanguage.put(dialogId, language);
                    translatingDialogs.put(dialogId, true);
                    saveTranslatingDialogsCache();
                }
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, true);
            }, 150);
        } else {
            synchronized (TranslateController.this) {
                translateDialogLanguage.put(dialogId, language);
            }
        }

        cancelTranslations(dialogId);
        synchronized (this) {
            translatingDialogs.put(dialogId, false);
        }
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, false);

        TranslateAlert2.setToLanguage(language);
    }

    public void updateDialogFull(long dialogId) {
        if (!isFeatureAvailable(dialogId) || !isDialogTranslatable(dialogId)) {
            return;
        }

        final boolean wasHidden = hideTranslateDialogs.contains(dialogId);

        boolean hidden = false;
        TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
        if (chatFull != null) {
            hidden = chatFull.translations_disabled;
        } else {
            TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
            if (userFull != null) {
                hidden = userFull.translations_disabled;
            }
        }

        synchronized (this) {
            if (hidden) {
                hideTranslateDialogs.add(dialogId);
                translatingDialogs.remove(dialogId);
            } else {
                hideTranslateDialogs.remove(dialogId);
            }
        }

        if (wasHidden != hidden) {
            saveTranslatingDialogsCache();
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, isTranslatingDialog(dialogId));
        }
    }

    public void setHideTranslateDialog(long dialogId, boolean hide) {
        setHideTranslateDialog(dialogId, hide, false);
    }

    public void setHideTranslateDialog(long dialogId, boolean hide, boolean doNotNotify) {
        TLMethod_messages_togglePeerTranslations req = new TLMethod_messages_togglePeerTranslations();
        req.peer = getMessagesController().getInputPeer(dialogId);
        req.disabled = hide;
        getConnectionsManager().sendRequest(req, null);

        TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
        if (chatFull != null) {
            chatFull.translations_disabled = hide;
            getMessagesStorage().updateChatInfo(chatFull, true);
        }
        TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
        if (userFull != null) {
            userFull.translations_disabled = hide;
            getMessagesStorage().updateUserInfo(userFull, true);
        }

        synchronized (this) {
            if (hide) {
                hideTranslateDialogs.add(dialogId);
                translatingDialogs.remove(dialogId);
            } else {
                hideTranslateDialogs.remove(dialogId);
            }
        }
        saveTranslatingDialogsCache();

        if (!doNotNotify) {
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, isTranslatingDialog(dialogId));
        }
    }

    private static final List<String> languagesOrder = Arrays.asList(
        "en", "ar", "zh-cn", "zh-tw", "fr", "de", "it", "ja", "ko", "pt", "ru", "es", "uk"
    );

    private static final List<String> allLanguages = Arrays.asList(
        "af", "sq", "am", "ar", "hy", "az", "eu", "be", "bn", "bs", "bg", "ca",
        "ceb", "zh-cn", "zh-tw", "co", "hr", "cs", "da", "nl", "en", "eo",
        "et", "fi", "fr", "fy", "gl", "ka", "de", "el", "gu", "ht", "ha", "haw",
        "he", "hi", "hmn", "hu", "is", "ig", "id", "ga", "it", "ja", "jv",
        "kn", "kk", "km", "rw", "ko", "ku", "ky", "lo", "la", "lv", "lt", "lb",
        "mk", "mg", "ms", "ml", "mt", "mi", "mr", "mn", "my", "ne", "no", "ny",
        "or", "ps", "fa", "pl", "pt", "pt-br", "pa", "ro", "ru", "sm", "gd", "sr", "st",
        "sn", "sd", "si", "sk", "sl", "so", "es", "su", "sw", "sv", "tl", "tg",
        "ta", "tt", "te", "th", "tr", "tk", "uk", "ur", "ug", "uz", "vi", "cy",
        "xh", "yi", "yo", "zu"
    );

    public static class Language {
        public String code;
        public String displayName;
        public String ownDisplayName;

        public String q;
    }

    public static ArrayList<Language> getLanguages() {
        ArrayList<Language> result = new ArrayList<>();
        for (int i = 0; i < allLanguages.size(); ++i) {
            Language language = new Language();
            language.code = allLanguages.get(i);
            if ("no".equals(language.code)) {
                language.code = "nb";
            }
            language.displayName = TranslateAlert2.capitalFirst(TranslateAlert2.languageName(language.code));
            language.ownDisplayName = TranslateAlert2.capitalFirst(TranslateAlert2.systemLanguageName(language.code, true));
            if ("zh-cn".equals(language.code)) {
                language.displayName = "Chinese (Simplified)";
                language.ownDisplayName = "简体中文";
            } else if ("zh-tw".equals(language.code)) {
                language.displayName = "Chinese (Traditional)";
                language.ownDisplayName = "繁體中文";
            }
            if (language.displayName == null) {
                continue;
            }
            language.q = (language.displayName + " " + (language.ownDisplayName == null ? "" : language.ownDisplayName)).toLowerCase();
            result.add(language);
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            Collator collator = Collator.getInstance(Locale.getDefault());
            Collections.sort(result, (lng1, lng2) -> collator.compare(lng1.displayName, lng2.displayName));
        } else {
            Collections.sort(result, Comparator.comparing(lng -> lng.displayName));
        }
        return result;
    }

    private static LinkedHashSet<String> suggestedLanguageCodes = null;
    public static void invalidateSuggestedLanguageCodes() {
        suggestedLanguageCodes = null;
    }
    public static void analyzeSuggestedLanguageCodes() {
        LinkedHashSet<String> langs = new LinkedHashSet<>();
        try {
            String plural = LocaleController.getInstance().getCurrentLocaleInfo().pluralLangCode;
            if (plural != null) {
                plural = plural.replace('_', '-').toLowerCase(Locale.US);
                if ("zh".equals(plural) || plural.startsWith("zh-hans") || plural.equals("zh-cn")) {
                    langs.add("zh-cn");
                } else if (plural.startsWith("zh-hant") || plural.equals("zh-tw")) {
                    langs.add("zh-tw");
                } else {
                    langs.add(plural);
                }
            }
        } catch (Exception e1) {
            FileLog.e(e1);
        }
        try {
            langs.add(Resources.getSystem().getConfiguration().locale.getLanguage());
        } catch (Exception e2) {
            FileLog.e(e2);
        }
        try {
            langs.addAll(RestrictedLanguagesSelectActivity.getRestrictedLanguages());
        } catch (Exception e3) {
            FileLog.e(e3);
        }
        try {
            InputMethodManager imm = (InputMethodManager) ApplicationLoader.applicationContext.getSystemService(Context.INPUT_METHOD_SERVICE);
            List<InputMethodInfo> ims = imm.getEnabledInputMethodList();
            for (InputMethodInfo method : ims) {
                List<InputMethodSubtype> submethods = imm.getEnabledInputMethodSubtypeList(method, true);
                for (InputMethodSubtype submethod : submethods) {
                    if ("keyboard".equals(submethod.getMode())) {
                        String currentLocale = submethod.getLocale();
                        if (currentLocale != null && currentLocale.contains("_")) {
                            currentLocale = currentLocale.split("_")[0];
                        }
                        if (TranslateAlert2.languageName(currentLocale) != null) {
                            langs.add(currentLocale);
                        }
                    }
                }
            }
        } catch (Exception e4) {
            FileLog.e(e4);
        }
        suggestedLanguageCodes = langs;
    }

    public static ArrayList<Language> getSuggestedLanguages(String except) {
        ArrayList<Language> result = new ArrayList<>();
        if (suggestedLanguageCodes == null) {
            analyzeSuggestedLanguageCodes();
            if (suggestedLanguageCodes == null) {
                return result;
            }
        }
        Iterator<String> i = suggestedLanguageCodes.iterator();
        while (i.hasNext()) {
            final String code = i.next();
            if (TextUtils.equals(code, except) || "no".equals(except) && "nb".equals(code) || "nb".equals(except) && "no".equals(code)) {
                continue;
            }
            Language language = new Language();
            language.code = code;
            if ("no".equals(language.code)) {
                language.code = "nb";
            }
            language.displayName = TranslateAlert2.capitalFirst(TranslateAlert2.languageName(language.code));
            language.ownDisplayName = TranslateAlert2.capitalFirst(TranslateAlert2.systemLanguageName(language.code, true));
            if (language.displayName == null) {
                continue;
            }
            language.q = (language.displayName + " " + language.ownDisplayName).toLowerCase();
            result.add(language);
        }
        return result;
    }

    public static ArrayList<LocaleController.LocaleInfo> getLocales() {
        HashMap<String, LocaleController.LocaleInfo> languages = LocaleController.getInstance().languagesDict;
        ArrayList<LocaleController.LocaleInfo> locales = new ArrayList<>(languages.values());
        for (int i = 0; i < locales.size(); ++i) {
            LocaleController.LocaleInfo locale = locales.get(i);
            if (locale == null || locale.shortName != null && locale.shortName.endsWith("_raw") || !"remote".equals(locale.pathToFile)) {
                locales.remove(i);
                i--;
            }
        }

        final LocaleController.LocaleInfo currentLocale = LocaleController.getInstance().getCurrentLocaleInfo();
        Comparator<LocaleController.LocaleInfo> comparator = (o, o2) -> {
            if (o == currentLocale) {
                return -1;
            } else if (o2 == currentLocale) {
                return 1;
            }
            final int index1 = languagesOrder.indexOf(o.pluralLangCode);
            final int index2 = languagesOrder.indexOf(o2.pluralLangCode);
            if (index1 >= 0 && index2 >= 0) {
                return index1 - index2;
            } else if (index1 >= 0) {
                return -1;
            } else if (index2 >= 0) {
                return 1;
            }
            if (o.serverIndex == o2.serverIndex) {
                return o.name.compareTo(o2.name);
            }
            if (o.serverIndex > o2.serverIndex) {
                return 1;
            } else if (o.serverIndex < o2.serverIndex) {
                return -1;
            }
            return 0;
        };
        Collections.sort(locales, comparator);

        return locales;
    }

    public void checkRestrictedLanguagesUpdate() {
        synchronized (this) {
            translatableDialogMessages.clear();

            ArrayList<Long> toNotify = new ArrayList<>();
            for (long dialogId : translatableDialogs) {
                String language = detectedDialogLanguage.get(dialogId);
                if (language != null && isLanguageRestricted(language)) {
                    cancelTranslations(dialogId);
                    translatingDialogs.remove(dialogId);
                    toNotify.add(dialogId);
                }
            }
            translatableDialogs.clear();
            saveTranslatingDialogsCache();

            for (long dialogId : toNotify) {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogTranslate, dialogId, false);
            }
        }
    }

    @Nullable
    public String getDialogDetectedLanguage(long dialogId) {
        return detectedDialogLanguage.get(dialogId);
    }

    public void checkTranslation(MessageObject messageObject, boolean onScreen) {
        checkTranslation(messageObject, onScreen, false);
    }

    private void checkTranslation(MessageObject messageObject, boolean onScreen, boolean keepReply) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }

        final long dialogId = messageObject.getDialogId();

        if (onScreen && messageObject.messageOwner.summarizedOpen && messageObject.messageOwner.summaryText == null && !isTranslatingDialog(messageObject.getDialogId())) {
            final MessageObject finalMessageObject = messageObject;
            pushToSummarize(finalMessageObject, null, (text) -> {
                finalMessageObject.messageOwner.summaryText = text;
                if (text == null) {
                    finalMessageObject.messageOwner.summarizedOpen = false;
                }

                getMessagesStorage().updateMessageCustomParams(dialogId, finalMessageObject.messageOwner);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject, true);
            });
        }

        if (!isFeatureAvailable(dialogId)) {
            return;
        }

        if (!keepReply && messageObject.replyMessageObject != null) {
            checkTranslation(messageObject.replyMessageObject, onScreen, true);
        }

        if (!isTranslatable(messageObject)) {
            return;
        }

        if (!isTranslatingDialog(dialogId)) {
            checkLanguage(messageObject);
            return;
        }

        if (isTranslateDialogHidden(dialogId)) {
            return;
        }

        final String language = getDialogTranslateTo(dialogId);
        MessageObject potentialReplyMessageObject;
        if (!keepReply && messageObject.type != MessageObject.TYPE_ARTICLE && (
                (messageObject.messageOwner.voiceTranscriptionOpen && messageObject.messageOwner.voiceTranscriptionFinal ? messageObject.messageOwner.translatedVoiceTranscription : messageObject.messageOwner.translatedText) == null && messageObject.messageOwner.translatedPoll == null ||
                messageObject.messageOwner.translatedPoll != null && !PollText.isFullyTranslated(messageObject, messageObject.messageOwner.translatedPoll) ||
                !language.equals(messageObject.messageOwner.translatedToLanguage)
            ) &&
            (potentialReplyMessageObject = findReplyMessageObject(dialogId, messageObject.getId())) != null
        ) {
            messageObject.messageOwner.translatedToLanguage = potentialReplyMessageObject.messageOwner.translatedToLanguage;
            messageObject.messageOwner.translatedText = potentialReplyMessageObject.messageOwner.translatedText;
            messageObject.messageOwner.translatedPoll = potentialReplyMessageObject.messageOwner.translatedPoll;
            messageObject = potentialReplyMessageObject;
        }

        if (onScreen && isTranslatingDialog(dialogId)) {
            final MessageObject finalMessageObject = messageObject;
            if (finalMessageObject.type == MessageObject.TYPE_ARTICLE) {
                if (finalMessageObject.messageOwner.translatedRichMessage == null || !language.equals(finalMessageObject.messageOwner.translatedToLanguage)) {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslating, finalMessageObject);
                    pushRichMessageToTranslate(finalMessageObject, language, (id, rich, lang) -> {
                        if (finalMessageObject.getId() != id) {
                            FileLog.e("wtf, asked to translate " + finalMessageObject.getId() + " rich message but got " + id + "!");
                        }
                        finalMessageObject.messageOwner.translatedToLanguage = lang;
                        finalMessageObject.messageOwner.translatedText = null;
                        finalMessageObject.messageOwner.translatedVoiceTranscription = null;
                        finalMessageObject.messageOwner.translatedPoll = null;
                        finalMessageObject.messageOwner.translatedRichMessage = rich;
                        if (keepReply) {
                            keepReplyMessage(finalMessageObject);
                        }

                        getMessagesStorage().updateMessageCustomParams(dialogId, finalMessageObject.messageOwner);
                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject);

                        ArrayList<MessageObject> dialogMessages = messagesController.dialogMessage.get(dialogId);
                        if (dialogMessages != null) {
                            for (int i = 0; i < dialogMessages.size(); ++i) {
                                MessageObject dialogMessage = dialogMessages.get(i);
                                if (dialogMessage != null && dialogMessage.getId() == finalMessageObject.getId()) {
                                    dialogMessage.messageOwner.translatedToLanguage = lang;
                                    dialogMessage.messageOwner.translatedRichMessage = rich;
                                    if (dialogMessage.updateTranslation()) {
                                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
                                    }
                                    break;
                                }
                            }
                        }
                    });
                }
            } else if (finalMessageObject.messageOwner.summarizedOpen) {
                if (finalMessageObject.messageOwner.translatedSummaryText == null || !language.equals(finalMessageObject.messageOwner.translatedSummaryLanguage)) {
                    pushToSummarize(finalMessageObject, language, text -> {
                        finalMessageObject.messageOwner.translatedSummaryLanguage = text != null ? language : null;
                        finalMessageObject.messageOwner.translatedSummaryText = text;
                        if (text == null) {
                            finalMessageObject.messageOwner.summarizedOpen = false;
                        }

                        getMessagesStorage().updateMessageCustomParams(dialogId, finalMessageObject.messageOwner);
                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject, true);
                    });
                }
            } else if (
                (finalMessageObject.messageOwner.voiceTranscriptionOpen && finalMessageObject.messageOwner.voiceTranscriptionFinal ? finalMessageObject.messageOwner.translatedVoiceTranscription : finalMessageObject.messageOwner.translatedText) == null &&
                finalMessageObject.messageOwner.translatedPoll == null ||
                finalMessageObject.messageOwner.translatedPoll != null && !PollText.isFullyTranslated(finalMessageObject, finalMessageObject.messageOwner.translatedPoll) ||
                !language.equals(finalMessageObject.messageOwner.translatedToLanguage)
            ) {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslating, finalMessageObject);
                if (MessageObject.getMedia(finalMessageObject) instanceof TLRPC.TL_messageMediaPoll) {
                    pushPollToTranslate(finalMessageObject, language, (id, poll, lang) -> {
                        if (finalMessageObject.getId() != id) {
                            FileLog.e("wtf, asked to translate " + finalMessageObject.getId() + " poll but got " + id + "!");
                        }
                        finalMessageObject.messageOwner.translatedToLanguage = lang;
                        finalMessageObject.messageOwner.translatedText = null;
                        finalMessageObject.messageOwner.translatedVoiceTranscription = null;
                        finalMessageObject.messageOwner.translatedPoll = poll;
                        if (keepReply) {
                            keepReplyMessage(finalMessageObject);
                        }

                        getMessagesStorage().updateMessageCustomParams(dialogId, finalMessageObject.messageOwner);
                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject);

                        ArrayList<MessageObject> dialogMessages = messagesController.dialogMessage.get(dialogId);
                        if (dialogMessages != null) {
                            for (int i = 0; i < dialogMessages.size(); ++i) {
                                MessageObject dialogMessage = dialogMessages.get(i);
                                if (dialogMessage != null && dialogMessage.getId() == finalMessageObject.getId()) {
                                    dialogMessage.messageOwner.translatedToLanguage = lang;
                                    dialogMessage.messageOwner.translatedText = null;
                                    dialogMessage.messageOwner.translatedVoiceTranscription = null;
                                    dialogMessage.messageOwner.translatedPoll = poll;
                                    if (dialogMessage.updateTranslation()) {
                                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
                                    }
                                    break;
                                }
                            }
                        }
                    });
                } else if (!(finalMessageObject.messageOwner.voiceTranscriptionOpen && finalMessageObject.messageOwner.voiceTranscriptionFinal) && applyNewsTranslation(finalMessageObject.messageOwner)) {
                    // [NEWS-TRANSLATE] News has this post translated already
                    if (keepReply) {
                        keepReplyMessage(finalMessageObject);
                    }
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject);
                } else {
                    pushToTranslate(finalMessageObject, language, (isTranscription, id, text, lang) -> {
                        if (finalMessageObject.getId() != id) {
                            FileLog.e("wtf, asked to translate " + finalMessageObject.getId() + " but got " + id + "!");
                        }
                        finalMessageObject.messageOwner.translatedToLanguage = lang;
                        if (isTranscription) {
                            finalMessageObject.messageOwner.translatedVoiceTranscription = text;
                        } else {
                            finalMessageObject.messageOwner.translatedText = text;
                        }
                        finalMessageObject.messageOwner.translatedPoll = null;
                        if (!isTranscription) applyTranslatedButtons(finalMessageObject, lang);
                        if (keepReply) {
                            keepReplyMessage(finalMessageObject);
                        }

                        getMessagesStorage().updateMessageCustomParams(dialogId, finalMessageObject.messageOwner);
                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, finalMessageObject);

                        ArrayList<MessageObject> dialogMessages = messagesController.dialogMessage.get(dialogId);
                        if (dialogMessages != null) {
                            for (int i = 0; i < dialogMessages.size(); ++i) {
                                MessageObject dialogMessage = dialogMessages.get(i);
                                if (dialogMessage != null && dialogMessage.getId() == finalMessageObject.getId()) {
                                    dialogMessage.messageOwner.translatedToLanguage = lang;
                                    if (isTranscription) {
                                        dialogMessage.messageOwner.translatedVoiceTranscription = text;
                                    } else {
                                        dialogMessage.messageOwner.translatedText = text;
                                    }
                                    dialogMessage.messageOwner.translatedPoll = null;
                                    if (dialogMessage.updateTranslation()) {
                                        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
                                    }
                                    break;
                                }
                            }
                        }
                    });
                }
            } else if (keepReply) {
                keepReplyMessage(messageObject);
            }
        }
    }

    private final java.util.HashMap<String, java.util.ArrayList<String>> originalButtonTexts = new java.util.HashMap<>();
    private final java.util.HashSet<String> loadingButtonTranslations = new java.util.HashSet<>();

    public void applyTranslatedButtons(MessageObject messageObject, String language) {
        if (messageObject == null || messageObject.messageOwner == null || TextUtils.isEmpty(language)) return;
        final TLRPC.Message owner = messageObject.messageOwner;
        if (!(owner.reply_markup instanceof TLRPC.TL_replyInlineMarkup)) return;
        final String key = messageObject.getDialogId() + "_" + messageObject.getId();
        synchronized (this) {
            if (originalButtonTexts.containsKey(key) || loadingButtonTranslations.contains(key)) return;
        }
        TLRPC.TL_replyInlineMarkup markup = (TLRPC.TL_replyInlineMarkup) owner.reply_markup;
        if (markup.rows == null) return;
        final ArrayList<TLRPC.TL_textWithEntities> texts = new ArrayList<>();
        final ArrayList<TL_keyboard.KeyboardInlineButton> buttons = new ArrayList<>();
        final java.util.ArrayList<String> originals = new java.util.ArrayList<>();
        for (TL_keyboard.KeyboardInlineButtonRow row : markup.rows) {
            if (row == null || row.buttons == null) continue;
            for (TL_keyboard.KeyboardInlineButton btn : row.buttons) {
                if (btn == null || TextUtils.isEmpty(btn.text)) continue;
                TLRPC.TL_textWithEntities te = new TLRPC.TL_textWithEntities();
                te.text = btn.text;
                texts.add(te);
                buttons.add(btn);
                originals.add(btn.text);
            }
        }
        if (texts.isEmpty()) return;
        synchronized (this) {
            originalButtonTexts.put(key, originals);
            loadingButtonTranslations.add(key);
        }
        final TLRPC.TL_messages_translateText req = new TLRPC.TL_messages_translateText();
        req.flags |= 2;
        req.text = texts;
        req.to_lang = normalizeLanguage(language);
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> {
            final java.util.ArrayList<String> translated = new java.util.ArrayList<>();
            if (res instanceof TLRPC.TL_messages_translateResult) {
                TLRPC.TL_messages_translateResult result = (TLRPC.TL_messages_translateResult) res;
                if (result.result != null) {
                    for (int i = 0; i < result.result.size(); i++) {
                        TLRPC.TL_textWithEntities te = result.result.get(i);
                        translated.add(te != null && te.text != null ? te.text : "");
                    }
                }
            }
            synchronized (TranslateController.this) {
                loadingButtonTranslations.remove(key);
                if (translated.isEmpty()) {
                    originalButtonTexts.remove(key);
                    return;
                }
            }
            AndroidUtilities.runOnUIThread(() -> {
                for (int i = 0; i < buttons.size() && i < translated.size(); i++) {
                    if (!TextUtils.isEmpty(translated.get(i))) buttons.get(i).text = translated.get(i);
                }
                messageObject.measureInlineBotButtons();
                messageObject.updateTranslation();
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
            });
        });
    }

    private void restoreButtons(final TLRPC.Message owner) {
        if (owner == null || !(owner.reply_markup instanceof TLRPC.TL_replyInlineMarkup)) return;
        final String key = MessageObject.getDialogId(owner) + "_" + owner.id;
        java.util.ArrayList<String> originals;
        synchronized (this) {
            originals = originalButtonTexts.remove(key);
        }
        if (originals == null) return;
        TLRPC.TL_replyInlineMarkup markup = (TLRPC.TL_replyInlineMarkup) owner.reply_markup;
        int idx = 0;
        if (markup.rows != null) {
            for (TL_keyboard.KeyboardInlineButtonRow row : markup.rows) {
                if (row == null || row.buttons == null) continue;
                for (TL_keyboard.KeyboardInlineButton btn : row.buttons) {
                    if (btn == null || TextUtils.isEmpty(btn.text)) continue;
                    if (idx < originals.size()) btn.text = originals.get(idx);
                    idx++;
                }
            }
        }
    }

    public void invalidateTranslation(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }
        final long dialogId = messageObject.getDialogId();
        if (!isFeatureAvailable(dialogId)) {
            return;
        }
        restoreButtons(messageObject.messageOwner);
        messageObject.measureInlineBotButtons();
        messageObject.messageOwner.translatedToLanguage = null;
        messageObject.messageOwner.translatedText = null;
        messageObject.messageOwner.translatedVoiceTranscription = null;
        messageObject.messageOwner.translatedPoll = null;
        messageObject.messageOwner.summaryText = null;
        messageObject.messageOwner.translatedSummaryText = null;
        messageObject.messageOwner.translatedSummaryLanguage = null;
        getMessagesStorage().updateMessageCustomParams(dialogId, messageObject.messageOwner);
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.messageTranslated, messageObject, false, isTranslatingDialog(dialogId));
        });
    }

    public void checkDialogMessage(long dialogId) {
        if (isFeatureAvailable(dialogId)) {
            checkDialogMessageSure(dialogId);
        }
    }

    public void checkDialogMessageSure(long dialogId) {
        if (!translatingDialogs.get(dialogId, isChatAutoTranslated(dialogId))) {
            return;
        }
        getMessagesStorage().getStorageQueue().postRunnable(() -> {
            final ArrayList<MessageObject> dialogMessages = messagesController.dialogMessage.get(dialogId);
            if (dialogMessages == null) {
                return;
            }
            ArrayList<TLRPC.Message> customProps = new ArrayList<>();
            for (int i = 0; i < dialogMessages.size(); ++i) {
                MessageObject dialogMessage = dialogMessages.get(i);
                if (dialogMessage == null || dialogMessage.messageOwner == null) {
                    customProps.add(null);
                    continue;
                }
                customProps.add(getMessagesStorage().getMessageWithCustomParamsOnlyInternal(dialogMessage.getId(), dialogMessage.getDialogId()));
            }
            AndroidUtilities.runOnUIThread(() -> {
                boolean updated = false;
                for (int i = 0; i < Math.min(customProps.size(), dialogMessages.size()); ++i) {
                    MessageObject dialogMessage = dialogMessages.get(i);
                    TLRPC.Message props = customProps.get(i);
                    if (dialogMessage == null || dialogMessage.messageOwner == null || props == null) {
                        continue;
                    }
                    dialogMessage.messageOwner.translatedText = props.translatedText;
                    dialogMessage.messageOwner.translatedPoll = props.translatedPoll;
                    dialogMessage.messageOwner.translatedToLanguage = props.translatedToLanguage;
                    if (dialogMessage.updateTranslation(false)) {
                        updated = true;
                    }
                }
                if (updated) {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.updateInterfaces, 0);
                }
            });
        });
    }


    public void cleanup() {
        cancelAllTranslations();
        resetTranslatingDialogsCache();

        translatingDialogs.clear();
        translatableDialogs.clear();
        translatableDialogMessages.clear();
        translateDialogLanguage.clear();
        detectedDialogLanguage.clear();
        keptReplyMessageObjects.clear();
        hideTranslateDialogs.clear();
        newsDialogs.clear();
        loadingTranslations.clear();
        loadingTranscriptionTranslations.clear();
    }

    public void reset() {
        translatableDialogMessages.clear();
        detectedDialogLanguage.clear();
    }

    private static String getDetectLanguageText(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return null;
        }
        if (!TextUtils.isEmpty(messageObject.messageOwner.message)) {
            return messageObject.messageOwner.message;
        }
        if (messageObject.type == MessageObject.TYPE_ARTICLE && !TextUtils.isEmpty(messageObject.messageText)) {
            return messageObject.messageText.toString();
        }
        return null;
    }

    private ArrayList<Integer> pendingLanguageChecks = new ArrayList<>();
    private void checkLanguage(MessageObject messageObject) {
        if (!LanguageDetector.hasSupport()) {
            return;
        }
        final String detectText = getDetectLanguageText(messageObject);
        if (!isTranslatable(messageObject) || messageObject.messageOwner == null || TextUtils.isEmpty(detectText)) {
            return;
        }
        if (messageObject.messageOwner.originalLanguage != null) {
            checkDialogTranslatable(messageObject);
            return;
        }

        final long dialogId = messageObject.getDialogId();
        final int hash = hash(messageObject);
        if (isDialogTranslatable(dialogId)) {
            return;
        }
        if (pendingLanguageChecks.contains(hash)) {
            return;
        }

        pendingLanguageChecks.add(hash);

        Utilities.stageQueue.postRunnable(() -> {
            LanguageDetector.detectLanguage(detectText, lng -> AndroidUtilities.runOnUIThread(() -> {
                String detectedLanguage = lng;
                if (detectedLanguage == null) {
                    detectedLanguage = UNKNOWN_LANGUAGE;
                }
                if ("zh".equals(detectedLanguage)) {
                    detectedLanguage = containsTraditionalChinese(detectText) ? "zh-hant" : "zh-cn";
                }
                messageObject.messageOwner.originalLanguage = detectedLanguage;
                getMessagesStorage().updateMessageCustomParams(dialogId, messageObject.messageOwner);
                pendingLanguageChecks.remove((Integer) hash);
                checkDialogTranslatable(messageObject);
            }), err -> AndroidUtilities.runOnUIThread(() -> {
                messageObject.messageOwner.originalLanguage = UNKNOWN_LANGUAGE;
                getMessagesStorage().updateMessageCustomParams(dialogId, messageObject.messageOwner);
                pendingLanguageChecks.remove((Integer) hash);
            }));
        });
    }

    private void checkDialogTranslatable(MessageObject messageObject) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }

        final long dialogId = messageObject.getDialogId();
        TranslatableDecision translatableMessages = translatableDialogMessages.get(dialogId);
        if (translatableMessages == null) {
            translatableDialogMessages.put(dialogId, translatableMessages = new TranslatableDecision());
        }

        final String detectedLang = messageObject.messageOwner.originalLanguage;
        final boolean isUnknown = isTranslatable(messageObject) && (
            detectedLang == null ||
            UNKNOWN_LANGUAGE.equals(detectedLang)
        );
        final boolean translatable = (
            isTranslatable(messageObject) &&
            detectedLang != null &&
            !UNKNOWN_LANGUAGE.equals(detectedLang) &&
            !isLanguageRestrictedForText(detectedLang, messageObject.messageText)
        );

        if (isUnknown) {
            translatableMessages.unknown.add(messageObject.getId());
        } else {
            (translatable ? translatableMessages.certainlyTranslatable : translatableMessages.certainlyNotTranslatable).add(messageObject.getId());
        }

        if (!isUnknown) {
            detectedDialogLanguage.put(dialogId, normalizeChineseLanguage(detectedLang, messageObject.messageText));
        }

        final int translatableCount = translatableMessages.certainlyTranslatable.size();
        final int unknownCount = translatableMessages.unknown.size();
        final int notTranslatableCount = translatableMessages.certainlyNotTranslatable.size();
        final int totalCount = translatableCount + unknownCount + notTranslatableCount;
        final boolean autotranslation = isChatAutoTranslated(dialogId);
        if (
            totalCount >= (autotranslation ? REQUIRED_TOTAL_MESSAGES_CHECKED_AUTOTRANSLATE : REQUIRED_TOTAL_MESSAGES_CHECKED) &&
            (autotranslation ?
                translatableCount >= REQUIRED_MIN_MESSAGES_TRANSLATABLE_AUTOTRANSLATE :
                (translatableCount / (float) (translatableCount + notTranslatableCount)) >= REQUIRED_PERCENTAGE_MESSAGES_TRANSLATABLE
            ) &&
            (unknownCount / (float) totalCount) < (autotranslation ? REQUIRED_MIN_PERCENTAGE_MESSAGES_UNKNOWN_AUTOTRANSLATE : REQUIRED_MIN_PERCENTAGE_MESSAGES_UNKNOWN)
        ) {
            translatableDialogs.add(dialogId);
            translatableDialogMessages.remove((Long) dialogId);
            AndroidUtilities.runOnUIThread(() -> {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.dialogIsTranslatable, dialogId);
            }, 450);
        }
    }

    private final Set<Integer> loadingTranslations = new HashSet<>();
    private final Set<Integer> loadingTranscriptionTranslations = new HashSet<>();
    private final HashMap<Long, ArrayList<PendingTranslation>> pendingTranslations = new HashMap<>();
    private final HashMap<Long, ArrayList<PendingTranslation>> pendingTranscriptionsTranslations = new HashMap<>();

    private final HashSet<Integer> loadingSummarizations = new HashSet<>();

    private void pushToSummarize(
        MessageObject message,
        @Nullable String language,
        Utilities.Callback<TLRPC.TL_textWithEntities> callback
    ) {
        final int id = Objects.hash(message.getDialogId(), message.getId(), language != null ? 1 : 0);
        if (loadingSummarizations.contains(id)) return;

        loadingSummarizations.add(id);

        final TLMethod_messages_summarizeText req = new TLMethod_messages_summarizeText();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(message.getDialogId());
        req.id = message.getId();
        if (language != null) {
            req.to_lang = normalizeLanguage(language);
        }
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (res != null) {
                loadingSummarizations.remove(id);
                callback.run(res);
            } else if (err != null) {
                if ("SUMMARY_FLOOD_PREMIUM".equalsIgnoreCase(err.text)) {
                    final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
                    if (lastFragment != null) {
                        BulletinFactory.of(lastFragment)
                            .createSimpleBulletin(R.raw.star_premium_2, getString(R.string.SummaryLimit), getString(R.string.SummaryLimitUpgrade), () -> {
                                lastFragment.presentFragment(new PremiumPreviewFragment("summarize_limit"));
                            })
                            .setDuration(Bulletin.DURATION_PROLONG)
                            .show(true);
                    }
                }
                loadingSummarizations.remove(id);
                callback.run(null);
            }
        });
    }

    private static class PendingTranslation {
        Runnable runnable;
        ArrayList<Integer> messageIds = new ArrayList<>();
        ArrayList<TLRPC.TL_textWithEntities> messageTexts = new ArrayList<>();
        ArrayList<Utilities.Callback4<Boolean, Integer, TLRPC.TL_textWithEntities, String>> callbacks = new ArrayList<>();
        String language;

        int delay = GROUPING_TRANSLATIONS_TIMEOUT;
        int symbolsCount;

        int reqId = -1;
    }

    private void pushToTranslate(
        MessageObject message,
        String language,
        Utilities.Callback4<Boolean, Integer, TLRPC.TL_textWithEntities, String> callback
    ) {
        if (message == null || message.messageOwner == null || message.getId() < 0 || callback == null) {
            return;
        }

        final boolean isTranscription = message.messageOwner.voiceTranscription != null && message.messageOwner.voiceTranscriptionFinal && message.messageOwner.voiceTranscriptionOpen;
        final long dialogId = message.getDialogId();

        final HashMap<Long, ArrayList<PendingTranslation>> pendingTranslations = isTranscription ? pendingTranscriptionsTranslations : this.pendingTranslations;
        final Set<Integer> loadingTranslations = isTranscription ? loadingTranscriptionTranslations : this.loadingTranslations;

        final TLRPC.TL_textWithEntities source = new TLRPC.TL_textWithEntities();
        if (isTranscription) {
            source.text = message.messageOwner.voiceTranscription;
            if (TextUtils.isEmpty(source.text)) return;
        } else {
            source.text = message.messageOwner.message;
            source.entities = message.messageOwner.entities;
        }

        PendingTranslation pendingTranslation;
        synchronized (this) {
            ArrayList<PendingTranslation> dialogPendingTranslations = pendingTranslations.get(dialogId);
            if (dialogPendingTranslations == null) {
                pendingTranslations.put(dialogId, dialogPendingTranslations = new ArrayList<>());
            }

            if (dialogPendingTranslations.isEmpty()) {
                dialogPendingTranslations.add(pendingTranslation = new PendingTranslation());
            } else {
                pendingTranslation = dialogPendingTranslations.get(dialogPendingTranslations.size() - 1);
            }

            if (pendingTranslation.messageIds.contains(message.getId())) {
                return;
            }

            int messageSymbolsCount = 0;
            if (isTranscription) {
                messageSymbolsCount = message.messageOwner.voiceTranscription == null ? 0 : message.messageOwner.voiceTranscription.length();
            } else if (message.messageOwner != null && message.messageOwner.message != null) {
                messageSymbolsCount = message.messageOwner.message.length();
            } else if (message.caption != null) {
                messageSymbolsCount = message.caption.length();
            } else if (message.messageText != null) {
                messageSymbolsCount = message.messageText.length();
            }

            if (pendingTranslation.symbolsCount + messageSymbolsCount >= MAX_SYMBOLS_PER_REQUEST ||
                pendingTranslation.messageIds.size() + 1 >= MAX_MESSAGES_PER_REQUEST) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                AndroidUtilities.runOnUIThread(pendingTranslation.runnable); // without timeout
                dialogPendingTranslations.add(pendingTranslation = new PendingTranslation());
            }

            if (pendingTranslation.runnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
            }
            loadingTranslations.add(message.getId());
            pendingTranslation.messageIds.add(message.getId());
            FileLog.d("pending translation +" + message.getId() + " message");
            pendingTranslation.messageTexts.add(source);
            pendingTranslation.callbacks.add(callback);
            pendingTranslation.language = language;
            pendingTranslation.symbolsCount += messageSymbolsCount;
            final PendingTranslation pendingTranslation1 = pendingTranslation;
            pendingTranslation.runnable = () -> {
                synchronized (TranslateController.this) {
                    ArrayList<PendingTranslation> dialogPendingTranslations1 = pendingTranslations.get(dialogId);
                    if (dialogPendingTranslations1 != null) {
                        dialogPendingTranslations1.remove(pendingTranslation1);
                        if (dialogPendingTranslations1.isEmpty()) {
                            pendingTranslations.remove(dialogId);
                        }
                    }
                }

                final String method = getMessagesController().config.translationsAutoEnabled.get();
                if ("alternative".equals(method) || "system".equals(method)) {
                    final String toLanguage = pendingTranslation1.language;
                    for (int i = 0; i < pendingTranslation1.messageIds.size(); ++i) {
                        final int id = pendingTranslation1.messageIds.get(i);
                        final Utilities.Callback4<Boolean, Integer, TLRPC.TL_textWithEntities, String> _callback = pendingTranslation1.callbacks.get(i);
                        final String _text = pendingTranslation1.messageTexts.get(i).text;
                        TranslateAlert2.alternativeTranslate(_text, null, toLanguage, (result, rateLimit) -> {
                            if (result != null) {
                                final TLRPC.TL_textWithEntities resultWithEntities = new TLRPC.TL_textWithEntities();
                                resultWithEntities.text = result;
                                _callback.run(isTranscription, id, resultWithEntities, toLanguage);
                            } else {
                                toggleTranslatingDialog(dialogId, false);
                                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(rateLimit ? R.string.TranslationFailedAlert1 : R.string.TranslationFailedAlert2));
                            }
                        });
                    }
                    return;
                }/* else if ("system".equals(method)) {
                    final String toLanguage = pendingTranslation1.language;
                    for (int i = 0; i < pendingTranslation1.messageIds.size(); ++i) {
                        final int id = pendingTranslation1.messageIds.get(i);
                        final Utilities.Callback3<Integer, TLRPC.TL_textWithEntities, String> _callback = pendingTranslation1.callbacks.get(i);
                        final String _text = pendingTranslation1.messageTexts.get(i).text;
                        systemTranslate(_text, null, toLanguage, result -> {
                            if (result != null) {
                                final TLRPC.TL_textWithEntities resultWithEntities = new TLRPC.TL_textWithEntities();
                                resultWithEntities.text = result;
                                _callback.run(id, resultWithEntities, toLanguage);
                            } else {
                                toggleTranslatingDialog(dialogId, false);
                                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, LocaleController.getString(R.string.TranslationFailedAlert2));
                            }
                        });
                    }
                    return;
                }*/

                final TLMethod_messages_translateText req = new TLMethod_messages_translateText();
                if (isTranscription) {
                    req.flags |= 2;
                    req.text.addAll(pendingTranslation1.messageTexts);
                } else {
                    req.flags |= 1;
                    req.peer = getMessagesController().getInputPeer(dialogId);
                    req.id = pendingTranslation1.messageIds;
                }
                if (newsDialogs.contains(dialogId)) req.ref = NEWS_REF;
                req.to_lang = normalizeLanguage(pendingTranslation1.language);

                final int reqId = getConnectionsManager().sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    final ArrayList<Integer> ids;
                    final ArrayList<Utilities.Callback4<Boolean, Integer, TLRPC.TL_textWithEntities, String>> callbacks;
                    final ArrayList<TLRPC.TL_textWithEntities> texts;
                    final String toLanguage;
                    synchronized (TranslateController.this) {
                        ids = pendingTranslation1.messageIds;
                        callbacks = pendingTranslation1.callbacks;
                        texts = pendingTranslation1.messageTexts;
                        toLanguage = pendingTranslation1.language;
                    }
                    if (res instanceof TLGen_messages_TranslatedText) {
                        ArrayList<TLRPC.TL_textWithEntities> translated = ((TLGen_messages_TranslatedText) res).result;
                        final int count = Math.min(callbacks.size(), translated.size());
                        for (int i = 0; i < count; ++i) {
                            callbacks.get(i).run(isTranscription, ids.get(i), TranslateAlert2.preprocess(texts.get(i), translated.get(i)), toLanguage);
                        }
                    } else if (err != null && "TRANSLATIONS_DISABLED_ALT".equalsIgnoreCase(err.text)) {
                        for (int i = 0; i < ids.size(); ++i) {
                            final int id = ids.get(i);
                            final Utilities.Callback4<Boolean, Integer, TLRPC.TL_textWithEntities, String> _callback = callbacks.get(i);
                            final String _text = texts.get(i).text;
                            TranslateAlert2.alternativeTranslate(_text, null, toLanguage, (result, rateLimit) -> {
                                if (result != null) {
                                    final TLRPC.TL_textWithEntities resultWithEntities = new TLRPC.TL_textWithEntities();
                                    resultWithEntities.text = result;
                                    _callback.run(isTranscription, id, resultWithEntities, toLanguage);
                                } else {
                                    toggleTranslatingDialog(dialogId, false);
                                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(rateLimit ? R.string.TranslationFailedAlert1 : R.string.TranslationFailedAlert2));
                                }
                            });
                        }
                    } else if (err != null && "TO_LANG_INVALID".equals(err.text)) {
                        toggleTranslatingDialog(dialogId, false);
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert2));
                    } else {
                        if (err != null && "QUOTA_EXCEEDED".equals(err.text)) {
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert1));
                        }
                        for (int i = 0; i < callbacks.size(); ++i) {
                            callbacks.get(i).run(isTranscription, ids.get(i), null, pendingTranslation1.language);
                        }
                    }
                    synchronized (TranslateController.this) {
                        for (int i = 0; i < ids.size(); ++i) {
                            loadingTranslations.remove(ids.get(i));
                        }
                    }
                }));
                synchronized (TranslateController.this) {
                    pendingTranslation1.reqId = reqId;
                }
            };
            AndroidUtilities.runOnUIThread(pendingTranslation.runnable, pendingTranslation.delay);
            pendingTranslation.delay /= 2;
        }
    }

//    private void systemTranslate(String text, String fromLanguage, String toLanguage, Utilities.Callback<String> done) {
//        if (done == null) return;
//        if (fromLanguage == null) {
//            LanguageDetector.detectLanguage(text, lng -> {
//                systemTranslate(text, lng, toLanguage, done);
//            }, e -> {
//                systemTranslate(text, "en", toLanguage, done);
//            });
//            return;
//        }
//
//        checkModelInstalled(fromLanguage, () -> {
//            checkModelInstalled(toLanguage, () -> {
//
//                TranslatorOptions.Builder options = new TranslatorOptions.Builder();
//                options.setSourceLanguage(fromLanguage);
//                options.setTargetLanguage(toLanguage);
//                final Translator translator = Translation.getClient(options.build());
//
//                FileLog.d("[mlkit] downloadModelIfNeeded started");
//                final long start = System.currentTimeMillis();
//                final int[] triesCount = new int[1];
//                final Runnable[] tryDownloadModelIfNeeded = new Runnable[1];
//                tryDownloadModelIfNeeded[0] = () -> {
//                    translator.downloadModelIfNeeded()
//                        .addOnSuccessListener(v -> {
//                            forceModelInstalled(fromLanguage);
//                            forceModelInstalled(toLanguage);
//
//                            final String[] lines = text.split("\n");
//                            final String[] result = new String[lines.length];
//                            final boolean[] sent = new boolean[1];
//                            final Utilities.Callback0Return<Boolean> isDone = () -> {
//                                boolean allDone = true;
//                                for (int i = 0; i < result.length; ++i) {
//                                    if (result[i] == null) {
//                                        allDone = false;
//                                        break;
//                                    }
//                                }
//                                return allDone;
//                            };
//
//                            for (int i = 0; i < lines.length; ++i) {
//                                final int index = i;
//                                final String line = lines[i];
//                                if (TextUtils.isEmpty(line) || line.replaceAll("[\\t\\n\\r]", "").isEmpty()) {
//                                    result[i] = line;
//                                    if (isDone.run() && !sent[0]) {
//                                        sent[0] = true;
//                                        AndroidUtilities.runOnUIThread(() -> {
//                                            done.run(TextUtils.join("\n", result));
//                                        });
//                                    }
//                                } else {
//                                    final long start2 = System.currentTimeMillis();
//                                    translator.translate(line)
//                                        .addOnSuccessListener(res -> {
//                                            FileLog.d("[mlkit] translate success took " + (System.currentTimeMillis() - start2) + "ms");
//                                            AndroidUtilities.runOnUIThread(() -> {
//                                                result[index] = res;
//                                                if (isDone.run() && !sent[0]) {
//                                                    sent[0] = true;
//                                                    AndroidUtilities.runOnUIThread(() -> {
//                                                        done.run(TextUtils.join("\n", result));
//                                                    });
//                                                }
//                                            });
//                                        })
//                                        .addOnFailureListener(err -> {
//                                            FileLog.d("[mlkit] translate fail took " + (System.currentTimeMillis() - start2) + "ms");
//                                            FileLog.e("[mlkit] translate failed", err);
//                                            if (!sent[0]) {
//                                                sent[0] = true;
//                                                done.run(null);
//                                            }
//                                        });
//                                }
//                            }
//                        })
//                        .addOnFailureListener(err -> {
//                            FileLog.d("[mlkit] downloadModelIfNeeded fail took " + (System.currentTimeMillis() - start) + "ms");
//                            FileLog.e("[mlkit] downloadModelIfNeeded failed", err);
//                            if (triesCount[0] < 3) {
//                                FileLog.d("[mlkit] downloadModelIfNeeded trying again (try count = "+triesCount[0]+")");
//                                triesCount[0]++;
//                                AndroidUtilities.runOnUIThread(tryDownloadModelIfNeeded[0], 250);
//                                return;
//                            }
//                            done.run(null);
//                        });
//                };
//                tryDownloadModelIfNeeded[0].run();
//            });
//        });
//    }

    private final HashMap<Long, ArrayList<PendingPollTranslation>> pendingPollTranslations = new HashMap<>();

    private static class PendingPollTranslation {
        Runnable runnable;
        ArrayList<Integer> messageIds = new ArrayList<>();
        ArrayList<Pair<PollText, PollText>> messageTexts = new ArrayList<>();
        ArrayList<Utilities.Callback3<Integer, PollText, String>> callbacks = new ArrayList<>();
        String language;

        int delay = GROUPING_TRANSLATIONS_TIMEOUT;
        int symbolsCount;

        int reqId = -1;
    }

    private void pushPollToTranslate(
        MessageObject message,
        String language,
        Utilities.Callback3<Integer, PollText, String> callback
    ) {
        if (message == null || message.getId() < 0 || callback == null) {
            return;
        }

        long dialogId = message.getDialogId();

        PendingPollTranslation pendingTranslation;
        synchronized (this) {
            ArrayList<PendingPollTranslation> dialogPendingTranslations = pendingPollTranslations.get(dialogId);
            if (dialogPendingTranslations == null) {
                pendingPollTranslations.put(dialogId, dialogPendingTranslations = new ArrayList<>());
            }

            if (dialogPendingTranslations.isEmpty()) {
                dialogPendingTranslations.add(pendingTranslation = new PendingPollTranslation());
            } else {
                pendingTranslation = dialogPendingTranslations.get(dialogPendingTranslations.size() - 1);
            }

            if (pendingTranslation.messageIds.contains(message.getId())) {
                return;
            }

            final TLRPC.MessageMedia media = MessageObject.getMedia(message);
            if (!(media instanceof TLRPC.TL_messageMediaPoll)) {
                return;
            }
            final TLRPC.TL_messageMediaPoll mediaPoll = (TLRPC.TL_messageMediaPoll) media;
            final PollText pollText = PollText.fromPoll(mediaPoll);
            final PollText translatedText = message.messageOwner.translatedPoll;
            final int messageSymbolsCount = pollText.length();

            if (pendingTranslation.symbolsCount + messageSymbolsCount >= MAX_SYMBOLS_PER_REQUEST ||
                    pendingTranslation.messageIds.size() + 1 >= MAX_MESSAGES_PER_REQUEST) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                AndroidUtilities.runOnUIThread(pendingTranslation.runnable); // without timeout
                dialogPendingTranslations.add(pendingTranslation = new PendingPollTranslation());
            }

            if (pendingTranslation.runnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
            }
            loadingTranslations.add(message.getId());
            pendingTranslation.messageIds.add(message.getId());
            FileLog.d("pending translation +" + message.getId() + " poll message");
            pendingTranslation.messageTexts.add(new Pair<>(pollText, translatedText));
            pendingTranslation.callbacks.add(callback);
            pendingTranslation.language = language;
            pendingTranslation.symbolsCount += messageSymbolsCount;
            final PendingPollTranslation pendingTranslation1 = pendingTranslation;
            pendingTranslation.runnable = () -> {
                synchronized (TranslateController.this) {
                    ArrayList<PendingTranslation> dialogPendingTranslations1 = pendingTranslations.get(dialogId);
                    if (dialogPendingTranslations1 != null) {
                        dialogPendingTranslations1.remove(pendingTranslation1);
                        if (dialogPendingTranslations1.isEmpty()) {
                            pendingTranslations.remove(dialogId);
                        }
                    }
                }

                final TLMethod_messages_translateText req = new TLMethod_messages_translateText();
                req.flags |= 2;
                for (Pair<PollText, PollText> pair : pendingTranslation1.messageTexts) {
                    final PollText src = pair.first;
                    final PollText alreadyTranslated = pair.second;
                    if (src.question != null && (alreadyTranslated == null || alreadyTranslated.question == null)) {
                        req.text.add(src.question);
                    }
                    if (src.answers.size() != (alreadyTranslated == null ? 0 : alreadyTranslated.answers.size())) {
                        for (TLRPC.PollAnswer answer : src.answers) {
                            req.text.add(answer.text);
                        }
                    }
                    if (src.solution != null && (alreadyTranslated == null || alreadyTranslated.solution == null)) {
                        req.text.add(src.solution);
                    }
                }
                if (newsDialogs.contains(dialogId)) req.ref = NEWS_REF;
                req.to_lang = normalizeLanguage(pendingTranslation1.language);

                final int reqId = getConnectionsManager().sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    final ArrayList<Integer> ids;
                    final ArrayList<Utilities.Callback3<Integer, PollText, String>> callbacks;
                    final ArrayList<Pair<PollText, PollText>> texts;
                    synchronized (TranslateController.this) {
                        ids = pendingTranslation1.messageIds;
                        callbacks = pendingTranslation1.callbacks;
                        texts = pendingTranslation1.messageTexts;
                    }
                    if (res instanceof TLGen_messages_TranslatedText) {
                        final ArrayList<TLRPC.TL_textWithEntities> translated = ((TLGen_messages_TranslatedText) res).result;
                        final ArrayList<PollText> result = new ArrayList<>();
                        int i = 0;
                        for (Pair<PollText, PollText> pair : texts) {
                            final PollText src = pair.first;
                            final PollText alreadyTranslated = pair.second;

                            final PollText dst = new PollText();
                            if (alreadyTranslated != null && alreadyTranslated.question != null) {
                                dst.question = alreadyTranslated.question;
                            } else if (src.question != null) {
                                final TLRPC.TL_textWithEntities text = i >= translated.size() ? new TLRPC.TL_textWithEntities() : translated.get(i++);
                                dst.question = TranslateAlert2.preprocess(src.question, text);
                            }
                            if (src.answers.size() != (alreadyTranslated == null ? 0 : alreadyTranslated.answers.size())) {
                                for (TLRPC.PollAnswer answer : src.answers) {
                                    final TLRPC.TL_textWithEntities text = i >= translated.size() ? new TLRPC.TL_textWithEntities() : translated.get(i++);
                                    TLRPC.PollAnswer dstAnswer = new TLRPC.TL_pollAnswer();
                                    dstAnswer.text = text;
                                    dstAnswer.option = answer.option;
                                    dst.answers.add(dstAnswer);
                                }
                            } else if (alreadyTranslated != null) {
                                dst.answers = alreadyTranslated.answers;
                            }
                            if (alreadyTranslated != null && alreadyTranslated.solution != null) {
                                dst.solution = alreadyTranslated.solution;
                            } else if (src.solution != null) {
                                final TLRPC.TL_textWithEntities text = i >= translated.size() ? new TLRPC.TL_textWithEntities() : translated.get(i++);
                                dst.solution = TranslateAlert2.preprocess(src.solution, text);
                            }
                            result.add(dst);
                        }
                        final int count = Math.min(callbacks.size(), result.size());
                        for (int j = 0; j < count; ++j) {
                            callbacks.get(j).run(ids.get(j), result.get(j), pendingTranslation1.language);
                        }
                    } else if (err != null && "TO_LANG_INVALID".equals(err.text)) {
                        toggleTranslatingDialog(dialogId, false);
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert2));
                    } else {
                        if (err != null && "QUOTA_EXCEEDED".equals(err.text)) {
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert1));
                        }
                        for (int i = 0; i < callbacks.size(); ++i) {
                            callbacks.get(i).run(ids.get(i), null, pendingTranslation1.language);
                        }
                    }
                    synchronized (TranslateController.this) {
                        for (int i = 0; i < ids.size(); ++i) {
                            loadingTranslations.remove(ids.get(i));
                        }
                    }
                }));
                synchronized (TranslateController.this) {
                    pendingTranslation1.reqId = reqId;
                }
            };
            AndroidUtilities.runOnUIThread(pendingTranslation.runnable, pendingTranslation.delay);
            pendingTranslation.delay /= 2;
        }
    }

    private final HashMap<Long, ArrayList<PendingRichTranslation>> pendingRichTranslations = new HashMap<>();

    private static class PendingRichTranslation {
        Runnable runnable;
        ArrayList<Integer> messageIds = new ArrayList<>();
        ArrayList<Utilities.Callback3<Integer, TLGen_RichMessage, String>> callbacks = new ArrayList<>();
        String language;

        int delay = GROUPING_TRANSLATIONS_TIMEOUT;

        int reqId = -1;
    }

    private void pushRichMessageToTranslate(
        MessageObject message,
        String language,
        Utilities.Callback3<Integer, TLGen_RichMessage, String> callback
    ) {
        if (message == null || message.messageOwner == null || message.getId() < 0 || callback == null) {
            return;
        }
        if (message.messageOwner.rich_message == null) {
            return;
        }

        final long dialogId = message.getDialogId();

        PendingRichTranslation pendingTranslation;
        synchronized (this) {
            ArrayList<PendingRichTranslation> dialogPendingTranslations = pendingRichTranslations.get(dialogId);
            if (dialogPendingTranslations == null) {
                pendingRichTranslations.put(dialogId, dialogPendingTranslations = new ArrayList<>());
            }

            if (dialogPendingTranslations.isEmpty()) {
                dialogPendingTranslations.add(pendingTranslation = new PendingRichTranslation());
            } else {
                pendingTranslation = dialogPendingTranslations.get(dialogPendingTranslations.size() - 1);
            }

            if (pendingTranslation.messageIds.contains(message.getId())) {
                return;
            }

            if (pendingTranslation.messageIds.size() + 1 >= MAX_MESSAGES_PER_REQUEST) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                AndroidUtilities.runOnUIThread(pendingTranslation.runnable); // without timeout
                dialogPendingTranslations.add(pendingTranslation = new PendingRichTranslation());
            }

            if (pendingTranslation.runnable != null) {
                AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
            }
            loadingTranslations.add(message.getId());
            pendingTranslation.messageIds.add(message.getId());
            FileLog.d("pending translation +" + message.getId() + " rich message");
            pendingTranslation.callbacks.add(callback);
            pendingTranslation.language = language;
            final PendingRichTranslation pendingTranslation1 = pendingTranslation;
            pendingTranslation.runnable = () -> {
                synchronized (TranslateController.this) {
                    ArrayList<PendingRichTranslation> dialogPendingTranslations1 = pendingRichTranslations.get(dialogId);
                    if (dialogPendingTranslations1 != null) {
                        dialogPendingTranslations1.remove(pendingTranslation1);
                        if (dialogPendingTranslations1.isEmpty()) {
                            pendingRichTranslations.remove(dialogId);
                        }
                    }
                }

                final TLMethod_messages_translateRichMessage req = new TLMethod_messages_translateRichMessage();
                req.flags |= TLObject.FLAG_0;
                req.peer = getMessagesController().getInputPeer(dialogId);
                req.id = pendingTranslation1.messageIds;
                if (newsDialogs.contains(dialogId)) req.ref = NEWS_REF;
                req.to_lang = normalizeLanguage(pendingTranslation1.language);

                final int reqId = getConnectionsManager().sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    final ArrayList<Integer> ids;
                    final ArrayList<Utilities.Callback3<Integer, TLGen_RichMessage, String>> callbacks;
                    synchronized (TranslateController.this) {
                        ids = pendingTranslation1.messageIds;
                        callbacks = pendingTranslation1.callbacks;
                    }
                    if (res instanceof TLGen_messages_TranslatedRichMessage) {
                        final ArrayList<TLGen_RichMessage> translated = ((TLGen_messages_TranslatedRichMessage) res).result;
                        final int count = Math.min(callbacks.size(), translated.size());
                        for (int i = 0; i < count; ++i) {
                            callbacks.get(i).run(ids.get(i), translated.get(i), pendingTranslation1.language);
                        }
                    } else if (err != null && "TO_LANG_INVALID".equals(err.text)) {
                        toggleTranslatingDialog(dialogId, false);
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert2));
                    } else {
                        if (err != null && "QUOTA_EXCEEDED".equals(err.text)) {
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.showBulletin, Bulletin.TYPE_ERROR, getString(R.string.TranslationFailedAlert1));
                        }
                        for (int i = 0; i < callbacks.size(); ++i) {
                            callbacks.get(i).run(ids.get(i), null, pendingTranslation1.language);
                        }
                    }
                    synchronized (TranslateController.this) {
                        for (int i = 0; i < ids.size(); ++i) {
                            loadingTranslations.remove(ids.get(i));
                        }
                    }
                }));
                synchronized (TranslateController.this) {
                    pendingTranslation1.reqId = reqId;
                }
            };
            AndroidUtilities.runOnUIThread(pendingTranslation.runnable, pendingTranslation.delay);
            pendingTranslation.delay /= 2;
        }
    }

    public boolean isTranslating(MessageObject messageObject) {
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.summarizedOpen)
            return loadingSummarizations.contains(Objects.hash(messageObject.getDialogId(), messageObject.getId(), isTranslatingDialog(messageObject.getDialogId()) ? 1 : 0));
        synchronized (this) {
            return (
                messageObject != null &&
                messageObject.messageOwner != null &&
                (messageObject.messageOwner.voiceTranscriptionOpen && messageObject.messageOwner.voiceTranscriptionFinal ?
                    loadingTranscriptionTranslations : loadingTranslations
                ).contains(messageObject.getId()) &&
                isTranslatingDialog(messageObject.getDialogId())
            );
        }
    }

    public boolean isTranslating(MessageObject messageObject, MessageObject.GroupedMessages group) {
        if (messageObject == null) {
            return false;
        }
        if (!isTranslatingDialog(messageObject.getDialogId())) {
            return false;
        }
        final boolean isTranscription = messageObject.messageOwner != null && messageObject.messageOwner.voiceTranscriptionOpen && messageObject.messageOwner.voiceTranscriptionFinal;
        synchronized (this) {
            if ((isTranscription ? loadingTranscriptionTranslations : loadingTranslations).contains(messageObject.getId())) {
                return true;
            }
            if (group != null) {
                for (MessageObject message : group.messages) {
                    if ((isTranscription ? loadingTranscriptionTranslations : loadingTranslations).contains(message.getId())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public void cancelAllTranslations() {
        synchronized (this) {
            for (ArrayList<PendingTranslation> translations : pendingTranslations.values()) {
                if (translations != null) {
                    for (PendingTranslation pendingTranslation : translations) {
                        AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                        if (pendingTranslation.reqId != -1) {
                            getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                            for (Integer messageId : pendingTranslation.messageIds) {
                                loadingTranslations.remove(messageId);
                            }
                        }
                    }
                }
            }
            for (ArrayList<PendingTranslation> translations : pendingTranscriptionsTranslations.values()) {
                if (translations != null) {
                    for (PendingTranslation pendingTranslation : translations) {
                        AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                        if (pendingTranslation.reqId != -1) {
                            getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                            for (Integer messageId : pendingTranslation.messageIds) {
                                loadingTranscriptionTranslations.remove(messageId);
                            }
                        }
                    }
                }
            }
            for (ArrayList<PendingPollTranslation> translations : pendingPollTranslations.values()) {
                if (translations != null) {
                    for (PendingPollTranslation pendingTranslation : translations) {
                        AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                        if (pendingTranslation.reqId != -1) {
                            getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                            for (Integer messageId : pendingTranslation.messageIds) {
                                loadingTranslations.remove(messageId);
                            }
                        }
                    }
                }
            }
            for (ArrayList<PendingRichTranslation> translations : pendingRichTranslations.values()) {
                if (translations != null) {
                    for (PendingRichTranslation pendingTranslation : translations) {
                        AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                        if (pendingTranslation.reqId != -1) {
                            getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                            for (Integer messageId : pendingTranslation.messageIds) {
                                loadingTranslations.remove(messageId);
                            }
                        }
                    }
                }
            }
        }
    }

    public void cancelTranslations(long dialogId) {
        synchronized (this) {
            ArrayList<PendingTranslation> translations = pendingTranslations.get(dialogId);
            if (translations != null) {
                for (PendingTranslation pendingTranslation : translations) {
                    AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                    if (pendingTranslation.reqId != -1) {
                        getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                        for (Integer messageId : pendingTranslation.messageIds) {
                            loadingTranslations.remove(messageId);
                        }
                    }
                }
                pendingTranslations.remove((Long) dialogId);
            }
            translations = pendingTranscriptionsTranslations.get(dialogId);
            if (translations != null) {
                for (PendingTranslation pendingTranslation : translations) {
                    AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                    if (pendingTranslation.reqId != -1) {
                        getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                        for (Integer messageId : pendingTranslation.messageIds) {
                            loadingTranscriptionTranslations.remove(messageId);
                        }
                    }
                }
                pendingTranscriptionsTranslations.remove((Long) dialogId);
            }

            ArrayList<PendingPollTranslation> pollTranslations = pendingPollTranslations.get(dialogId);
            if (pollTranslations != null) {
                for (PendingPollTranslation pendingTranslation : pollTranslations) {
                    AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                    if (pendingTranslation.reqId != -1) {
                        getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                        for (Integer messageId : pendingTranslation.messageIds) {
                            loadingTranslations.remove(messageId);
                        }
                    }
                }
                pendingPollTranslations.remove((Long) dialogId);
            }

            ArrayList<PendingRichTranslation> richTranslations = pendingRichTranslations.get(dialogId);
            if (richTranslations != null) {
                for (PendingRichTranslation pendingTranslation : richTranslations) {
                    AndroidUtilities.cancelRunOnUIThread(pendingTranslation.runnable);
                    if (pendingTranslation.reqId != -1) {
                        getConnectionsManager().cancelRequest(pendingTranslation.reqId, true);
                        for (Integer messageId : pendingTranslation.messageIds) {
                            loadingTranslations.remove(messageId);
                        }
                    }
                }
                pendingRichTranslations.remove((Long) dialogId);
            }
        }
    }

    private void keepReplyMessage(MessageObject messageObject) {
        if (messageObject == null) {
            return;
        }
        HashMap<Integer, MessageObject> map = keptReplyMessageObjects.get(messageObject.getDialogId());
        if (map == null) {
            keptReplyMessageObjects.put(messageObject.getDialogId(), map = new HashMap<>());
        }
        map.put(messageObject.getId(), messageObject);
    }

    public MessageObject findReplyMessageObject(long dialogId, int messageId) {
        HashMap<Integer, MessageObject> map = keptReplyMessageObjects.get(dialogId);
        if (map == null) {
            return null;
        }
        return map.get(messageId);
    }

    private void clearAllKeptReplyMessages(long dialogId) {
        keptReplyMessageObjects.remove(dialogId);
    }

    private static final String TRADITIONAL_CHINESE_CHARS = "們這說時來個為與國對開會過還沒嗎麼樣點現記得發現應該東西長門見問題給讓從經電話學習書寫讀聽網頁體樂賽車機關係處號碼華灣裡臺個區點為愛說話讓" + "㑮㑯㑳㑶㒓㓄㓨㔋㖮㗲㗿㘉㘓㘔㘚㛝㜄㜏㜐㜗㜢㜷㞞㟺㠏㠣㢗㢝㥮㦎㦛㦞㨻㩋㩜㩳㩵㪎㯤㰙㵗㵾㶆㷍㷿㸇㹽㺏㺜㻶㿖㿗㿧䀉䀹䁪䁻䂎䃮䅐䅳䆉䉑䉙䉬䉲䉶䊭䊷䊺䋃䋔䋙䋚䋦䋹䋻䋼䋿䌈䌋䌖䌝䌟䌥䌰䍤䍦䍽䎙䎱䓣䕤䕳䖅䗅䗿䙔䙡䙱䚩䛄䛳䜀䜖䝭䝻䝼䞈䞋䞓䟃䟆䟐䠆䠱䡐䡩䡵䢨䤤䥄䥇䥑䥕䥗䥩䥯䥱䦘䦛䦟䦯䦳䧢䪊䪏䪗䪘䪴䪾䫀䫂䫟䫴䫶䫻䫾䬓䬘䬝䬞䬧䭀䭃䭑䭔䭿䮄䮝䮞䮠䮫䮰䮳䮾䯀䯤䰾䱀䱁䱙䱧䱬䱰䱷䱸䱽䲁䲅䲖䲘䲰䳜䳢䳤䳧䳫䴉䴋䴬䴱䴴䴽䵳䵴䶕䶲丟並乾亂亙亞仝佇佈佔併來侖侶侷俁係俓俔俠俥俬俱倀倆倈倉個們倖倫倲偉偑側偵偽傌傑傖傘備傢傭傯傳傴債傷傾僂僅僉像僑僕僞僤僥僨僱價儀儁儂億儈儉儎儐儔儕儘償儣優儭儲儷儸儺儻儼兇兌兒兗內兩冊冑冪凈凍凙凜凱別刪剄則剋剎剗剛剝剮剴創剷剾劃劄劇劉劊劌劍劏劑劚勁勑動務勛勝勞勢勣勩勱勳勵勸勻匭匯匱區協卹卻卽厙厠厤厭厲厴參叄叚叢吒吳吶呂咼員哩哯唄唓唸問啓啞啟啢喆喎喚喪喫喬單喲嗆嗇嗊嗎嗚嗩嗰嗶嗹嘆嘍嘓嘔嘖嘗嘜嘩嘪嘮嘯嘰嘳嘵嘸嘺嘽噁噅噓噚噝噞噠噥噦噯噲噴噸噹嚀嚇嚌嚐嚕嚙嚛嚥嚦嚧嚨嚮嚲嚳嚴嚶嚽囀囁囂囃囅囈囉囌囑囒囪圇國圍園圓圖團圞坏垻埡埨埬埰執堃堅堊堖堚堝堯報場塊塋塏塒塗塚塢塤塵塸塹塿墊墜墠墮墰墲墳墶墻墾壇壈壋壎壓壗壘壙壚壜壞壟壠壢壣壩壪壯壺壼壽夠夢夥夾奐奧奩奪奬奮奼妝姍姦娙娛婁婡婦婭媈媧媯媰媼媽嫋嫗嫵嫺嫻嫿嬀嬃嬇嬈嬋嬌嬙嬡嬣嬤嬦嬪嬰嬸嬻孃孄孆孇孋孌孎孫學孻孾孿宮寀寠寢實寧審寫寬寵寶將專尋對導尷屆屍屓屜屢層屨屩屬岡峯峴島峽崍崑崗崙崢崬嵐嵗嵼嵽嵾嶁嶄嶇嶈嶔嶗嶘嶠嶢嶧嶨嶮嶸嶹嶺嶼嶽巊巋巒巔巖巗巘巰巹帥師帳帶幀幃幓幗幘幝幟幣幩幫幬幷幹幾庫廁廂廄廈廎廕廚廝廞廟廠廡廢廣廧廩廬廳弒弔弳張強彃彄彆彈彌彎彔彙彠彥彫彲彷彿後徑從徠復徵徹徿恆恥悅悞悵悶悽惡惱惲惻愛愜愨愴愷愻愾慄態慍慘慚慟慣慤慪慫慮慳慶慺慼慾憂憊憐憑憒憖憚憢憤憫憮憲憶憸憹懀懇應懌懍懎懞懟懣懤懨懲懶懷懸懺懼懾戀戇戔戧戩戰戱戲戶扞拋拚挩挱挾捨捫捱捲掃掄掆掗掙掚掛採揀揚換揮揯損搖搗搧搵搶摋摐摑摜摟摯摳摶摺摻撈撊撏撐撓撝撟撣撥撧撫撲撳撻撾撿擁擄擇擊擋擓擔據擟擠擡擣擫擬擯擰擱擲擴擷擺擻擼擽擾攄攆攋攏攔攖攙攛攜攝攢攣攤攪攬敎敓敗敘敵數斂斃斅斆斕斬斷斸於旂旣昇時晉晛晝暈暉暐暘暢暫曄曆曇曉曊曏曖曠曥曨曬書會朥朧朮東枴柵柺査桱桿梔梖梘梜條梟梲棄棊棖棗棟棡棧棲棶椀椏椲楇楊楓楨業極榘榦榪榮榲榿構槍槓槤槧槨槫槮槳槶槼樁樂樅樑樓標樞樠樢樣樤樧樫樳樸樹樺樿橈橋機橢橫橯檁檉檔檜檟檢檣檭檮檯檳檵檸檻櫃櫅櫍櫓櫚櫛櫝櫞櫟櫠櫥櫧櫨櫪櫫櫬櫱櫳櫸櫻欄欅欇權欍欏欐欑欒欓欖欘欞欽歎歐歟歡歲歷歸歿殘殞殢殤殨殫殭殮殯殰殲殺殻殼毀毆毊毿氂氈氌氣氫氬氭氳氾汎汙決沈沒沖況泝洩洶浹浿涇涗涼淒淚淥淨淩淪淵淶淺淼渙減渢渦測渾湊湋湞湧湯溈準溝溡溫溮溳溼滄滅滌滎滙滬滯滲滷滸滻滾滿漁漊漍漚漢漣漬漲漵漸漿潁潑潔潕潙潚潛潣潤潯潰潷潿澀澂澅澆澇澐澗澠澤澦澩澫澬澮澱澾濁濃濄濆濕濘濚濛濜濟濤濧濫濰濱濺濼濾濿瀂瀃瀅瀆瀇瀉瀋瀏瀕瀘瀝瀟瀠瀦瀧瀨瀰瀲瀾灃灄灍灑灒灕灘灙灝灡灣灤灧灩災為烏烴無煇煉煒煙煢煥煩煬煱熂熅熉熌熒熓熗熚熡熰熱熲熾燀燁燈燉燒燖燙燜營燦燬燭燴燶燻燼燾爃爄爇爍爐爖爛爥爧爭爲爺爾牀牆牘牴牽犇犖犛犞犢犧狀狹狽猌猙猶猻獁獃獄獅獊獎獨獩獪獫獮獰獱獲獵獷獸獺獻獼玀玁珼現琱琺琿瑋瑒瑣瑤瑩瑪瑲瑻瑽璉璊璕璗璝璡璣璦璫璯環璵璸璼璽璾璿瓄瓅瓊瓏瓔瓕瓚瓛甌甕產産甦甯畝畢畫異畵當畼疇疊痙痠痮痾瘂瘋瘍瘓瘞瘡瘧瘮瘱瘲瘺瘻療癆癇癉癐癒癘癟癡癢癤癥癧癩癬癭癮癰癱癲發皁皚皟皰皸皺盃盜盞盡監盤盧盨盪眝眞眥眾睍睏睜睞瞘瞜瞞瞤瞭瞶瞼矇矉矑矓矚矯硃硜硤硨硯碕碙碩碭碸確碼碽磑磚磠磣磧磯磽磾礄礆礎礐礒礙礦礪礫礬礮礱祇祕祿禍禎禕禡禦禪禮禰禱禿秈稅稈稏稜稟種稱穀穇穌積穎穠穡穢穩穫穭窩窪窮窯窵窶窺竄竅竇竈竊竚竪竱競筆筍筦筧筴箇箋箏箚節範築篋篔篘篠篢篤篩篳篸簀簂簍簑簞簡簢簣簫簹簽簾籃籅籋籌籔籙籛籜籟籠籤籩籪籬籮籲粵糉糝糞糧糰糲糴糶糹糺糾紀紂紃約紅紆紇紈紉紋納紐紓純紕紖紗紘紙級紛紜紝紞紟紡紬紮細紱紲紳紵紹紺紼紿絀絁終絃組絅絆絍絎結絕絙絛絜絝絞絡絢絥給絧絨絪絰統絲絳絶絹絺綀綁綃綄綆綇綈綉綋綌綎綏綐綑經綖綜綝綞綟綠綡綢綣綧綪綫綬維綯綰綱網綳綴綵綸綹綺綻綽綾綿緄緇緊緋緍緑緒緓緔緗緘緙線緝緞緟締緡緣緤緦編緩緬緮緯緰緱緲練緶緷緸緹緻緼縈縉縊縋縍縎縐縑縕縗縛縝縞縟縣縧縫縬縭縮縯縰縱縲縳縴縵縶縷縸縹縺總績繂繃繅繆繈繏繐繒繓織繕繚繞繟繡繢繨繩繪繫繬繭繮繯繰繳繶繷繸繹繻繼繽繾繿纁纆纇纈纊續纍纏纓纔纕纖纗纘纚纜缽罃罈罌罎罰罵罷羅羆羈羋羣羥羨義羵羶習翫翬翹翽耑耬耮聖聞聯聰聲聳聵聶職聹聻聽聾肅脅脈脛脣脥脩脫脹腎腖腡腦腪腫腳腸膃膕膚膞膠膢膩膹膽膾膿臉臍臏臗臘臚臟臠臢臥臨臺與興舉舊舖舘艙艣艤艦艫艱艷芻苧茲荊莊莖莢莧菉菕華菴菸萇萊萬萴萵葉葒葝葤葦葯葷蒍蒐蒓蒔蒕蒞蒭蒼蓀蓆蓋蓧蓮蓯蓴蓽蔄蔔蔘蔞蔣蔥蔦蔭蔯蔿蕁蕆蕎蕒蕓蕕蕘蕝蕢蕩蕪蕭蕳蕷蕽薀薆薈薊薌薑薔薘薟薦薩薳薴薵薹薺藉藍藎藝藥藪藭藴藶藷藹藺蘀蘄蘆蘇蘊蘋蘚蘞蘟蘢蘭蘺蘿虆虉處虛虜號虧虯蛺蛻蜆蝀蝕蝟蝦蝨蝸螄螞螢螮螻螿蟂蟄蟈蟎蟘蟜蟣蟬蟯蟲蟳蟶蟻蠀蠁蠅蠆蠍蠐蠑蠔蠙蠟蠣蠦蠨蠱蠶蠻蠾衆衊術衕衚衛衝衹袞袷裊裏補裝裡製複褌褘褲褳褸褻襀襇襉襏襓襖襗襘襝襠襤襪襬襯襰襲襴襵覆覈見覎規覓視覘覛覡覥覦親覬覯覲覷覹覺覼覽覿觀觴觶觸訁訂訃計訊訌討訏訐訑訒訓訕訖託記訛訜訝訞訟訢訣訥訨訩訪設許訴訶診註証詀詁詆詊詎詐詑詒詓詔評詖詗詘詛詝詞詠詡詢詣試詩詪詫詬詭詮詰話該詳詵詷詼詿誂誄誅誆誇誋誌認誑誒誕誘誚語誠誡誣誤誥誦誨說誫説誰課誳誴誶誷誹誺誼誾調諂諄談諉請諍諏諑諒諓論諗諛諜諝諞諟諡諢諣諤諥諦諧諫諭諮諯諰諱諲諳諴諶諷諸諺諼諾謀謁謂謄謅謆謉謊謎謏謐謔謖謗謙謚講謝謠謡謨謫謬謭謯謱謳謸謹謾譁譂譅譆證譊譎譏譑譓譖識譙譚譜譞譟譨譫譭譯議譴護譸譽譾讀讅變讋讌讎讒讓讕讖讚讜讞谿豈豎豐豔豬豵豶貍貓貗貙貝貞貟負財貢貧貨販貪貫責貯貰貲貳貴貶買貸貺費貼貽貿賀賁賂賃賄賅資賈賊賑賒賓賕賙賚賜賝賞賟賠賡賢賣賤賦賧質賫賬賭賰賴賵賺賻購賽賾贃贄贅贇贈贉贊贋贍贏贐贑贓贔贖贗贚贛贜赬趕趙趨趲跡踐踰踴蹌蹔蹕蹟蹠蹣蹤蹳蹺蹻躂躉躊躋躍躎躑躒躓躕躘躚躝躡躥躦躪軀軉車軋軌軍軏軑軒軔軕軗軛軜軝軟軤軨軫軬軲軷軸軹軺軻軼軾軿較輄輅輇輈載輊輋輒輓輔輕輖輗輛輜輝輞輟輢輥輦輨輩輪輬輮輯輳輶輷輸輻輼輾輿轀轂轄轅轆轇轉轊轍轎轐轔轗轟轠轡轢轣轤辦辭辮辯農迴迺逕這連週進遊運過達違遙遜遞遠遡適遱遲遶遷選遺遼邁還邇邊邏邐邨郟郵鄆鄉鄒鄔鄖鄟鄧鄩鄭鄰鄲鄳鄴鄶鄺酇酈醃醖醜醞醟醣醫醬醱醲醶釀釁釃釅釋釐釒釓釔釕釗釘釙釚針釟釣釤釦釧釨釩釲釳釴釵釷釹釺釾釿鈀鈁鈃鈄鈅鈆鈇鈈鈉鈋鈍鈎鈐鈑鈒鈔鈕鈖鈗鈛鈞鈠鈡鈣鈥鈦鈧鈮鈯鈰鈲鈳鈴鈷鈸鈹鈺鈽鈾鈿鉀鉁鉅鉆鉈鉉鉊鉋鉍鉑鉔鉕鉗鉚鉛鉝鉞鉠鉢鉤鉥鉦鉧鉬鉭鉮鉳鉶鉷鉸鉺鉻鉽鉾鉿銀銁銂銃銅銈銊銍銏銑銓銖銘銚銛銜銠銣銥銦銨銩銪銫銬銱銳銶銷銹銻銼鋁鋂鋃鋅鋇鋉鋌鋏鋐鋒鋗鋙鋝鋟鋠鋣鋤鋥鋦鋨鋩鋪鋭鋮鋯鋰鋱鋶鋸鋹鋼錀錁錂錄錆錇錈錏錐錒錕錘錙錚錛錜錝錞錟錠錡錢錤錥錦錨錩錫錮錯録錳錶錸錼錽鍀鍁鍃鍄鍅鍆鍇鍈鍉鍊鍋鍍鍒鍔鍘鍚鍛鍠鍤鍥鍩鍬鍭鍮鍰鍵鍶鍺鍼鍾鎂鎄鎇鎈鎊鎌鎍鎓鎔鎖鎘鎙鎚鎛鎝鎞鎡鎢鎣鎦鎧鎩鎪鎬鎭鎮鎯鎰鎲鎳鎵鎶鎷鎸鎿鏃鏆鏇鏈鏉鏌鏍鏏鏐鏑鏗鏘鏚鏜鏝鏞鏟鏡鏢鏤鏥鏦鏨鏰鏵鏷鏹鏺鏻鏽鏾鐃鐄鐇鐈鐋鐍鐎鐏鐐鐒鐓鐔鐘鐙鐝鐠鐥鐦鐧鐨鐩鐪鐫鐮鐯鐲鐳鐵鐶鐸鐺鐼鐽鐿鑀鑄鑉鑊鑌鑑鑒鑔鑕鑞鑠鑣鑥鑪鑭鑰鑱鑲鑴鑷鑹鑼鑽鑾鑿钁钂長門閂閃閆閈閉開閌閍閎閏閐閑閒間閔閗閘閝閞閡閣閤閥閨閩閫閬閭閱閲閵閶閹閻閼閽閾閿闃闆闇闈闉闊闋闌闍闐闑闒闓闔闕闖關闞闠闡闢闤闥阪陘陝陞陣陰陳陸陽隉隊階隑隕際隤隨險隮隯隱隴隸隻雋雖雙雛雜雞離難雲電霑霢霣霧霼霽靂靄靆靈靉靚靜靝靦靧靨鞏鞝鞦鞽鞾韁韃韆韉韋韌韍韓韙韚韛韜韝韞韠韻響頁頂頃項順頇須頊頌頍頎頏預頑頒頓頔頗領頜頠頡頤頦頫頭頮頰頲頴頵頷頸頹頻頽顂顃顅顆題額顎顏顒顓顔顗願顙顛類顢顣顥顧顫顬顯顰顱顳顴風颭颮颯颰颱颳颶颷颸颺颻颼颾飀飄飆飈飋飛飠飢飣飥飦飩飪飫飭飯飱飲飴飵飶飼飽飾飿餃餄餅餈餉養餌餎餏餑餒餓餔餕餖餗餘餚餛餜餞餡餦餧館餪餫餬餭餱餳餵餶餷餸餺餼餾餿饁饃饅饈饉饊饋饌饑饒饗饘饜饞饟饠饢馬馭馮馯馱馳馴馹馼駁駃駉駊駎駐駑駒駓駔駕駘駙駚駛駝駞駟駡駢駤駧駩駪駫駭駰駱駶駸駻駼駿騁騂騃騄騅騉騊騌騍騎騏騑騔騖騙騚騜騝騞騟騠騤騧騪騫騭騮騰騱騴騵騶騷騸騻騼騾驀驁驂驃驄驅驊驋驌驍驎驏驓驕驗驙驚驛驟驢驤驥驦驨驪驫骯髏髒體髕髖髮鬆鬍鬖鬚鬠鬢鬥鬧鬨鬩鬮鬱鬹魎魘魚魛魟魢魥魦魨魯魴魵魷魺魽鮀鮁鮃鮄鮅鮆鮈鮊鮋鮍鮎鮐鮑鮒鮓鮚鮜鮝鮞鮟鮠鮡鮣鮤鮦鮪鮫鮭鮮鮯鮰鮳鮵鮶鮸鮺鮿鯀鯁鯄鯆鯇鯉鯊鯒鯔鯕鯖鯗鯛鯝鯞鯡鯢鯤鯧鯨鯪鯫鯬鯰鯱鯴鯶鯷鯻鯽鯾鯿鰁鰂鰃鰆鰈鰉鰊鰋鰌鰍鰏鰐鰑鰒鰓鰕鰛鰜鰟鰠鰣鰤鰥鰦鰧鰨鰩鰫鰭鰮鰱鰲鰳鰵鰶鰷鰹鰺鰻鰼鰽鰾鱀鱂鱄鱅鱆鱇鱈鱉鱊鱒鱔鱖鱗鱘鱚鱝鱟鱠鱢鱣鱤鱧鱨鱭鱮鱯鱲鱷鱸鱺鳥鳧鳩鳬鳲鳳鳴鳶鳷鳼鳽鳾鴀鴃鴅鴆鴇鴉鴐鴒鴔鴕鴗鴛鴜鴝鴞鴟鴣鴥鴦鴨鴮鴯鴰鴲鴳鴴鴷鴻鴽鴿鵁鵂鵃鵊鵏鵐鵑鵒鵓鵚鵜鵝鵟鵠鵡鵧鵩鵪鵫鵬鵮鵯鵰鵲鵷鵾鶄鶇鶉鶊鶌鶒鶓鶖鶗鶘鶚鶠鶡鶥鶦鶩鶪鶬鶭鶯鶰鶱鶲鶴鶹鶺鶻鶼鶿鷀鷁鷂鷄鷅鷉鷊鷐鷓鷔鷖鷗鷙鷚鷟鷣鷤鷥鷦鷨鷩鷫鷭鷯鷲鷳鷴鷷鷸鷹鷺鷽鷿鸂鸇鸊鸋鸌鸏鸑鸕鸗鸘鸚鸛鸝鸞鹵鹹鹺鹼鹽麗麥麨麩麪麫麬麯麲麳麴麵麷麼麽黃黌點黨黲黴黶黷黽黿鼂鼉鼕鼴齊齋齎齏齒齔齕齗齘齙齜齟齠齡齣齦齧齩齪齬齭齮齯齰齲齴齶齷齼齾龍龎龐龑龓龔龕龜龢龭龯鿁鿓𠁞𠌥𠏢𠐊𠗣𠞆𠠎𠬙𠼤𠽃𠿕𡂡𡃄𡃕𡃤𡄔𡄣𡅏𡅯𡑍𡑭𡓁𡓾𡔖𡞵𡟫𡠹𡢃𡮉𡮣𡳳𡸗𡹬𡻕𡽗𡾱𡿖𢍰𢠼𢣐𢣚𢣭𢤩𢤱𢤿𢯷𢶒𢶫𢷮𢹿𢺳𣈶𣋋𣍐𣙎𣜬𣝕𣞻𣠩𣠲𣯩𣯴𣯶𣽏𣾷𣿉𤁣𤄷𤅶𤑳𤑹𤒎𤒻𤓌𤓎𤓩𤘀𤛮𤛱𤜆𤠮𤢟𤢻𤩂𤪺𤫩𤬅𤳷𤳸𤷃𤸫𤺔𥊝𥌃𥏝𥕥𥖅𥖲𥗇𥗽𥜐𥜰𥞵𥢢𥢶𥢷𥨐𥪂𥯤𥴨𥴼𥵃𥵊𥶽𥸠𥻦𥼽𥽖𥾯𥿊𦀖𦂅𦃄𦃩𦅇𦅈𦆲𦒀𦔖𦘧𦟼𦠅𦡝𦢈𦣎𦧺𦪙𦪽𦱌𦾟𧎈𧒯𧔥𧕟𧜗𧜵𧝞𧞫𧟀𧡴𧢄𧦝𧦧𧩕𧩙𧩼𧫝𧬤𧭈𧭹𧳟𧵳𧶔𧶧𧷎𧸘𧹈𧽯𨂐𨄣𨅍𨆪𨇁𨇞𨇤𨇰𨇽𨈊𨈌𨊰𨊸𨊻𨋢𨌈𨍰𨎌𨎮𨏠𨏥𨞺𨟊𨢿𨣈𨣞𨣧𨤻𨥛𨥟𨦫𨧀𨧜𨧰𨧱𨨏𨨛𨨢𨩰𨪕𨫒𨬖𨭆𨭎𨭖𨭸𨮂𨮳𨯅𨯟𨰃𨰋𨰥𨰲𨲳𨳑𨳕𨴗𨴹𨵩𨵸𨶀𨶏𨶮𨶲𨷲𨼳𨽏𩀨𩅙𩎖𩎢𩏂𩏠𩏪𩏷𩑔𩒎𩓣𩓥𩔑𩔳𩖰𩗀𩗓𩗴𩘀𩘝𩘹𩘺𩙈𩚛𩚥𩚩𩚵𩛆𩛌𩛡𩛩𩜇𩜦𩜵𩝔𩝽𩞄𩞦𩞯𩟐𩟗𩠴𩡣𩡺𩢡𩢴𩢸𩢾𩣏𩣑𩣫𩣵𩣺𩤊𩤙𩤲𩤸𩥄𩥇𩥉𩥑𩦠𩧆𩭙𩯁𩯳𩰀𩰹𩳤𩴵𩵦𩵩𩵹𩶁𩶘𩶰𩶱𩷰𩸃𩸄𩸡𩸦𩻗𩻬𩻮𩼶𩽇𩿅𩿤𩿪𪀖𪀦𪀾𪁈𪁖𪂆𪃍𪃏𪃒𪃧𪄆𪄕𪅂𪆷𪇳𪈼𪉸𪋿𪌭𪍠𪓰𪔵𪘀𪘯𪙏𪟖𪷓𫒡𫜦𰻞";

    private static boolean containsTraditionalChinese(CharSequence text) {
        if (text == null) return false;
        final int len = text.length();
        for (int i = 0; i < len; i++) {
            if (TRADITIONAL_CHINESE_CHARS.indexOf(text.charAt(i)) >= 0) return true;
        }
        return false;
    }

    public static String normalizeChineseLanguage(String lang, CharSequence text) {
        if (lang == null) {
            return null;
        }
        if ("zh".equals(lang) || "zh-cn".equals(lang) || "zh-hans".equals(lang) || "zh-hant".equals(lang) || "zh-tw".equals(lang) || "zh-hk".equals(lang)) {
            boolean traditional = "zh-hant".equals(lang) || "zh-tw".equals(lang) || "zh-hk".equals(lang)
                    || (!"zh-cn".equals(lang) && !"zh-hans".equals(lang) && containsTraditionalChinese(text));
            return traditional ? "zh-hant" : "zh-cn";
        }
        return lang;
    }

    public static boolean isSameLanguage(String from, CharSequence fromText, String to) {
        if (from == null || to == null) {
            return false;
        }
        String f = normalizeChineseLanguage(from, fromText);
        String t = normalizeChineseLanguage(to, null);
        return f != null && f.equals(t);
    }

    private static boolean isRestrictedCode(HashSet<String> set, String code) {
        if ("zh-hant".equals(code)) {
            return set.contains("zh") || set.contains("zh-tw") || set.contains("zh-hant") || set.contains("zh-hk");
        }
        if ("zh-cn".equals(code)) {
            return set.contains("zh") || set.contains("zh-cn") || set.contains("zh-hans");
        }
        return set.contains(code);
    }

    public static boolean isLanguageRestrictedForText(String lang, CharSequence text) {
        if (lang == null) {
            return false;
        }
        HashSet<String> set = RestrictedLanguagesSelectActivity.getRestrictedLanguages();
        if (set == null) {
            return false;
        }
        if (set.contains(lang)) {
            return true;
        }
        return isRestrictedCode(set, normalizeChineseLanguage(lang, text));
    }

    private boolean isLanguageRestricted(String lng) {
        if (getUserConfig().isPremium()) {
            return isLanguageRestrictedForText(lng, null);
        }
        try {
            return TextUtils.equals(LocaleController.getInstance().getCurrentLocaleInfo().pluralLangCode, lng);
        } catch (Exception ignore) {
            return false;
        }
    }

    private void loadTranslatingDialogsCached() {
        String translatingDialogsCache = messagesController.getMainSettings().getString("translating_dialog_languages2", null);
        if (translatingDialogsCache == null) {
            return;
        }
        String[] dialogs = translatingDialogsCache.split(";");

        for (int i = 0; i < dialogs.length; ++i) {
            String[] keyval = dialogs[i].split("=");
            if (keyval.length < 2) {
                continue;
            }
            long did = Long.parseLong(keyval[0]);
            String[] langs = keyval[1].split(">");
            if (langs.length != 2) {
                continue;
            }
            String from = langs[0], to = langs[1];
            boolean disabled = false;
            if (to.length() > 0 && to.charAt(to.length() - 1) == '!') {
                disabled = true;
                to = to.substring(0, to.length() - 1);
            }
            if ("null".equals(from)) from = null;
            if ("null".equals(to)) to = null;
            if (from != null) {
                detectedDialogLanguage.put(did, from);
                if (!isLanguageRestricted(from)) {
                    translatingDialogs.put(did, !disabled);
                    translatableDialogs.add(did);
                }
                if (to != null) {
                    translateDialogLanguage.put(did, to);
                }
            }
        }

        Set<String> hidden = messagesController.getMainSettings().getStringSet("hidden_translation_at", null);
        if (hidden != null) {
            Iterator<String> i = hidden.iterator();
            while (i.hasNext()) {
                try {
                    hideTranslateDialogs.add(Long.parseLong(i.next()));
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        }
    }

    private void saveTranslatingDialogsCache() {
        StringBuilder langset = new StringBuilder();

        boolean first = true;
        for (int i = 0; i < translatingDialogs.size(); ++i) {
            try {
                final long did = translatingDialogs.keyAt(i);
                if (!first) {
                    langset.append(";");
                }
                if (first) {
                    first = false;
                }
                String lang = detectedDialogLanguage.get(did);
                if (lang == null) {
                    lang = "null";
                }
                String tolang = getDialogTranslateTo(did);
                if (tolang == null) {
                    tolang = "null";
                }
                langset.append(did).append("=").append(lang).append(">").append(tolang);
                if (!translatingDialogs.valueAt(i)) {
                    langset.append("!");
                }
            } catch (Exception e) {}
        }

        Set<String> hidden = new HashSet<>();
        Iterator<Long> i = hideTranslateDialogs.iterator();
        while (i.hasNext()) {
            try {
                hidden.add("" + i.next());
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        MessagesController.getMainSettings(currentAccount).edit().putString("translating_dialog_languages2", langset.toString()).putStringSet("hidden_translation_at", hidden).apply();
    }

    private void resetTranslatingDialogsCache() {
        MessagesController.getMainSettings(currentAccount).edit().remove("translating_dialog_languages2").remove("hidden_translation_at").apply();
    }

    private final HashSet<StoryKey> detectingStories = new HashSet<>();
    private final HashSet<StoryKey> translatingStories = new HashSet<>();

    // ensure dialogId in storyItem is valid
    public void detectStoryLanguage(TL_stories.StoryItem storyItem) {
        if (storyItem == null || storyItem.detectedLng != null || storyItem.caption == null || storyItem.caption.length() == 0 || !LanguageDetector.hasSupport()) {
            return;
        }

        final StoryKey key = new StoryKey(storyItem);
        if (detectingStories.contains(key)) {
            return;
        }
        detectingStories.add(key);

        LanguageDetector.detectLanguage(storyItem.caption, lng -> AndroidUtilities.runOnUIThread(() -> {
            storyItem.detectedLng = lng;
            getMessagesController().getStoriesController().getStoriesStorage().putStoryInternal(storyItem.dialogId, storyItem);
            detectingStories.remove(key);
        }), err -> AndroidUtilities.runOnUIThread(() -> {
            storyItem.detectedLng = UNKNOWN_LANGUAGE;
            getMessagesController().getStoriesController().getStoriesStorage().putStoryInternal(storyItem.dialogId, storyItem);
            detectingStories.remove(key);
        }));
    }

    public boolean canTranslateStory(TL_stories.StoryItem storyItem) {
        return storyItem != null && !TextUtils.isEmpty(storyItem.caption) && !Emoji.fullyConsistsOfEmojis(storyItem.caption) && (
            storyItem.detectedLng == null && storyItem.translatedText != null && TextUtils.equals(storyItem.translatedLng, TranslateAlert2.getToLanguage()) ||
            storyItem.detectedLng != null && !isLanguageRestricted(storyItem.detectedLng)
        );
    }

    public void translateStory(TL_stories.StoryItem storyItem, Runnable done) {
        if (storyItem == null) {
            return;
        }

        final StoryKey key = new StoryKey(storyItem);

        String toLang = TranslateAlert2.getToLanguage();

        if (storyItem.translatedText != null && TextUtils.equals(storyItem.translatedLng, toLang)) {
            if (done != null) {
                done.run();
            }
            return;
        }
        if (translatingStories.contains(key)) {
            if (done != null) {
                done.run();
            }
            return;
        }

        translatingStories.add(key);

        final TLMethod_messages_translateText req = new TLMethod_messages_translateText();
        req.flags |= 2;
        final TLRPC.TL_textWithEntities text = new TLRPC.TL_textWithEntities();
        text.text = storyItem.caption;
        text.entities = storyItem.entities;
        req.text.add(text);
        req.to_lang = normalizeLanguage(toLang);
        getConnectionsManager().sendRequest(req, (res, err) -> {
            if (res instanceof TLGen_messages_TranslatedText) {
                ArrayList<TLRPC.TL_textWithEntities> result = ((TLGen_messages_TranslatedText) res).result;
                if (result.size() <= 0) {
                    AndroidUtilities.runOnUIThread(() -> {
                        storyItem.translatedLng = toLang;
                        storyItem.translatedText = null;
                        getMessagesController().getStoriesController().getStoriesStorage().putStoryInternal(storyItem.dialogId, storyItem);
                        translatingStories.remove(key);
                        if (done != null) {
                            done.run();
                        }
                    });
                    return;
                }
                final TLRPC.TL_textWithEntities textWithEntities = result.get(0);
                AndroidUtilities.runOnUIThread(() -> {
                    storyItem.translatedLng = toLang;
                    storyItem.translatedText = TranslateAlert2.preprocess(text, textWithEntities);
                    getMessagesController().getStoriesController().getStoriesStorage().putStoryInternal(storyItem.dialogId, storyItem);
                    translatingStories.remove(key);
                    if (done != null) {
                        done.run();
                    }
                });
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    storyItem.translatedLng = toLang;
                    storyItem.translatedText = null;
                    getMessagesController().getStoriesController().getStoriesStorage().putStoryInternal(storyItem.dialogId, storyItem);
                    translatingStories.remove(key);
                    if (done != null) {
                        done.run();
                    }
                });
            }
        });
    }

    public boolean isTranslatingStory(TL_stories.StoryItem storyItem) {
        if (storyItem == null) {
            return false;
        }
        return translatingStories.contains(new StoryKey(storyItem));
    }

    private static class StoryKey {
        public long dialogId;
        public int storyId;

        public StoryKey(TL_stories.StoryItem storyItem) {
            dialogId = storyItem.dialogId;
            storyId = storyItem.id;
        }
    }

    private final HashSet<MessageKey> detectingPhotos = new HashSet<>();
    private final HashSet<MessageKey> translatingPhotos = new HashSet<>();

    public void detectPhotoLanguage(MessageObject messageObject, Utilities.Callback<String> done) {
        if (messageObject == null || messageObject.messageOwner == null || !LanguageDetector.hasSupport() || TextUtils.isEmpty(messageObject.messageOwner.message)) {
            return;
        }
        if (!TextUtils.isEmpty(messageObject.messageOwner.originalLanguage)) {
            if (done != null) {
                done.run(messageObject.messageOwner.originalLanguage);
            }
            return;
        }

        MessageKey key = new MessageKey(messageObject);
        if (detectingPhotos.contains(key)) {
            return;
        }
        detectingPhotos.add(key);

        LanguageDetector.detectLanguage(messageObject.messageOwner.message, lng -> AndroidUtilities.runOnUIThread(() -> {
            messageObject.messageOwner.originalLanguage = lng;
            getMessagesStorage().updateMessageCustomParams(key.dialogId, messageObject.messageOwner);
            detectingPhotos.remove(key);
            if (done != null) {
                done.run(lng);
            }
        }), err -> AndroidUtilities.runOnUIThread(() -> {
            messageObject.messageOwner.originalLanguage = UNKNOWN_LANGUAGE;
            getMessagesStorage().updateMessageCustomParams(key.dialogId, messageObject.messageOwner);
            detectingPhotos.remove(key);
            if (done != null) {
                done.run(UNKNOWN_LANGUAGE);
            }
        }));
    }

    public boolean canTranslatePhoto(MessageObject messageObject, String detectedLanguage) {
        if (messageObject != null && messageObject.messageOwner != null && messageObject.messageOwner.originalLanguage != null) {
            detectedLanguage = messageObject.messageOwner.originalLanguage;
        }
        return messageObject != null && messageObject.messageOwner != null && !TextUtils.isEmpty(messageObject.messageOwner.message) && (
            detectedLanguage == null && messageObject.messageOwner.translatedText != null && TextUtils.equals(messageObject.messageOwner.translatedToLanguage, TranslateAlert2.getToLanguage()) ||
            detectedLanguage != null && !isLanguageRestricted(messageObject.messageOwner.originalLanguage)
        ) && !messageObject.translated;
    }

    public void translatePhoto(MessageObject messageObject, Runnable done) {
        if (messageObject == null || messageObject.messageOwner == null) {
            return;
        }

        final MessageKey key = new MessageKey(messageObject);

        String toLang = TranslateAlert2.getToLanguage();

        if (messageObject.messageOwner.translatedText != null && TextUtils.equals(messageObject.messageOwner.translatedToLanguage, toLang)) {
            if (done != null) {
                done.run();
            }
            return;
        }
        if (translatingPhotos.contains(key)) {
            if (done != null) {
                done.run();
            }
            return;
        }

        translatingPhotos.add(key);

        final TLMethod_messages_translateText req = new TLMethod_messages_translateText();
        req.flags |= 2;
        final TLRPC.TL_textWithEntities text = new TLRPC.TL_textWithEntities();
        text.text = messageObject.messageOwner.message;
        text.entities = messageObject.messageOwner.entities;
        if (text.entities == null) {
            text.entities = new ArrayList<>();
        }
        req.text.add(text);
        req.to_lang = normalizeLanguage(toLang);
        final long start = System.currentTimeMillis();
        getConnectionsManager().sendRequest(req, (res, err) -> {
            if (res instanceof TLGen_messages_TranslatedText) {
                ArrayList<TLRPC.TL_textWithEntities> result = ((TLGen_messages_TranslatedText) res).result;
                if (result.size() <= 0) {
                    AndroidUtilities.runOnUIThread(() -> {
                        messageObject.messageOwner.translatedToLanguage = toLang;
                        messageObject.messageOwner.translatedText = null;
                        getMessagesStorage().updateMessageCustomParams(key.dialogId, messageObject.messageOwner);
                        translatingPhotos.remove(key);
                        if (done != null) {
                            AndroidUtilities.runOnUIThread(done, Math.max(0, 400L - (System.currentTimeMillis() - start)));
                        }
                    });
                    return;
                }
                final TLRPC.TL_textWithEntities textWithEntities = result.get(0);
                AndroidUtilities.runOnUIThread(() -> {
                    messageObject.messageOwner.translatedToLanguage = toLang;
                    messageObject.messageOwner.translatedText = TranslateAlert2.preprocess(text, textWithEntities);
                    getMessagesStorage().updateMessageCustomParams(key.dialogId, messageObject.messageOwner);
                    translatingPhotos.remove(key);
                    if (done != null) {
                        AndroidUtilities.runOnUIThread(done, Math.max(0, 400L - (System.currentTimeMillis() - start)));
                    }
                });
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    messageObject.messageOwner.translatedToLanguage = toLang;
                    messageObject.messageOwner.translatedText = null;
                    getMessagesStorage().updateMessageCustomParams(key.dialogId, messageObject.messageOwner);
                    translatingPhotos.remove(key);
                    if (done != null) {
                        AndroidUtilities.runOnUIThread(done, Math.max(0, 400L - (System.currentTimeMillis() - start)));
                    }
                });
            }
        });
    }

    public static String normalizeLanguage(String lng) {
        if (lng == null) return null;
        if (lng.contains("_")) {
            final String[] parts = lng.split("_", 2);
            return parts[0].toLowerCase() + "-" + parts[1].toUpperCase();
        } else if (lng.contains("-")) {
            final String[] parts = lng.split("-", 2);
            return parts[0].toLowerCase() + "-" + parts[1].toUpperCase();
        }
        return lng;
    }

    private static class MessageKey {
        public long dialogId;
        public int id;

        public MessageKey(MessageObject msg) {
            dialogId = msg.getDialogId();
            id = msg.getId();
        }
    }

    public static class PollText extends TLObject {
        public static final int constructor = 0x24953ab8;

        public TLRPC.TL_textWithEntities question;
        public ArrayList<TLRPC.PollAnswer> answers = new ArrayList<>();
        public TLRPC.TL_textWithEntities solution;

        public static PollText TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final PollText result = PollText.constructor != constructor ? null : new PollText();
            return TLdeserialize(PollText.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            int flags = stream.readInt32(exception);
            if ((flags & 1) != 0) {
                question = TLRPC.TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
            if ((flags & 2) != 0) {
                answers = Vector.deserialize(stream, TLRPC.PollAnswer::TLdeserialize, exception);
            }
            if ((flags & 4) != 0) {
                solution = TLRPC.TL_textWithEntities.TLdeserialize(stream, stream.readInt32(exception), exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            int flags = 0;
            if (question != null) {
                flags |= 1;
            }
            if (answers != null && !answers.isEmpty()) {
                flags |= 2;
            }
            if (solution != null) {
                flags |= 4;
            }
            stream.writeInt32(flags);
            if ((flags & 1) != 0) {
                question.serializeToStream(stream);
            }
            if ((flags & 2) != 0) {
                Vector.serialize(stream, answers);
            }
            if ((flags & 4) != 0) {
                solution.serializeToStream(stream);
            }
        }

        public int length() {
            int length = 0;
            if (question != null) {
                length += question.text.length();
            }
            for (int i = 0; i < answers.size(); ++i) {
                length += answers.get(i).text.text.length();
            }
            if (solution != null) {
                length += solution.text.length();
            }
            return length;
        }


        public static PollText fromMessage(MessageObject messageObject) {
            final TLRPC.MessageMedia media = MessageObject.getMedia(messageObject);
            if (media instanceof TLRPC.TL_messageMediaPoll) {
                return PollText.fromPoll((TLRPC.TL_messageMediaPoll) media);
            }
            return null;
        }

        public static PollText fromPoll(TLRPC.TL_messageMediaPoll mediaPoll) {
            final TLGen_Poll poll = mediaPoll.poll;
            final PollText pollText = new PollText();
            pollText.question = poll.question;
            for (int i = 0; i < poll.answers.size(); ++i) {
                TLRPC.PollAnswer answer = poll.answers.get(i);
                TLRPC.TL_pollAnswer answerText = new TLRPC.TL_pollAnswer();
                answerText.text = answer.text;
                answerText.option = answer.option;
                pollText.answers.add(answerText);
            }
            if (mediaPoll.results != null && !TextUtils.isEmpty(mediaPoll.results.solution)) {
                pollText.solution = new TLRPC.TL_textWithEntities();
                pollText.solution.text = mediaPoll.results.solution;
                pollText.solution.entities = mediaPoll.results.solution_entities;
            }
            return pollText;
        }

        public static boolean isFullyTranslated(MessageObject messageObject, PollText b) {
            final TLRPC.MessageMedia media = MessageObject.getMedia(messageObject);
            final TLRPC.TL_messageMediaPoll poll;
            if (media instanceof TLRPC.TL_messageMediaPoll) {
                poll = (TLRPC.TL_messageMediaPoll) media;
            } else {
                return true;
            }
            if (poll.poll == null) {
                return true;
            }

            if ((poll.poll.question != null) != (b.question != null)) return false;
            if ((poll.results != null && poll.results.solution != null) != (b.solution != null)) return false;

            if (poll.poll.answers.size() != b.answers.size()) return false;

            return true;
        }
    }

//    private static DispatchQueue checkProgressQueue;
//    public static Runnable trackDownloadingProgress(String lng, Utilities.Callback<Float> onProgress) {
//        TranslateRemoteModel model = new TranslateRemoteModel.Builder(lng).build();
//        boolean[] loading = new boolean[1];
//        loading[0] = true;
//        Runnable[] checkProgress = new Runnable[1];
//        tryGetModelDownloadId(model, 0, downloadId -> {
//            if (!loading[0] || downloadId == null) {
//                return;
//            }
//            if (checkProgressQueue == null) {
//                checkProgressQueue = new DispatchQueue("translationModelsProgressCheck");
//            }
//
//            DownloadManager downloadManager = (DownloadManager) ApplicationLoader.applicationContext.getSystemService(Context.DOWNLOAD_SERVICE);
//            DownloadManager.Query query = new DownloadManager.Query();
//            query.setFilterById(downloadId);
//            (checkProgress[0] = () -> {
//                try {
//                    Cursor cursor = downloadManager.query(query);
//                    if (cursor.moveToFirst()) {
//                        int sizeIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
//                        int downloadedIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
//                        long size = cursor.getInt(sizeIndex);
//                        long downloaded = cursor.getInt(downloadedIndex);
//                        FileLog.d("[mlkit] downloading " + lng + " model: " + ((float) (downloaded) / size * 100f) + "% (" + downloaded + "/" + size + ")");
//                        if (size != -1) {
//                            AndroidUtilities.runOnUIThread(() -> {
//                                onProgress.run((float) downloaded / size);
//                            });
//                        }
//                    }
//                    cursor.close();
//                    if (checkProgress[0] != null) {
//                        checkProgressQueue.postRunnable(checkProgress[0], 120);
//                    }
//                } catch (Exception e) {
//                    FileLog.e("[mlkit] failed to get percent", e);
//                }
//            }).run();
//        });
//        return () -> {
//            loading[0] = false;
//        };
//    }

//    private static void tryGetModelDownloadId(TranslateRemoteModel model, int tried, Utilities.Callback<Long> onDownloadId) {
//        if (onDownloadId == null || tried >= 5) {
//            return;
//        }
//        try {
//            Long downloadId = SharedPrefManager.getInstance(MlKitContext.getInstance()).getDownloadingModelId(model);
//            if (downloadId != null) {
//                onDownloadId.run(downloadId);
//                return;
//            }
//        } catch (Exception e) {
//            FileLog.e("[mlkit] failed to get model download id", e);
//        }
//        AndroidUtilities.runOnUIThread(
//            () -> tryGetModelDownloadId(model, tried + 1, onDownloadId),
//            25
//        );
//    }
//
//    private final ArrayList<String> downloadingModels = new ArrayList<>();
//    private final ArrayList<Float> downloadingModelsPercent = new ArrayList<>();
//    private final ArrayList<Runnable> cancelTrackingDownloadingModels = new ArrayList<>();
//
//    private Bulletin downloadingModelsBulletin;
//    private BaseFragment bulletinFragment;
//
//    private void checkModelInstalled(String lng, Runnable done) {
//        RemoteModelManager.getInstance()
//            .isModelDownloaded(new TranslateRemoteModel.Builder(lng).build())
//            .addOnSuccessListener(downloaded -> {
//                FileLog.d("[mlkit] isModelDownloaded " + lng + " = " + downloaded);
//                if (!downloaded) {
//                    trackModelDownloading(lng);
//                }
//                AndroidUtilities.runOnUIThread(done);
//            })
//            .addOnFailureListener(e -> {
//                FileLog.e("[mlkit] isModelDownloaded " + lng + " failed", e);
//                AndroidUtilities.runOnUIThread(done);
//            });
//    }
//
//    private void trackModelDownloading(String lng) {
//        final int index = downloadingModels.indexOf(lng);
//        if (index >= 0) return;
//
//        downloadingModels.add(lng);
//        downloadingModelsPercent.add(0.0f);
//        cancelTrackingDownloadingModels.add(trackDownloadingProgress(lng, percent -> {
//            final int index2 = downloadingModels.indexOf(lng);
//            if (index2 >= 0) {
//                downloadingModelsPercent.set(index2, percent);
//                updateDownloadingModelsBulletin();
//            }
//        }));
//    }
//
//    private void forceModelInstalled(String lng) {
//        final int index = downloadingModels.indexOf(lng);
//        if (index < 0) return;
//
//        downloadingModels.remove(index);
//        downloadingModelsPercent.remove(index);
//        cancelTrackingDownloadingModels.remove(index).run();
//
//        updateDownloadingModelsBulletin();
//    }
//
//    public void clearDownloadingModels() {
//        if (downloadingModels.isEmpty()) return;
//
//        for (int i = 0; i < cancelTrackingDownloadingModels.size(); ++i) {
//            cancelTrackingDownloadingModels.get(i).run();
//        }
//        downloadingModels.clear();
//        downloadingModelsPercent.clear();
//
//        updateDownloadingModelsBulletin();
//    }
//
//    private void updateDownloadingModelsBulletin() {
//        final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
//        if (!(lastFragment instanceof ChatActivity) || downloadingModels.isEmpty()) {
//            if (downloadingModelsBulletin != null) {
//                downloadingModelsBulletin.hide();
//            }
//            downloadingModelsBulletin = null;
//            bulletinFragment = null;
//            return;
//        }
//
//        float total = 0.0f;
//        for (int i = 0; i < downloadingModelsPercent.size(); ++i) {
//            total += downloadingModelsPercent.get(i);
//        }
//
//        final ChatActivity chatActivity = ((ChatActivity) lastFragment);
//        if (downloadingModelsBulletin != null && chatActivity != bulletinFragment) {
//            downloadingModelsBulletin.hide();
//            downloadingModelsBulletin = null;
//            bulletinFragment = null;
//        }
//
//        if (!isTranslatingDialog(chatActivity.getDialogId())) {
//            if (downloadingModelsBulletin != null) {
//                downloadingModelsBulletin.hide();
//            }
//            downloadingModelsBulletin = null;
//            bulletinFragment = null;
//            return;
//        }
//
//        final ArrayList<String> languages = new ArrayList<>();
//        for (int i = 0; i < downloadingModels.size(); ++i) {
//            languages.add(TranslateAlert2.languageName(downloadingModels.get(i)));
//        }
//
//        final String title = LocaleController.getString(R.string.DownloadingTranslationModelsTitle);
//        final String subtitle = LocaleController.formatPluralString(
//            "DownloadingTranslationModelsText",
//            languages.size(),
//            languages.size() == 2 ?
//                LocaleController.formatString(R.string.DownloadingTranslationModelsTextAnd, languages.get(0), languages.get(1)) :
//                TextUtils.join(", ", languages)
//        );
//        final float percent = !downloadingModelsPercent.isEmpty() ? total / downloadingModelsPercent.size() : 1.0f;
//
//        if (downloadingModelsBulletin == null) {
//            final Bulletin.ProgressTwoLineAnimatedTitleLottieLayout layout = new Bulletin.ProgressTwoLineAnimatedTitleLottieLayout(chatActivity.getContext(), chatActivity.getResourceProvider());
//            layout.setAnimation(R.raw.msg_translate, 36, 36);
//            downloadingModelsBulletin =
//                BulletinFactory.of(bulletinFragment = chatActivity)
//                    .create(layout, Bulletin.DURATION_LONG);
//            downloadingModelsBulletin.setCanHide(false);
//            downloadingModelsBulletin.setCanHideOnShow = false;
//            downloadingModelsBulletin.show(true);
//        }
//
//        final Bulletin.ProgressTwoLineAnimatedTitleLottieLayout layout = (Bulletin.ProgressTwoLineAnimatedTitleLottieLayout) downloadingModelsBulletin.getLayout();
//        layout.titleTextView.setText(title);
//        layout.subtitleTextView.setText(subtitle);
//        layout.setProgress(percent);
//    }
}
