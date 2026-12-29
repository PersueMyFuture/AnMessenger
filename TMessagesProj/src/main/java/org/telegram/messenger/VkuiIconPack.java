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
            map.put(R.drawable.input_mic_pressed, R.drawable.voice_28);
            map.put(R.drawable.input_video, R.drawable.videocam_outline_28);
            map.put(R.drawable.input_video_story, R.drawable.story_outline_28);
            map.put(R.drawable.input_video_pressed, R.drawable.story_28);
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
            map.put(R.drawable.msg_settings, R.drawable.settings_outline_28);
            map.put(R.drawable.msg_settings_old, R.drawable.settings_outline_28);
            map.put(R.drawable.settings_wallet, R.drawable.wallet_outline_28);
            map.put(R.drawable.settings_wallet_dark, R.drawable.wallet_outline_28);
            map.put(R.drawable.settings_account, R.drawable.user_outline_28);
            map.put(R.drawable.settings_chat, R.drawable.chats_outline_28);
            map.put(R.drawable.settings_privacy, R.drawable.privacy_outline_28);
            map.put(R.drawable.settings_sounds, R.drawable.volume_outline_28);
            map.put(R.drawable.settings_data, R.drawable.services_outline_28);
            map.put(R.drawable.settings_folders, R.drawable.cube_box_outline_28);
            map.put(R.drawable.settings_devices, R.drawable.devices_outline_28);
            map.put(R.drawable.settings_power, R.drawable.moon_outline_28);
            map.put(R.drawable.settings_language, R.drawable.globe_outline_28);
            map.put(R.drawable.settings_features, R.drawable.sliders_outline_28);
            map.put(R.drawable.settings_premium, R.drawable.crown_verified_28);
            map.put(R.drawable.settings_stars, R.drawable.coins_outline_28);
            map.put(R.drawable.settings_business, R.drawable.market_outline_28);
            map.put(R.drawable.settings_gift, R.drawable.gift_outline_28);
            map.put(R.drawable.settings_ask, R.drawable.help_outline_28);
            map.put(R.drawable.settings_faq, R.drawable.info_outline_28);
            map.put(R.drawable.settings_policy, R.drawable.document_outline_28);
            map.put(R.drawable.settings_calls, R.drawable.phone_outline_28);
            map.put(R.drawable.settings_channel, R.drawable.newsfeed_outline_28);
            map.put(R.drawable.settings_group, R.drawable.users_3_outline_28);
            map.put(R.drawable.settings_invite, R.drawable.user_add_outline_28);
            map.put(R.drawable.msg_calls, R.drawable.phone_outline_28);
            map.put(R.drawable.msg_contacts, R.drawable.user_outline_28);
            map.put(R.drawable.msg_channel, R.drawable.newsfeed_outline_28);
            map.put(R.drawable.msg_folders, R.drawable.cube_box_outline_28);
            map.put(R.drawable.msg_help, R.drawable.help_outline_28);
            map.put(R.drawable.msg_block, R.drawable.block_outline_28);
            map.put(R.drawable.msg_calendar2, R.drawable.calendar_outline_28);
            map.put(R.drawable.msg_clear, R.drawable.delete_outline_28);
            map.put(R.drawable.msg_customize, R.drawable.sliders_outline_28);
            map.put(R.drawable.msg_discussion, R.drawable.comments_outline_24);
            map.put(R.drawable.msg_markread, R.drawable.check_circle_outline_28);
            map.put(R.drawable.msg_markunread, R.drawable.message_unread_outline_28);
            map.put(R.drawable.msg_mute, R.drawable.mute_outline_28);
            map.put(R.drawable.msg_unmute, R.drawable.volume_outline_28);
            map.put(R.drawable.msg_openprofile, R.drawable.user_outline_28);
            map.put(R.drawable.msg_removefolder, R.drawable.remove_circle_outline_28);
            map.put(R.drawable.msg_sendfile, R.drawable.document_outline_28);
            map.put(R.drawable.msg_share, R.drawable.share_outline_28);
            map.put(R.drawable.msg_unarchive, R.drawable.inbox_outline_28);
            map.put(R.drawable.msg_unpin, R.drawable.unpin_outline_28);
            map.put(R.drawable.msg_addfolder, R.drawable.add_square_outline_28);
            map.put(R.drawable.msg_addbot, R.drawable.keyboard_bots_outline_28);
            map.put(R.drawable.msg_addcontact, R.drawable.user_add_outline_28);
            map.put(R.drawable.msg_contact_add, R.drawable.user_add_outline_28);
            map.put(R.drawable.msg_archive_hide, R.drawable.archive_outline_28);
            map.put(R.drawable.msg_archive_show, R.drawable.archive_outline_28);
            map.put(R.drawable.msg_arrow_forward, R.drawable.share_outline_28);
            map.put(R.drawable.msg_gallery_locked2, R.drawable.picture_stack_outline_28);
            map.put(R.drawable.msg_stories_add, R.drawable.story_outline_28);
            map.put(R.drawable.msg_stories_archive, R.drawable.archive_outline_28);
            map.put(R.drawable.msg_stories_saved, R.drawable.bookmark_outline_28);
            map.put(R.drawable.msg_stories_stealth2, R.drawable.hide_outline_28);
            map.put(R.drawable.msg_premium_liststar, R.drawable.crown_verified_14);
            map.put(R.drawable.msg_stealth_locked, R.drawable.hide_outline_28);
            map.put(R.drawable.msg_folders_archive, R.drawable.archive_outline_28);
            map.put(R.drawable.msg_folders_bots, R.drawable.keyboard_bots_outline_28);
            map.put(R.drawable.msg_folders_channels, R.drawable.newsfeed_outline_28);
            map.put(R.drawable.msg_folders_groups, R.drawable.users_3_outline_28);
            map.put(R.drawable.msg_folders_muted, R.drawable.mute_outline_28);
            map.put(R.drawable.msg_folders_private, R.drawable.user_outline_28);
            map.put(R.drawable.msg_folders_read, R.drawable.check_circle_outline_28);
            map.put(R.drawable.msg_folders_requests, R.drawable.inbox_outline_28);
            map.put(R.drawable.menu_call_create, R.drawable.phone_outline_28);
            map.put(R.drawable.menu_download_round, R.drawable.download_outline_28);
            map.put(R.drawable.leave, R.drawable.door_arrow_right_outline_28);
            map.put(R.drawable.media_download, R.drawable.download_outline_28);
            map.put(R.drawable.msg_calendar, R.drawable.calendar_add_outline_28);
            map.put(R.drawable.msg_home, R.drawable.home_arrow_down_outline_28);
            map.put(R.drawable.header_qr_24, R.drawable.qr_code_outline_28);
            map.put(R.drawable.msg_qrcode, R.drawable.qr_code_outline_28);
            map.put(R.drawable.msg_topics, R.drawable.list_outline_28);
            map.put(R.drawable.menu_sidebar_right, R.drawable.horizontal_rectangle_2_vertical_left_outline_28);
            map.put(R.drawable.menu_feature_paid, R.drawable.payment_card_outline_28);
            map.put(R.drawable.menu_night_mode_24, R.drawable.moon_outline_28);
            map.put(R.drawable.menu_privacy, R.drawable.privacy_outline_28);
            map.put(R.drawable.menu_privacy_policy, R.drawable.privacy_outline_28);
            map.put(R.drawable.menu_reply, R.drawable.reply_outline_28);
            map.put(R.drawable.menu_quickreply, R.drawable.reply_outline_28);
            map.put(R.drawable.menu_copy, R.drawable.copy_outline_28);
            map.put(R.drawable.menu_copy_s, R.drawable.copy_outline_28);
            map.put(R.drawable.menu_forward_stamp, R.drawable.share_outline_28);
            map.put(R.drawable.menu_link_create, R.drawable.link_outline_28);
            map.put(R.drawable.menu_sticker_add, R.drawable.sticker_outline_28);
            map.put(R.drawable.menu_sticker_select, R.drawable.sticker_outline_28);
            map.put(R.drawable.menu_smile_add, R.drawable.smile_outline_28);
            map.put(R.drawable.menu_folder_add, R.drawable.add_square_outline_28);
            map.put(R.drawable.input_reply, R.drawable.reply_outline_28);
            map.put(R.drawable.ic_ab_reply, R.drawable.reply_outline_28);
            map.put(R.drawable.ic_ab_reply2, R.drawable.reply_outline_28);
            map.put(R.drawable.ic_reply_icon, R.drawable.reply_outline_28);
            map.put(R.drawable.ic_share_video, R.drawable.share_outline_28);
            map.put(R.drawable.outline_groups_24, R.drawable.users_outline_28);
            map.put(R.drawable.outline_saved_24, R.drawable.bookmark_outline_28);
            map.put(R.drawable.outline_fab_story_24, R.drawable.story_outline_28);
            map.put(R.drawable.outline_header_search, R.drawable.search_outline_28);
            map.put(R.drawable.outline_header_lock_24, R.drawable.lock_outline_28);
            map.put(R.drawable.outline_profile_call_24, R.drawable.phone_outline_28);
            map.put(R.drawable.outline_profile_edit_24, R.drawable.edit_outline_28);
            map.put(R.drawable.outline_profile_member_24, R.drawable.user_add_outline_28);
            map.put(R.drawable.outline_profile_message_24, R.drawable.message_outline_28);
            map.put(R.drawable.outline_profile_mute_24, R.drawable.mute_outline_28);
            map.put(R.drawable.outline_profile_photo, R.drawable.camera_outline_28);
            map.put(R.drawable.outline_profile_settings, R.drawable.settings_outline_28);
            map.put(R.drawable.outline_profile_story, R.drawable.story_outline_28);
            map.put(R.drawable.outline_profile_video_24, R.drawable.videocam_outline_28);
            map.put(R.drawable.filled_profile_call_24, R.drawable.phone_outline_28);
            map.put(R.drawable.filled_profile_edit_24, R.drawable.edit_outline_28);
            map.put(R.drawable.filled_profile_member_24, R.drawable.user_add_outline_28);
            map.put(R.drawable.filled_profile_message_24, R.drawable.message_outline_28);
            map.put(R.drawable.filled_profile_mute_24, R.drawable.mute_outline_28);
            map.put(R.drawable.filled_profile_photo, R.drawable.camera_outline_28);
            map.put(R.drawable.filled_profile_settings, R.drawable.settings_outline_28);
            map.put(R.drawable.filled_profile_story, R.drawable.story_outline_28);
            map.put(R.drawable.filled_profile_video_24, R.drawable.videocam_outline_28);
            map.put(R.drawable.ic_ab_back, R.drawable.arrow_left_outline_28);
            map.put(R.drawable.ic_ab_close, R.drawable.cancel_outline_28);
            map.put(R.drawable.ic_ab_new, R.drawable.add_circle_outline_28);
            map.put(R.drawable.ic_ab_other, R.drawable.more_horizontal_28);
            map.put(R.drawable.msg_close, R.drawable.cancel_outline_28);
            map.put(R.drawable.msg_arrow_back, R.drawable.chevron_back_28);
            map.put(R.drawable.chats_archive, R.drawable.archive_outline_28);
            map.put(R.drawable.chats_pin, R.drawable.pin_outline_28);
            map.put(R.drawable.chats_unpin, R.drawable.unpin_outline_28);
            map.put(R.drawable.filled_requests_24, R.drawable.inbox_outline_28);
            map.put(R.drawable.msg_video, R.drawable.videocam_outline_28);
            map.put(R.drawable.msg2_chats_add, R.drawable.message_add_badge_outline_28);
            map.put(R.drawable.msg_openin, R.drawable.arrow_up_right_out_square_outline_28);
            map.put(R.drawable.msg_photo_sticker, R.drawable.sticker_smile_outline_28);
            map.put(R.drawable.round_translate_24, R.drawable.hieroglyph_character_outline_28);
            map.put(R.drawable.smiles_tab_stickers, R.drawable.sticker_smile_outline_28);
            map.put(R.drawable.msg_instant_link, R.drawable.arrow_up_right_out_square_outline_28);
            map.put(R.drawable.msg_pinnedlist, R.drawable.list_pin_outline_24);
            replacements = map;
        }
        int index = replacements.indexOfKey(resId);
        return index >= 0 ? replacements.valueAt(index) : resId;
    }
}
