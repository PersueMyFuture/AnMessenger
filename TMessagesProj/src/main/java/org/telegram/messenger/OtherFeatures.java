package org.telegram.messenger;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import org.telegram.ui.Components.BulletinFactory;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.Calendar;

// Extra toggles exposed in "其他功能" settings page: DND schedule, transfer speed display, stories touch.
public class OtherFeatures {

    public static final int MODE_SILENT = 0;
    public static final int MODE_DEFER = 1;

    public static final String KEY_DND_ENABLED = "other_dnd_enabled";
    public static final String KEY_DND_MANUAL = "other_dnd_manual";
    public static final String KEY_DND_START = "other_dnd_start";
    public static final String KEY_DND_END = "other_dnd_end";
    public static final String KEY_DND_MODE = "other_dnd_mode";
    public static final String KEY_DND_PENDING = "other_dnd_pending";
    public static final String KEY_DND_PERIOD_START = "other_dnd_period_start";
    public static final String KEY_SHOW_SPEED = "other_show_speed";
    public static final String KEY_STORIES_TOUCH = "other_stories_touch";
    public static final String KEY_SHOW_SEND_AS = "other_show_send_as";
    public static final String KEY_REMINDERS = "other_reminders";
    public static final String KEY_DND_WHITELIST = "other_dnd_whitelist";
    public static final String KEY_HASHTAG_IN_CHAT = "other_hashtag_in_chat";
    public static final String KEY_GIF_VIDEO_UI = "other_gif_video_ui";
    public static final String KEY_MX_PLAYER_GESTURES = "other_mx_player_gestures";
    public static final String KEY_HIDE_MEDIA_NAV = "other_hide_media_nav";
    public static final String KEY_DOWNLOAD_BUILTIN_PLAYER = "other_download_builtin_player";
    public static final String KEY_PULL_DOWN_NEXT = "other_pull_down_next";
    public static final String KEY_DISABLE_UNARCHIVE_SWIPE = "other_disable_unarchive_swipe";
    public static final String KEY_READ_TIME = "other_read_time";
    public static final String KEY_DND_LAST_NOTIFIED_STATE = "other_dnd_last_notified_state";
    public static final String KEY_BUBBLE_AVATARS = "other_bubble_avatars";
    public static final String KEY_DOUBLE_TAP_FULL_TEXT = "other_double_tap_full_text";
    public static final String KEY_ONLINE_DOT = "other_online_dot";
    public static final String KEY_HIDE_REACTIONS = "other_hide_reactions";
    public static final String KEY_ALWAYS_SHOW_PAGEDOWN = "other_always_show_pagedown";
    public static final String KEY_CONFIRM_OPEN_LINK = "other_confirm_open_link";
    public static final String KEY_HIDE_PREMIUM_PROFILE = "other_hide_premium_profile";
    public static final String KEY_SEND_ERROR_DIALOG = "other_send_error_dialog";
    public static final String KEY_STORY_DATE_IN_LIST = "other_story_date_in_list";
    public static final String KEY_MEDIA_LIST_DATE = "other_media_list_date";
    public static final String KEY_HIDE_PROFILE_STORIES = "other_hide_profile_stories";
    public static final String KEY_STORIES_NO_BACKGROUND = "other_stories_no_background";
    public static final String KEY_HIDE_NAME_BADGES = "other_hide_name_badges";
    public static final String KEY_HIDE_PROFILE_COLLECTIBLE_STATUS = "other_hide_profile_collectible_status";
    public static final String KEY_HIDE_PROFILE_PREMIUM_COLORS = "other_hide_profile_premium_colors";
    public static final String KEY_HIDE_PROFILE_BACKGROUND_EMOJI = "other_hide_profile_background_emoji";
    public static final String KEY_HIDE_PROFILE_GIFTS = "other_hide_profile_gifts";
    public static final String KEY_HIDE_PROFILE_TON_BALANCE = "other_hide_profile_ton_balance";
    public static final String KEY_HIDE_PROFILE_MUSIC = "other_hide_profile_music";
    public static final String KEY_HIDE_CHATLIST_HOT_BANNER = "other_hide_chatlist_hot_banner";
    public static final String KEY_HIDE_PROFILE_ACTIVITY_RATING = "other_hide_profile_activity_rating";
    public static final String KEY_HIDE_PROFILE_BUSINESS_HOURS = "other_hide_profile_business_hours";
    public static final String KEY_HIDE_PROFILE_BIRTHDAY = "other_hide_profile_birthday";
    public static final String KEY_HIDE_PROFILE_LOCATION = "other_hide_profile_location";
    public static final String KEY_HIDE_PROFILE_PERSONAL_CHANNEL = "other_hide_profile_personal_channel";
    public static final String KEY_HIDE_PROFILE_AFFILIATE = "other_hide_profile_affiliate";
    public static final String KEY_HIDE_PROFILE_COMMUNITY = "other_hide_profile_community";
    public static final String KEY_FAST_SCROLLBAR = "other_fast_scrollbar";
    public static final String KEY_VIDEO_PREVIEW_QUALITY = "other_video_preview_quality";
    public static final String KEY_VIDEO_DOWNLOAD_QUALITY = "other_video_download_quality";
    public static final String KEY_SHOW_WATERMARK = "other_show_watermark";
    public static final String KEY_HIDE_CHANNEL_FORWARD_ARROW = "other_hide_channel_forward_arrow";
    public static final String KEY_HIDE_CHANNEL_FORWARD_QUICK_SHARE = "other_hide_channel_forward_quick_share";
    public static final String KEY_CHANNEL_JOIN_BUTTON = "other_channel_join_button";
    public static final String KEY_VKUI_ICONS = "other_vkui_icons";
    public static final String KEY_FORWARD_MENU_HALFSCREEN = "other_forward_menu_halfscreen";
    public static final String KEY_FORWARD_ARROW_FULLSCREEN = "other_forward_arrow_fullscreen";
    public static final String KEY_SHOW_ALL_FORWARD_ARROW = "other_show_all_forward_arrow";
    public static final String KEY_SHOW_PROXY_BUTTON = "other_show_proxy_button";
    public static final String KEY_CHAT_LIST_TYPE_ICONS = "other_chat_list_type_icons";
    public static final String KEY_CHAT_SHARED_ISLAND = "other_chat_shared_island";
    public static final String KEY_HIDE_FORWARD_DELETED = "other_hide_forward_deleted";
    public static final String KEY_HIDE_PROFILE_USERNAMES = "other_hide_profile_usernames";
    public static final String KEY_RICH_TOGGLE = "other_rich_toggle";
    public static final String KEY_SHOW_LINK_PREVIEW = "other_show_link_preview";

    private static final String DND_SUMMARY_CHANNEL = "other_dnd_summary";
    private static final int DND_SUMMARY_ID = 0x6f6e;

    private static Handler handler;
    private static boolean started;
    private static boolean lastDndActiveState;
    private static boolean dndActiveStateInitialized;

    public static SharedPreferences prefs() {
        return prefs(UserConfig.selectedAccount);
    }

    public static SharedPreferences prefs(int account) {
        return MessagesController.getMainSettings(account >= 0 ? account : UserConfig.selectedAccount);
    }

    public static boolean isDndEnabled() {
        return isDndEnabled(UserConfig.selectedAccount);
    }

    public static boolean isDndEnabled(int account) {
        return prefs(account).getBoolean(KEY_DND_ENABLED, false);
    }

    public static void setDndEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_DND_ENABLED, value).apply();
        checkDndStateChanged();
    }

    public static int getDndStart() {
        return getDndStart(UserConfig.selectedAccount);
    }

    public static int getDndStart(int account) {
        return prefs(account).getInt(KEY_DND_START, 23 * 60);
    }

    public static void setDndStart(int minutes) {
        prefs().edit().putInt(KEY_DND_START, minutes).apply();
        checkDndStateChanged();
    }

    public static int getDndEnd() {
        return getDndEnd(UserConfig.selectedAccount);
    }

    public static int getDndEnd(int account) {
        return prefs(account).getInt(KEY_DND_END, 7 * 60);
    }

    public static void setDndEnd(int minutes) {
        prefs().edit().putInt(KEY_DND_END, minutes).apply();
        checkDndStateChanged();
    }

    public static int getDndMode() {
        return getDndMode(UserConfig.selectedAccount);
    }

    public static int getDndMode(int account) {
        return prefs(account).getInt(KEY_DND_MODE, MODE_SILENT);
    }

    public static void setDndMode(int mode) {
        prefs().edit().putInt(KEY_DND_MODE, mode).apply();
    }

    public static int getPendingCount() {
        return getPendingCount(UserConfig.selectedAccount);
    }

    public static int getPendingCount(int account) {
        return prefs(account).getInt(KEY_DND_PENDING, 0);
    }

    public static void setPendingCount(int count) {
        setPendingCount(UserConfig.selectedAccount, count);
    }

    public static void setPendingCount(int account, int count) {
        prefs(account).edit().putInt(KEY_DND_PENDING, count).apply();
    }

    public static int currentMinuteOfDay() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    public static boolean isDndManual() {
        return isDndManual(UserConfig.selectedAccount);
    }

    public static boolean isDndManual(int account) {
        return prefs(account).getBoolean(KEY_DND_MANUAL, false);
    }

    public static void setDndManual(boolean value) {
        prefs().edit().putBoolean(KEY_DND_MANUAL, value).apply();
        checkDndStateChanged();
    }

    public static int nowMinute() {
        return currentMinuteOfDay();
    }

    public static boolean isDndActiveNow() {
        return isDndActiveNow(UserConfig.selectedAccount);
    }

    public static boolean isDndActiveNow(int account) {
        return isDndManual(account) || isActive(currentMinuteOfDay(), account);
    }

    public static boolean isDndActive() {
        return isActive(currentMinuteOfDay());
    }

    public static boolean isActive(int minute) {
        return isActive(minute, UserConfig.selectedAccount);
    }

    public static boolean isActive(int minute, int account) {
        if (!isDndEnabled(account)) {
            return false;
        }
        int start = getDndStart(account);
        int end = getDndEnd(account);
        if (start == end) {
            return false;
        }
        if (start < end) {
            return minute >= start && minute < end;
        }
        return minute >= start || minute < end;
    }

    public static boolean isDndWhitelisted(long dialogId) {
        return isDndWhitelisted(dialogId, UserConfig.selectedAccount);
    }

    public static boolean isDndWhitelisted(long dialogId, int account) {
        String list = prefs(account).getString(KEY_DND_WHITELIST, "");
        if (list.isEmpty()) {
            return false;
        }
        for (String part : list.split(",")) {
            try {
                if (Long.parseLong(part) == dialogId) {
                    return true;
                }
            } catch (NumberFormatException ignore) {
            }
        }
        return false;
    }

    public static void setDndWhitelisted(long dialogId, boolean whitelisted) {
        StringBuilder sb = new StringBuilder();
        String list = prefs().getString(KEY_DND_WHITELIST, "");
        if (!list.isEmpty()) {
            for (String part : list.split(",")) {
                try {
                    long id = Long.parseLong(part);
                    if (id != dialogId) {
                        if (sb.length() > 0) sb.append(',');
                        sb.append(id);
                    }
                } catch (NumberFormatException ignore) {
                }
            }
        }
        if (whitelisted) {
            if (sb.length() > 0) sb.append(',');
            sb.append(dialogId);
        }
        prefs().edit().putString(KEY_DND_WHITELIST, sb.toString()).apply();
    }

    public static java.util.ArrayList<Long> getDndWhitelistIds() {
        return getDndWhitelistIds(UserConfig.selectedAccount);
    }

    public static java.util.ArrayList<Long> getDndWhitelistIds(int account) {
        java.util.ArrayList<Long> result = new java.util.ArrayList<>();
        String list = prefs(account).getString(KEY_DND_WHITELIST, "");
        if (list.isEmpty()) {
            return result;
        }
        for (String part : list.split(",")) {
            try {
                result.add(Long.parseLong(part));
            } catch (Exception ignore) {
            }
        }
        return result;
    }

    public static int getDndWhitelistCount() {
        return getDndWhitelistCount(UserConfig.selectedAccount);
    }

    public static int getDndWhitelistCount(int account) {
        String list = prefs(account).getString(KEY_DND_WHITELIST, "");
        if (list.isEmpty()) {
            return 0;
        }
        return list.split(",").length;
    }

    public static void clearDndWhitelist() {
        prefs().edit().remove(KEY_DND_WHITELIST).apply();
    }

    public static boolean isHashtagSearchInChat() {
        return prefs().getBoolean(KEY_HASHTAG_IN_CHAT, true);
    }

    public static void setHashtagSearchInChat(boolean value) {
        prefs().edit().putBoolean(KEY_HASHTAG_IN_CHAT, value).apply();
    }

    public static boolean isRemindersEnabled() {
        return prefs().getBoolean(KEY_REMINDERS, true);
    }

    public static void setRemindersEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_REMINDERS, value).apply();
    }

    public static boolean isShowSpeed() {
        return prefs().getBoolean(KEY_SHOW_SPEED, true);
    }

    public static void setShowSpeed(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_SPEED, value).apply();
    }

    public static boolean showSendAsButton() {
        return prefs().getBoolean(KEY_SHOW_SEND_AS, false);
    }

    public static void setShowSendAsButton(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_SEND_AS, value).apply();
    }

    public static boolean isStoriesTouch() {
        return prefs().getBoolean(KEY_STORIES_TOUCH, true);
    }

    public static boolean isDownloadBuiltinPlayer() {
        return prefs().getBoolean(KEY_DOWNLOAD_BUILTIN_PLAYER, true);
    }

    public static boolean isHideProfileStories() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_STORIES, false);
    }

    public static void setHideProfileStories(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_STORIES, value).apply();
    }

    public static boolean isStoriesNoBackground() {
        return prefs().getBoolean(KEY_STORIES_NO_BACKGROUND, false);
    }

    public static void setStoriesNoBackground(boolean value) {
        prefs().edit().putBoolean(KEY_STORIES_NO_BACKGROUND, value).apply();
    }

    public static boolean isHideNameBadges() {
        return prefs().getBoolean(KEY_HIDE_NAME_BADGES, false);
    }

    public static void setHideNameBadges(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_NAME_BADGES, value).apply();
    }

    public static void setDownloadBuiltinPlayer(boolean value) {
        prefs().edit().putBoolean(KEY_DOWNLOAD_BUILTIN_PLAYER, value).apply();
    }

    public static boolean isHideMediaNav() {
        return prefs().getBoolean(KEY_HIDE_MEDIA_NAV, false);
    }

    public static void setHideMediaNav(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_MEDIA_NAV, value).apply();
    }

    public static boolean isGifVideoUi() {
        return prefs().getBoolean(KEY_GIF_VIDEO_UI, true);
    }

    public static void setGifVideoUi(boolean value) {
        prefs().edit().putBoolean(KEY_GIF_VIDEO_UI, value).apply();
    }

    public static boolean isMxPlayerGestures() {
        return prefs().getBoolean(KEY_MX_PLAYER_GESTURES, true);
    }

    public static boolean isPullDownNext() {
        return prefs().getBoolean(KEY_PULL_DOWN_NEXT, true);
    }

    public static void setPullDownNext(boolean value) {
        prefs().edit().putBoolean(KEY_PULL_DOWN_NEXT, value).apply();
    }

    public static boolean isDisableUnarchiveSwipe() {
        return prefs().getBoolean(KEY_DISABLE_UNARCHIVE_SWIPE, false);
    }

    public static void setDisableUnarchiveSwipe(boolean value) {
        prefs().edit().putBoolean(KEY_DISABLE_UNARCHIVE_SWIPE, value).apply();
    }

    public static boolean isReadTimeEnabled() {
        return prefs().getBoolean(KEY_READ_TIME, false);
    }

    public static void setReadTimeEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_READ_TIME, value).apply();
    }

    public static void recordReadTime(int account, long dialogId, int maxId) {
        try {
            if (!isReadTimeEnabled() || maxId <= 0) return;
            String key = "other_read_times_" + account + "_" + dialogId;
            String value = prefs().getString(key, "");
            StringBuilder sb = new StringBuilder();
            String[] parts = value.split(";");
            int lastId = 0;
            int count = 0;
            ArrayList<String> entries = new ArrayList<>();
            for (String part : parts) {
                if (part.isEmpty()) continue;
                int sep = part.indexOf(':');
                if (sep <= 0) continue;
                int id = Integer.parseInt(part.substring(0, sep));
                if (id >= maxId) break;
                entries.add(part);
                lastId = id;
            }
            entries.add(maxId + ":" + System.currentTimeMillis());
            while (entries.size() > 60) entries.remove(0);
            for (int i = 0; i < entries.size(); i++) {
                if (i > 0) sb.append(';');
                sb.append(entries.get(i));
            }
            prefs().edit().putString(key, sb.toString()).apply();
            readTimeCache.remove(account + "_" + dialogId);
        } catch (Throwable ignore) {}
    }

    private static final java.util.HashMap<String, java.util.TreeMap<Integer, Long>> readTimeCache = new java.util.HashMap<>();

    public static long getReadTime(int account, long dialogId, int messageId) {
        try {
            if (!isReadTimeEnabled() || messageId <= 0) return 0;
            String key = account + "_" + dialogId;
            java.util.TreeMap<Integer, Long> map = readTimeCache.get(key);
            if (map == null) {
                map = new java.util.TreeMap<>();
                String value = prefs().getString("other_read_times_" + key, "");
                for (String part : value.split(";")) {
                    int sep = part.indexOf(':');
                    if (sep <= 0) continue;
                    try {
                        map.put(Integer.parseInt(part.substring(0, sep)), Long.parseLong(part.substring(sep + 1)));
                    } catch (Throwable ignore) {}
                }
                readTimeCache.put(key, map);
            }
            java.util.Map.Entry<Integer, Long> e = map.ceilingEntry(messageId);
            return e != null ? e.getValue() : 0;
        } catch (Throwable ignore) {}
        return 0;
    }

    public static void setMxPlayerGestures(boolean value) {
        prefs().edit().putBoolean(KEY_MX_PLAYER_GESTURES, value).apply();
    }

    public static void setStoriesTouch(boolean value) {
        prefs().edit().putBoolean(KEY_STORIES_TOUCH, value).apply();
    }

    private static int lastCountedDate;
    private static int lastCountedId;

    public static long getDndPeriodStart() {
        return prefs().getLong(KEY_DND_PERIOD_START, 0L);
    }

    public static void setDndPeriodStart(long value) {
        prefs().edit().putLong(KEY_DND_PERIOD_START, value).apply();
    }

    public static void countDeferredPush(int date, int id) {
        countDeferredPush(date, id, UserConfig.selectedAccount);
    }

    public static void countDeferredPush(int date, int id, int account) {
        long start = getDndPeriodStart();
        if (start > 0 && date < start) {
            return;
        }
        if (date < lastCountedDate || (date == lastCountedDate && id <= lastCountedId)) {
            return;
        }
        lastCountedDate = date;
        lastCountedId = id;
        setPendingCount(account, Math.min(999, getPendingCount(account) + 1));
    }

    public static void init(Context context) {
        if (started) {
            return;
        }
        started = true;
        handler = new Handler(Looper.getMainLooper());
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    tick();
                } catch (Throwable ignore) {
                }
                handler.postDelayed(this, 60_000);
            }
        }, 10_000);
    }

    private static void showDndBulletin(String text) {
        try {
            if (!LaunchActivity.isActive) return;
            BulletinFactory.global().createSimpleBulletin(R.raw.contact_check, text).show();
        } catch (Throwable ignore) {
        }
    }

    public static void showDndForegroundStatus() {
        boolean active = isDndActiveNow();
        lastDndActiveState = active;
        dndActiveStateInitialized = true;
        SharedPreferences p = prefs();
        int stored = p.getInt(KEY_DND_LAST_NOTIFIED_STATE, -1);
        int now = active ? 1 : 0;
        if (stored != now) {
            p.edit().putInt(KEY_DND_LAST_NOTIFIED_STATE, now).apply();
            showDndBulletin(active ? "当前在免打扰时段内" : "当前不在免打扰时段内");
        }
    }

    public static void checkDndStateChanged() {
        boolean active = isDndActiveNow();
        if (!dndActiveStateInitialized) {
            lastDndActiveState = active;
            dndActiveStateInitialized = true;
            return;
        }
        if (active != lastDndActiveState) {
            lastDndActiveState = active;
            try {
                prefs().edit().putInt(KEY_DND_LAST_NOTIFIED_STATE, active ? 1 : 0).apply();
            } catch (Throwable ignore) {
            }
            if (started) {
                showDndBulletin(active ? "已进入免打扰" : "已退出免打扰");
            }
        }
    }

    private static void tick() {
        checkDndStateChanged();
        if (isDndActiveNow()) {
            if (getDndPeriodStart() == 0L) {
                lastCountedDate = 0;
                lastCountedId = 0;
                setDndPeriodStart(System.currentTimeMillis() / 1000L);
            }
            return;
        }
        int pending = getPendingCount();
        if (pending <= 0) {
            setDndPeriodStart(0L);
            return;
        }
        setPendingCount(0);
        setDndPeriodStart(0L);
        lastCountedDate = 0;
        lastCountedId = 0;
        postSummary(pending);
    }

    private static void postSummary(int count) {
        try {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) {
                return;
            }
            NotificationManagerCompat manager = NotificationManagerCompat.from(context);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(DND_SUMMARY_CHANNEL) == null) {
                    NotificationChannel channel = new NotificationChannel(DND_SUMMARY_CHANNEL, "免打扰汇总", NotificationManager.IMPORTANCE_DEFAULT);
                    nm.createNotificationChannel(channel);
                }
            }
            Intent intent = new Intent(context, LaunchActivity.class);
            PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, DND_SUMMARY_CHANNEL)
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle("免打扰时段已结束")
                    .setContentText("期间收到 " + count + " 条新消息")
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent);
            manager.notify(DND_SUMMARY_ID, builder.build());
        } catch (Throwable ignore) {
        }
    }

    public static boolean isDoubleTapFullTextEnabled() {
        return prefs().getBoolean(KEY_DOUBLE_TAP_FULL_TEXT, false);
    }

    public static void setDoubleTapFullTextEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_DOUBLE_TAP_FULL_TEXT, value).apply();
    }

    public static boolean isBubbleAvatarsEnabled() {
        return prefs().getBoolean(KEY_BUBBLE_AVATARS, true);
    }

    public static void setBubbleAvatarsEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_BUBBLE_AVATARS, value).apply();
    }

    public static boolean isOnlineDotEnabled() {
        return prefs().getBoolean(KEY_ONLINE_DOT, true);
    }

    public static void setOnlineDotEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_ONLINE_DOT, value).apply();
    }

    public static boolean isHideReactionsEnabled() {
        return prefs().getBoolean(KEY_HIDE_REACTIONS, false);
    }

    public static void setHideReactionsEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_REACTIONS, value).apply();
    }

    public static boolean isAlwaysShowPagedownEnabled() {
        return prefs().getBoolean(KEY_ALWAYS_SHOW_PAGEDOWN, false);
    }

    public static void setAlwaysShowPagedownEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_ALWAYS_SHOW_PAGEDOWN, value).apply();
    }

    public static boolean isConfirmOpenLinkEnabled() {
        return prefs().getBoolean(KEY_CONFIRM_OPEN_LINK, false);
    }

    public static void setConfirmOpenLinkEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_CONFIRM_OPEN_LINK, value).apply();
    }

    public static boolean isHidePremiumProfileEnabled() {
        return prefs().getBoolean(KEY_HIDE_PREMIUM_PROFILE, false);
    }

    public static void setHidePremiumProfileEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PREMIUM_PROFILE, value).apply();
    }

    private static boolean isProfileSanitizeEnabled(String key) {
        SharedPreferences p = prefs();
        return p.getBoolean(key, p.getBoolean(KEY_HIDE_PREMIUM_PROFILE, false));
    }

    public static boolean isHideProfileCollectibleStatus() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_COLLECTIBLE_STATUS);
    }

    public static void setHideProfileCollectibleStatus(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_COLLECTIBLE_STATUS, value).apply();
    }

    public static boolean isHideProfilePremiumColors() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_PREMIUM_COLORS);
    }

    public static void setHideProfilePremiumColors(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_PREMIUM_COLORS, value).apply();
    }

    public static boolean isHideProfileBackgroundEmoji() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_BACKGROUND_EMOJI);
    }

    public static void setHideProfileBackgroundEmoji(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_BACKGROUND_EMOJI, value).apply();
    }

    public static boolean isHideProfileGifts() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_GIFTS);
    }

    public static void setHideProfileGifts(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_GIFTS, value).apply();
    }

    public static boolean isHideProfileTonBalance() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_TON_BALANCE);
    }

    public static void setHideProfileTonBalance(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_TON_BALANCE, value).apply();
    }

    public static boolean isHideChatListHotBanner() {
        return prefs().getBoolean(KEY_HIDE_CHATLIST_HOT_BANNER, false);
    }

    public static void setHideChatListHotBanner(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_CHATLIST_HOT_BANNER, value).apply();
    }

    public static boolean isHideProfileMusic() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_MUSIC, false);
    }

    public static void setHideProfileMusic(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_MUSIC, value).apply();
    }

    public static boolean isHideProfileActivityRating() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_ACTIVITY_RATING, false);
    }

    public static void setHideProfileActivityRating(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_ACTIVITY_RATING, value).apply();
    }

    public static boolean isHideProfileBusinessHours() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_BUSINESS_HOURS, false);
    }

    public static void setHideProfileBusinessHours(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_BUSINESS_HOURS, value).apply();
    }

    public static boolean isHideProfileBirthday() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_BIRTHDAY, false);
    }

    public static void setHideProfileBirthday(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_BIRTHDAY, value).apply();
    }

    public static boolean isHideProfileLocation() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_LOCATION, false);
    }

    public static void setHideProfileLocation(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_LOCATION, value).apply();
    }

    public static boolean isHideProfilePersonalChannel() {
        return prefs().getBoolean(KEY_HIDE_PROFILE_PERSONAL_CHANNEL, false);
    }

    public static void setHideProfilePersonalChannel(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_PERSONAL_CHANNEL, value).apply();
    }

    public static boolean isHideProfileAffiliate() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_AFFILIATE);
    }

    public static void setHideProfileAffiliate(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_AFFILIATE, value).apply();
    }

    public static boolean isHideProfileCommunity() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_COMMUNITY);
    }

    public static void setHideProfileCommunity(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_COMMUNITY, value).apply();
    }

    public static boolean isHideProfileUsernames() {
        return isProfileSanitizeEnabled(KEY_HIDE_PROFILE_USERNAMES);
    }

    public static void setHideProfileUsernames(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_PROFILE_USERNAMES, value).apply();
    }

    public static boolean isRichToggleEnabled() {
        return prefs().getBoolean(KEY_RICH_TOGGLE, true);
    }

    public static void setRichToggleEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_RICH_TOGGLE, value).apply();
    }

    public static boolean isHideForwardDeletedEnabled() {
        return prefs().getBoolean(KEY_HIDE_FORWARD_DELETED, false);
    }

    public static void setHideForwardDeletedEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_FORWARD_DELETED, value).apply();
    }

    public static boolean isShowLinkPreviewEnabled() {
        return prefs().getBoolean(KEY_SHOW_LINK_PREVIEW, true);
    }

    public static void setShowLinkPreviewEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_LINK_PREVIEW, value).apply();
    }

    public static boolean isSendErrorDialogEnabled() {
        return prefs().getBoolean(KEY_SEND_ERROR_DIALOG, false);
    }

    public static void setSendErrorDialogEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_SEND_ERROR_DIALOG, value).apply();
    }

    public static boolean isStoryDateInListEnabled() {
        return prefs().getBoolean(KEY_STORY_DATE_IN_LIST, true);
    }

    public static void setStoryDateInListEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_STORY_DATE_IN_LIST, value).apply();
    }

    public static boolean isFastScrollbarEnabled() {
        return prefs().getBoolean(KEY_FAST_SCROLLBAR, true);
    }

    public static void setFastScrollbarEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_FAST_SCROLLBAR, value).apply();
    }

    public static int getVideoPreviewQuality() {
        return prefs().getInt(KEY_VIDEO_PREVIEW_QUALITY, 0);
    }

    public static void setVideoPreviewQuality(int value) {
        prefs().edit().putInt(KEY_VIDEO_PREVIEW_QUALITY, value).apply();
    }

    public static int getVideoDownloadQuality() {
        return prefs().getInt(KEY_VIDEO_DOWNLOAD_QUALITY, 0);
    }

    public static void setVideoDownloadQuality(int value) {
        prefs().edit().putInt(KEY_VIDEO_DOWNLOAD_QUALITY, value).apply();
    }

    public static boolean isMediaListDateEnabled() {
        return prefs().getBoolean(KEY_MEDIA_LIST_DATE, true);
    }

    public static void setMediaListDateEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_MEDIA_LIST_DATE, value).apply();
    }

    public static boolean isWatermarkEnabled() {
        return prefs().getBoolean(KEY_SHOW_WATERMARK, BuildVars.isAnMsgDebugApp());
    }

    public static void setWatermarkEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_WATERMARK, value).apply();
    }

    public static boolean isHideChannelForwardArrowEnabled() {
        return prefs().getBoolean(KEY_HIDE_CHANNEL_FORWARD_ARROW, false);
    }

    public static void setHideChannelForwardArrowEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_CHANNEL_FORWARD_ARROW, value).apply();
    }

    public static boolean isHideChannelForwardQuickShareEnabled() {
        return prefs().getBoolean(KEY_HIDE_CHANNEL_FORWARD_QUICK_SHARE, false);
    }

    public static void setHideChannelForwardQuickShareEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_HIDE_CHANNEL_FORWARD_QUICK_SHARE, value).apply();
    }

    public static boolean isShowAllForwardArrowEnabled() {
        return prefs().getBoolean(KEY_SHOW_ALL_FORWARD_ARROW, false);
    }

    public static void setShowAllForwardArrowEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_ALL_FORWARD_ARROW, value).apply();
    }

    public static boolean isChannelJoinButtonEnabled() {
        return prefs().getBoolean(KEY_CHANNEL_JOIN_BUTTON, false);
    }

    public static void setChannelJoinButtonEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_CHANNEL_JOIN_BUTTON, value).apply();
    }

    public static boolean isVkuiIconsEnabled() {
        return VkuiIconPack.isEnabled();
    }

    public static void setVkuiIconsEnabled(boolean value) {
        VkuiIconPack.setEnabled(ApplicationLoader.applicationContext, value);
    }

    public static boolean isForwardMenuHalfScreenEnabled() {
        return prefs().getBoolean(KEY_FORWARD_MENU_HALFSCREEN, false);
    }

    public static void setForwardMenuHalfScreenEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_FORWARD_MENU_HALFSCREEN, value).apply();
    }

    public static boolean isForwardArrowFullScreenEnabled() {
        return prefs().getBoolean(KEY_FORWARD_ARROW_FULLSCREEN, false);
    }

    public static void setForwardArrowFullScreenEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_FORWARD_ARROW_FULLSCREEN, value).apply();
    }

    public static boolean isShowProxyButtonEnabled() {
        return prefs().getBoolean(KEY_SHOW_PROXY_BUTTON, false);
    }

    public static void setShowProxyButton(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_PROXY_BUTTON, value).apply();
    }

    public static boolean isChatListTypeIconsEnabled() {
        return prefs().getBoolean(KEY_CHAT_LIST_TYPE_ICONS, false);
    }

    public static void setChatListTypeIconsEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_CHAT_LIST_TYPE_ICONS, value).apply();
    }

    public static boolean isChatSharedIslandEnabled() {
        return prefs().getBoolean(KEY_CHAT_SHARED_ISLAND, false);
    }

    public static void setChatSharedIslandEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_CHAT_SHARED_ISLAND, value).apply();
    }

    public static void drawOnlineDot(Canvas canvas, float cx, float cy) {
        if (canvas == null) return;
        final android.graphics.Paint paint = Theme.dialogs_onlineCirclePaint;
        paint.setStyle(android.graphics.Paint.Style.FILL);
        paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        canvas.drawCircle(cx, cy, AndroidUtilities.dp(6.8f), paint);
        paint.setColor(Theme.getColor(Theme.key_chats_onlineCircle));
        canvas.drawCircle(cx, cy, AndroidUtilities.dp(4.8f), paint);
    }
}
