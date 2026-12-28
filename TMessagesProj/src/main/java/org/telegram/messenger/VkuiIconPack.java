package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.SparseIntArray;

/**
 * Runtime icon replacement map for the VKUI icon pack.
 * Ported from Catogram's VkIconReplace / CGUIResources approach (GPL-2.0).
 * Icons come from VKCOM/icons (MIT).
 */
public final class VkuiIconPack {
    private static final String PREFS_NAME = "other_features_global";
    private static final String KEY_VKUI_ICONS = "other_vkui_icons";

    private static boolean initialized;
    private static boolean enabled;
    private static SparseIntArray replacements;

    private VkuiIconPack() {
    }

    public static void init(Context context) {
        if (context == null) {
            return;
        }
        SharedPreferences preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        enabled = preferences.getBoolean(KEY_VKUI_ICONS, false);
        initialized = true;
    }

    public static boolean isEnabled() {
        if (!initialized) {
            Context context = ApplicationLoader.applicationContext;
            if (context != null) {
                init(context);
            }
        }
        return enabled;
    }

    public static void setEnabled(Context context, boolean value) {
        enabled = value;
        initialized = true;
        if (context != null) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_VKUI_ICONS, value).apply();
        }
    }

    public static int replace(int resId) {
        if (!isEnabled()) {
            return resId;
        }
        if (replacements == null) {
            SparseIntArray map = new SparseIntArray();
            map.put(R.drawable.menu_devices, R.drawable.laptop_outline_28);
            map.put(R.drawable.msg_theme, R.drawable.palette_outline_28);
            map.put(R.drawable.input_bot2, R.drawable.keyboard_bots_outline_28);
            map.put(R.drawable.input_notify_off, R.drawable.notification_disable_outline_28);
            map.put(R.drawable.input_notify_on, R.drawable.notifications_28);
            map.put(R.drawable.input_attach, R.drawable.attach_outline_28);
            map.put(R.drawable.input_mic, R.drawable.voice_outline_28);
            map.put(R.drawable.input_video, R.drawable.videocam_outline_28);
            map.put(R.drawable.input_schedule, R.drawable.calendar_outline_28);
            map.put(R.drawable.input_keyboard, R.drawable.keyboard_outline_28);
            map.put(R.drawable.input_bot1, R.drawable.chevron_right_circle_outline_28);
            map.put(R.drawable.input_smile, R.drawable.smile_outline_28);
            map.put(R.drawable.msg_archive, R.drawable.archive_outline_28);
            map.put(R.drawable.msg_link, R.drawable.link_circle_outline_28);
            map.put(R.drawable.msg_viewreplies, R.drawable.message_reply_outline_28);
            map.put(R.drawable.msg_pin, R.drawable.pin_outline_28);
            map.put(R.drawable.msg_gallery, R.drawable.picture_outline_28);
            map.put(R.drawable.msg_edit, R.drawable.edit_outline_28);
            map.put(R.drawable.msg_delete, R.drawable.delete_outline_android_28);
            map.put(R.drawable.msg_forward, R.drawable.share_outline_28);
            map.put(R.drawable.msg_gif, R.drawable.airplay_video_outline_28);
            map.put(R.drawable.msg_report, R.drawable.report_outline_28);
            map.put(R.drawable.msg_copy, R.drawable.copy_outline_28);
            map.put(R.drawable.msg_fave, R.drawable.favorite_outline_28);
            map.put(R.drawable.msg_shareout, R.drawable.share_external_outline_28);
            map.put(R.drawable.msg_download, R.drawable.download_outline_28);
            replacements = map;
        }
        int index = replacements.indexOfKey(resId);
        return index >= 0 ? replacements.valueAt(index) : resId;
    }
}
