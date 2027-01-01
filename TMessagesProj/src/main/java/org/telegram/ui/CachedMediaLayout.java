package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.find;
import static org.telegram.ui.CacheControlActivity.TYPE_DOCUMENTS;
import static org.telegram.ui.CacheControlActivity.TYPE_MUSIC;
import static org.telegram.ui.CacheControlActivity.TYPE_VIDEOS;
import static org.telegram.ui.CacheControlActivity.UNKNOWN_CHATS_DIALOG_ID;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.OtherFeatures;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.SharedAudioCell;
import org.telegram.ui.Cells.SharedDocumentCell;
import org.telegram.ui.Cells.SharedPhotoVideoCell2;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.AnimatedTextView;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.CombinedDrawable;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ListView.AdapterWithDiffUtils;
import org.telegram.ui.Components.NestedSizeNotifierLayout;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.RecyclerPagerView;
import org.telegram.ui.Components.SiblingRecyclerPagerLayout;
import org.telegram.ui.Components.ViewPagerFixed;
import org.telegram.ui.Storage.CacheModel;
import org.telegram.ui.Stories.StoriesListPlaceProvider;
import org.telegram.utils.glass.GlassEngine;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;

public class CachedMediaLayout extends FrameLayout implements Theme.Colorable, NestedSizeNotifierLayout.ChildLayout {

    private static final int PAGE_TYPE_CHATS = 0;
    private static final int PAGE_TYPE_MEDIA = 1;
    private static final int PAGE_TYPE_DOCUMENTS = 2;
    private static final int PAGE_TYPE_MUSIC = 3;
    private static final int PAGE_TYPE_STORIES = 4;
    private static final int PAGE_TYPE_VOICE = 5;

    private static final int VIEW_TYPE_CHAT = 1;
    private static final int VIEW_TYPE_FILE_ENTRY = 2;
    private static final int VIEW_TYPE_MONTH = 3;
    private static final int VIEW_TYPE_LOAD_MORE = 4;
    private static final int VIEW_TYPE_CHAT_CATEGORY = 5;

    private static final ThreadLocal<SimpleDateFormat> MONTH_KEY_FORMAT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy-MM", Locale.getDefault());
        }
    };
    private static final ThreadLocal<SimpleDateFormat> MONTH_TITLE_FORMAT = new ThreadLocal<SimpleDateFormat>() {
        @Override
        protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("yyyy年M月", Locale.getDefault());
        }
    };

    private static String formatMonthKey(long dateSeconds) {
        return MONTH_KEY_FORMAT.get().format(new Date(dateSeconds * 1000L));
    }

    private static String formatMonthTitle(long dateSeconds) {
        return MONTH_TITLE_FORMAT.get().format(new Date(dateSeconds * 1000L));
    }

    private static long getFileDate(CacheModel.FileInfo file) {
        if (file == null) return 0L;
        if (file.publishDate > 0) return file.publishDate;
        return file.file != null ? file.file.lastModified() / 1000L : 0L;
    }
    private final LinearLayout actionModeLayout;
    private final ImageView closeButton;
    private final BackDrawable backDrawable;
    private final ArrayList<View> actionModeViews = new ArrayList<>();
    public final AnimatedTextView selectedMessagesCountTextView;
    private final ActionBarMenuItem clearItem;
    public final FrameLayout tabsContainer;
    private final ViewPagerFixed.TabsView tabs;

    BaseFragment parentFragment;

    ArrayList<Page> pages = new ArrayList<>();
    CacheModel cacheModel;
    ViewPagerFixed viewPagerFixed;

    Page[] allPages = new Page[5];

    BasePlaceProvider placeProvider;
    private int listPaddingTop;
    private int listPaddingBottom;
    private final SiblingRecyclerPagerLayout scrollCoordinator;
    private int mediaFilter;

    /** Creates the legacy embedded layout used by bottom sheets and existing callers. */
    public CachedMediaLayout(@NonNull Context context, BaseFragment parentFragment, GlassEngine glassEngine) {
        this(context, parentFragment, glassEngine, null);
    }

    /** Creates fullscreen composite pages when a sibling-scroll coordinator is supplied. */
    public CachedMediaLayout(@NonNull Context context, BaseFragment parentFragment, GlassEngine glassEngine,
                             SiblingRecyclerPagerLayout scrollCoordinator) {
        super(context);
        this.parentFragment = parentFragment;
        this.scrollCoordinator = scrollCoordinator;
        if (scrollCoordinator != null) {
            setClipChildren(false);
            setClipToPadding(false);
        }

        int CacheTabChats;
        allPages[PAGE_TYPE_CHATS] = new Page(LocaleController.getString(R.string.FilterChats), PAGE_TYPE_CHATS, new DialogsAdapter());
        //allPages[PAGE_TYPE_STORIES] = new Page(LocaleController.getString(R.string.FilterStories), PAGE_TYPE_STORIES, new MediaAdapter(true));
        allPages[PAGE_TYPE_MEDIA] = new Page(LocaleController.getString(R.string.MediaTab), PAGE_TYPE_MEDIA, new MediaAdapter(false));
        allPages[PAGE_TYPE_DOCUMENTS] = new Page(LocaleController.getString(R.string.SharedFilesTab2), PAGE_TYPE_DOCUMENTS, new DocumentsAdapter());
        allPages[PAGE_TYPE_MUSIC] = new Page(LocaleController.getString(R.string.Music), PAGE_TYPE_MUSIC, new MusicAdapter());
        //   allPages[PAGE_TYPE_VOICE] = new Page(LocaleController.getString(R.string.Voice), PAGE_TYPE_VOICE, new VoiceAdapter());

        for (int i = 0; i < allPages.length; i++) {
            if (allPages[i] == null) {
                continue;
            }
            pages.add(i, allPages[i]);
        }

        tabsContainer = new FrameLayout(context);
        viewPagerFixed = scrollCoordinator == null ? new ViewPagerFixed(getContext())
                : new RecyclerPagerView(context, parentFragment.getResourceProvider(), scrollCoordinator);
        viewPagerFixed.setAllowDisallowInterceptTouch(false);
        if (glassEngine != null) {
            glassEngine.addScrolledView(viewPagerFixed);
        }
        addView(viewPagerFixed, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT,
                Gravity.TOP, 0, glassEngine != null || scrollCoordinator != null ? 0 : 48, 0, 0));
        tabsContainer.addView(tabs = viewPagerFixed.createTabsView(true, glassEngine != null ? ViewPagerFixed.SELECTOR_TYPE_BUBBLE_STYLE : 3), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 36 + 6 + 6));
        if (glassEngine != null) {
            tabsContainer.setPadding(dp(4), dp(4), dp(4), dp(4));
        }
        addView(tabsContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, -4, 0, -4, 0));

        viewPagerFixed.setAdapter(new ViewPagerFixed.Adapter() {

            private ActionBarPopupWindow popupWindow;

            @Override
            public String getItemTitle(int position) {
                return pages.get(position).title;
            }

            @Override
            public int getItemCount() {
                return pages.size();
            }

            @Override
            public int getItemId(int position) {
                return pages.get(position).type;
            }

            @Override
            public int getItemViewType(int position) {
                return pages.get(position).type;
            }

            @Override
            public View createView(int viewType) {
                RecyclerListView recyclerListView = new RecyclerListView(context);
                if (glassEngine != null) {
                    glassEngine.addScrolledView(recyclerListView);
                }

                DefaultItemAnimator itemAnimator = (DefaultItemAnimator) recyclerListView.getItemAnimator();
                itemAnimator.setDelayAnimations(false);
                itemAnimator.setSupportsChangeAnimations(false);
                recyclerListView.setClipToPadding(false);
                recyclerListView.setVerticalScrollBarEnabled(true);
                recyclerListView.setScrollbarFadingEnabled(false);
                recyclerListView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
                if (viewType != PAGE_TYPE_MEDIA && viewType != PAGE_TYPE_STORIES && glassEngine != null) {
                    recyclerListView.setSections(false);
                }

                recyclerListView.setCaptureSectionsDecoratorAllowed(true);
                if (viewType == PAGE_TYPE_MEDIA) {
                    recyclerListView.setPadding(dp(2), listPaddingTop, 0, listPaddingBottom);
                } else {
                    recyclerListView.setPadding(0, listPaddingTop, 0, listPaddingBottom);
                }
                recyclerListView.setOnItemClickListener(new RecyclerListView.OnItemClickListener() {
                    @Override
                    public void onItemClick(View view, int position) {
                        BaseAdapter adapter = (BaseAdapter) recyclerListView.getAdapter();
                        ItemInner itemInner = adapter.itemInners.get(position);
                        if (itemInner == null || itemInner.viewType == VIEW_TYPE_MONTH || itemInner.viewType == VIEW_TYPE_CHAT_CATEGORY) {
                            return;
                        }
                        if (itemInner.viewType == VIEW_TYPE_LOAD_MORE) {
                            if (adapter instanceof BaseFilesAdapter) {
                                ((BaseFilesAdapter) adapter).loadMore();
                            }
                            return;
                        }
                        //if (cacheModel.getSelectedFiles() == 0) {
                        if (view instanceof SharedPhotoVideoCell2) {
                            boolean isStory = ((MediaAdapter) adapter).isStories;
                            if (isStory) {
                                TL_stories.StoryItem storyItem = new TL_stories.TL_storyItem();
                                storyItem.dialogId = itemInner.file.dialogId;
                                storyItem.id = Objects.hash(itemInner.file.file.getAbsolutePath());
                                storyItem.attachPath = itemInner.file.file.getAbsolutePath();
                                storyItem.date = -1;
                                parentFragment.getOrCreateStoryViewer().open(context, storyItem, StoriesListPlaceProvider.of(recyclerListView));
                            } else {
                                openPhoto(itemInner, (MediaAdapter) adapter, recyclerListView, (SharedPhotoVideoCell2) view);
                            }
                            return;
                        }

                        //}
                        if (delegate != null) {
                            delegate.onItemSelected(itemInner.entities, itemInner.file, false);
                        }
                    }
                });
                recyclerListView.setOnItemLongClickListener((view, position, x, y) -> {
                    BaseAdapter adapter = (BaseAdapter) recyclerListView.getAdapter();
                    ItemInner itemInner = adapter.itemInners.get(position);
                    if (itemInner == null || itemInner.viewType == VIEW_TYPE_MONTH || itemInner.viewType == VIEW_TYPE_LOAD_MORE || itemInner.viewType == VIEW_TYPE_CHAT_CATEGORY) {
                        return true;
                    }
                    if (view instanceof CacheCell || view instanceof SharedPhotoVideoCell2) {
                        ActionBarPopupWindow.ActionBarPopupWindowLayout popupWindowLayout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(getContext());
                        if (view instanceof SharedPhotoVideoCell2) {
                            ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_view_file, LocaleController.getString(R.string.CacheOpenFile), false, null).setOnClickListener(v -> {
                                openPhoto(itemInner, (MediaAdapter) adapter, recyclerListView, (SharedPhotoVideoCell2) view);
                                if (popupWindow != null) {
                                    popupWindow.dismiss();
                                }
                            });
                            final CacheModel.FileInfo cacheFileInfo = itemInner.file;
                            final boolean cacheIsVideo = (!((MediaAdapter) adapter).isStories && cacheFileInfo.type == TYPE_VIDEOS)
                                    || (((MediaAdapter) adapter).isStories && cacheFileInfo.file.getAbsolutePath().endsWith(".mp4"));
                            ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_gallery, LocaleController.getString(R.string.SaveToGallery), false, null).setOnClickListener(v -> {
                                if (popupWindow != null) {
                                    popupWindow.dismiss();
                                }
                                final Activity activity = parentFragment.getParentActivity();
                                if (activity == null) {
                                    return;
                                }
                                if (Build.VERSION.SDK_INT >= 23 && (Build.VERSION.SDK_INT <= 28 || BuildVars.NO_SCOPED_STORAGE)
                                        && activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                                    activity.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 4);
                                    return;
                                }
                                final File cacheFile = cacheFileInfo.file;
                                if (cacheFile.exists()) {
                                    MediaController.saveFile(cacheFile.toString(), activity, cacheIsVideo ? 1 : 0, null, null,
                                            uri -> BulletinFactory.createSaveToGalleryBulletin(parentFragment, cacheIsVideo, null).show());
                                }
                            });
                        } else if (((CacheCell) view).container.getChildAt(0) instanceof SharedAudioCell) {
                            ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_played, LocaleController.getString(R.string.PlayFile), false, null).setOnClickListener(v -> {
                                openItem(itemInner.file, (CacheCell) view);
                                if (popupWindow != null) {
                                    popupWindow.dismiss();
                                }
                            });
                        } else {
                            ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_view_file, LocaleController.getString(R.string.CacheOpenFile), false, null).setOnClickListener(v -> {
                                openItem(itemInner.file, (CacheCell) view);
                                if (popupWindow != null) {
                                    popupWindow.dismiss();
                                }
                            });
                        }
                        if (itemInner.file.dialogId != 0 && itemInner.file.messageId != 0) {
                            ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_viewintopic, LocaleController.getString(R.string.ViewInChat), false, null).setOnClickListener(v -> {
                                Bundle args = new Bundle();
                                if (itemInner.file.dialogId > 0) {
                                    args.putLong("user_id", itemInner.file.dialogId);
                                } else {
                                    args.putLong("chat_id", -itemInner.file.dialogId);
                                }
                                args.putInt("message_id", itemInner.file.messageId);
                                parentFragment.presentFragment(new ChatActivity(args));
                                delegate.dismiss();
                                if (popupWindow != null) {
                                    popupWindow.dismiss();
                                }
                            });
                        }
                        ActionBarMenuItem.addItem(popupWindowLayout, R.drawable.msg_select,
                                !cacheModel.selectedFiles.contains(itemInner.file) ? LocaleController.getString(R.string.Select) : LocaleController.getString(R.string.Deselect),
                                false, null).setOnClickListener(v -> {
                            if (delegate != null) {
                                delegate.onItemSelected(itemInner.entities, itemInner.file, true);
                            }
                            if (popupWindow != null) {
                                popupWindow.dismiss();
                            }
                        });
                        popupWindow = AlertsCreator.createSimplePopup(parentFragment, popupWindowLayout, view, (int) x, (int) y);
                        getRootView().dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0));
                        return true;
                    } else {
                        if (delegate != null) {
                            delegate.onItemSelected(itemInner.entities, itemInner.file, true);
                        }
                    }
                    return true;
                });

                return new PageView(context, recyclerListView);
            }

            @Override
            public void bindView(View view, int position, int viewType) {
                RecyclerListView recyclerListView = getPageListView(view);
                recyclerListView.setAdapter(pages.get(position).adapter);
                if (pages.get(position).type == PAGE_TYPE_MEDIA || pages.get(position).type == PAGE_TYPE_STORIES) {
                    GridLayoutManager gridLayoutManager = new GridLayoutManager(view.getContext(), 3);
                    gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                        @Override
                        public int getSpanSize(int pos) {
                            BaseAdapter adapter = (BaseAdapter) recyclerListView.getAdapter();
                            if (adapter != null && pos >= 0 && pos < adapter.itemInners.size()) {
                                int vt = adapter.itemInners.get(pos).viewType;
                                if (vt == VIEW_TYPE_MONTH || vt == VIEW_TYPE_LOAD_MORE) {
                                    return 3;
                                }
                            }
                            return 1;
                        }
                    });
                    recyclerListView.setLayoutManager(gridLayoutManager);
                } else {
                    recyclerListView.setLayoutManager(new LinearLayoutManager(view.getContext()));
                }
                recyclerListView.setTag(pages.get(position).type);
                view.setTag(pages.get(position).type);
                if (view instanceof PageView) {
                    ((PageView) view).list.post(((PageView) view)::updateSticky);
                }
                if (scrollCoordinator != null) {
                    ((RecyclerPagerView) viewPagerFixed).onPageBound(view);
                }
            }

            @Override
            public boolean hasStableId() {
                return true;
            }

        });

        actionModeLayout = new LinearLayout(context);
        ThemeBind.backgroundColor(actionModeLayout, Theme.key_windowBackgroundWhite);
        actionModeLayout.setAlpha(0.0f);
        actionModeLayout.setClickable(true);
        addView(actionModeLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48));
        AndroidUtilities.updateViewVisibilityAnimated(actionModeLayout, false, 1f, false);

        closeButton = new ImageView(context);
        closeButton.setScaleType(ImageView.ScaleType.CENTER);
        closeButton.setImageDrawable(backDrawable = new BackDrawable(true));
        backDrawable.setColor(Theme.getColor(Theme.key_actionBarActionModeDefaultIcon));
        ThemeBind.selectorBackground(closeButton, Theme.createSelectorDrawable(Theme.getColor(Theme.key_actionBarActionModeDefaultSelector), 1), null, ThemeBind.of(Theme.key_actionBarActionModeDefaultSelector));
        closeButton.setContentDescription(LocaleController.getString(R.string.Close));
        actionModeLayout.addView(closeButton, new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.MATCH_PARENT));
        actionModeViews.add(closeButton);
        closeButton.setOnClickListener(v -> delegate.clearSelection());

        selectedMessagesCountTextView = new AnimatedTextView(context, true, true, true);
        selectedMessagesCountTextView.setTextSize(dp(18));
        selectedMessagesCountTextView.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(selectedMessagesCountTextView, Theme.key_actionBarActionModeDefaultIcon);
        actionModeLayout.addView(selectedMessagesCountTextView, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1.0f, 18, 0, 0, 0));
        actionModeViews.add(selectedMessagesCountTextView);

        clearItem = new ActionBarMenuItem(context, null, Theme.getColor(Theme.key_actionBarActionModeDefaultSelector), Theme.getColor(Theme.key_actionBarActionModeDefaultIcon), false);
        clearItem.setIcon(R.drawable.msg_clear);
        if (clearItem.getBackground() != null) {
            ThemeBind.selectorBackground(clearItem, clearItem.getBackground(), null, ThemeBind.of(Theme.key_actionBarActionModeDefaultSelector));
        }
        if (clearItem.getIconView() != null) {
            ThemeBind.colorFilter(clearItem.getIconView(), Theme.key_actionBarActionModeDefaultIcon, PorterDuff.Mode.SRC_IN);
        }
        clearItem.setContentDescription(LocaleController.getString(R.string.Delete));
        clearItem.setDuplicateParentStateEnabled(false);
        actionModeLayout.addView(clearItem, new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.MATCH_PARENT));
        actionModeViews.add(clearItem);
        clearItem.setOnClickListener(v -> delegate.clear());
    }

    private void openPhoto(ItemInner itemInner, MediaAdapter adapter, RecyclerListView recyclerListView, SharedPhotoVideoCell2 view) {
        MediaAdapter mediaAdapter = (MediaAdapter) adapter;
        PhotoViewer.getInstance().setParentActivity(parentFragment);
        if (placeProvider == null) {
            placeProvider = new BasePlaceProvider();
        }
        placeProvider.setRecyclerListView(recyclerListView);
        int p = adapter.getFileIndex(itemInner);
        if (p >= 0) {
            ArrayList<MessageObject> messageObjects = new ArrayList<>();
            ArrayList<Long> publishDates = new ArrayList<>();
            boolean allHaveMessages = true;
            int messageIndex = 0;
            for (int i = 0; i < mediaAdapter.itemInners.size(); i++) {
                CacheModel.FileInfo file = mediaAdapter.itemInners.get(i).file;
                if (file == null) continue;
                long date = getFileDate(file);
                publishDates.add(date);
                MessageObject messageObject = getCacheMessageObject(file);
                if (messageObject == null) {
                    allHaveMessages = false;
                    break;
                }
                if (mediaAdapter.itemInners.get(i) == itemInner) {
                    messageIndex = messageObjects.size();
                }
                messageObjects.add(messageObject);
            }
            placeProvider.setPublishDates(publishDates);
            if (allHaveMessages && !messageObjects.isEmpty()) {
                PhotoViewer.getInstance().openPhoto(messageObjects, messageIndex, 0, 0, 0, placeProvider);
            } else {
                PhotoViewer.getInstance().openPhotoForSelect(mediaAdapter.getPhotos(), p, PhotoViewer.SELECT_TYPE_NO_SELECT, false, placeProvider, null);
            }
        }
    }

    private MessageObject getCacheMessageObject(CacheModel.FileInfo fileInfo) {
        if (fileInfo == null) {
            return null;
        }
        if (fileInfo.messageObject != null) {
            return fileInfo.messageObject;
        }
        if (fileInfo.dialogId == 0 || fileInfo.messageId == 0 || fileInfo.messageType == MessageObject.TYPE_STORY) {
            return null;
        }
        TLRPC.Message message = MessagesStorage.getInstance(parentFragment.getCurrentAccount()).getMessage(fileInfo.dialogId, fileInfo.messageId);
        if (message == null) {
            return null;
        }
        MessageObject messageObject = new MessageObject(parentFragment.getCurrentAccount(), message, false, false);
        messageObject.mediaExists = fileInfo.file.exists();
        fileInfo.messageObject = messageObject;
        return messageObject;
    }

    private static MediaController.PhotoEntry createPhotoEntry(CacheModel.FileInfo fileInfo) {
        long date = getFileDate(fileInfo);
        MediaController.PhotoEntry entry = new MediaController.PhotoEntry(0, 0, date > 0 ? date * 1000L : fileInfo.file.lastModified(), fileInfo.file.getPath(), 0, fileInfo.type == TYPE_VIDEOS, 0, 0, 0);
        entry.isCacheFile = true;
        entry.cacheDialogId = fileInfo.dialogId;
        entry.cacheMessageId = fileInfo.messageId;
        entry.cacheMessageType = fileInfo.messageType;
        return entry;
    }

    private void openItem(CacheModel.FileInfo fileInfo, CacheCell cacheCell) {
        RecyclerListView recyclerListView = getListView();
        if (cacheCell.type == TYPE_DOCUMENTS) {
            if (!(recyclerListView.getAdapter() instanceof DocumentsAdapter)) {
                return;
            }
            DocumentsAdapter documentsAdapter = (DocumentsAdapter) recyclerListView.getAdapter();
            PhotoViewer.getInstance().setParentActivity(parentFragment);
            if (placeProvider == null) {
                placeProvider = new BasePlaceProvider();
            }
            placeProvider.setRecyclerListView(recyclerListView);

            if (fileIsMedia(fileInfo.file)) {
                ArrayList<Long> publishDates = new ArrayList<>();
                publishDates.add(getFileDate(fileInfo));
                placeProvider.setPublishDates(publishDates);
                MessageObject messageObject = getCacheMessageObject(fileInfo);
                if (messageObject != null) {
                    ArrayList<MessageObject> messageObjects = new ArrayList<>();
                    messageObjects.add(messageObject);
                    PhotoViewer.getInstance().openPhoto(messageObjects, 0, 0, 0, 0, placeProvider);
                } else {
                    ArrayList<Object> photoEntries = new ArrayList<>();
                    photoEntries.add(createPhotoEntry(fileInfo));
                    PhotoViewer.getInstance().openPhotoForSelect(photoEntries, 0, PhotoViewer.SELECT_TYPE_NO_SELECT, false, placeProvider, null);
                }
            } else {
                AndroidUtilities.openForView(fileInfo.file, fileInfo.file.getName(), null, parentFragment.getParentActivity(), null, false);
            }
        }
        if (cacheCell.type == TYPE_MUSIC) {
            if (MediaController.getInstance().isPlayingMessage(fileInfo.messageObject)) {
                if (!MediaController.getInstance().isMessagePaused()) {
                    MediaController.getInstance().pauseMessage(fileInfo.messageObject);
                } else {
                    MediaController.getInstance().playMessage(fileInfo.messageObject);
                }
            } else {
                // MediaController.getInstance().setPlaylist(documentsAdapter.createPlaylist(), fileInfo.messageObject, 0);
                MediaController.getInstance().playMessage(fileInfo.messageObject);
            }
        }
        return;
    }

    private SharedPhotoVideoCell2 getCellForIndex(int index) {
        RecyclerListView listView = getListView();
        int adapterPosition = index;
        if (listView != null && listView.getAdapter() instanceof MediaAdapter) {
            adapterPosition = ((MediaAdapter) listView.getAdapter()).getAdapterPositionForFileIndex(index);
        }
        for (int i = 0; i < listView.getChildCount(); i++) {
            View child = listView.getChildAt(i);
            if (listView.getChildAdapterPosition(child) == adapterPosition && child instanceof SharedPhotoVideoCell2) {
                return (SharedPhotoVideoCell2) child;
            }
        }
        return null;
    }

    public int getMediaFilter() {
        return mediaFilter;
    }

    public void setMediaFilter(int filter) {
        if (mediaFilter == filter) return;
        mediaFilter = filter;
        for (int i = 0; i < allPages.length; i++) {
            if (allPages[i] != null && allPages[i].adapter != null) {
                allPages[i].adapter.resetPaging();
            }
        }
        update();
    }

    public void setCacheModel(CacheModel cacheModel) {
        this.cacheModel = cacheModel;
        for (int i = 0; i < allPages.length; i++) {
            if (allPages[i] != null && allPages[i].adapter != null) {
                allPages[i].adapter.resetPaging();
            }
        }
        update();
    }

    private int targetTabsPosition;
    private boolean tabsExternallyManaged;

    public FrameLayout takeTabsContainer() {
        tabsExternallyManaged = true;
        AndroidUtilities.removeFromParent(tabsContainer);
        tabsContainer.setTranslationY(0);
        return tabsContainer;
    }

    public void setTargetTabsPosition(int targetTabsPosition) {
        this.targetTabsPosition = targetTabsPosition;
    }

    ViewTreeObserver.OnPreDrawListener onPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
        @Override
        public boolean onPreDraw() {
            if (tabsExternallyManaged) {
                return true;
            }
            final float y = getY();
            final float ty = Math.max(0, targetTabsPosition - y);
            if (tabsContainer.getTranslationY() != ty) {
                tabsContainer.setTranslationY(ty);
            }
            return true;
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(onPreDrawListener);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        getViewTreeObserver().removeOnPreDrawListener(onPreDrawListener);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        //itemSize = ((MeasureSpec.getSize(widthMeasureSpec) - AndroidUtilities.dp(6 * 2) - AndroidUtilities.dp(5 * 2)) / 3);
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(heightMeasureSpec), MeasureSpec.EXACTLY));
    }

    public void update() {
        ArrayList<Page> oldPages = new ArrayList<>();
        oldPages.addAll(pages);
        pages.clear();
        if (cacheModel != null) {
            for (int i = 0; i < allPages.length; i++) {
                if (allPages[i] == null) {
                    continue;
                }
                if (allPages[i].type == PAGE_TYPE_CHATS && !cacheModel.entities.isEmpty()) {
                    pages.add(allPages[i]);
                } else if (allPages[i].type == PAGE_TYPE_MEDIA && !cacheModel.media.isEmpty()) {
                    pages.add(allPages[i]);
                } else if (allPages[i].type == PAGE_TYPE_DOCUMENTS && !cacheModel.documents.isEmpty()) {
                    pages.add(allPages[i]);
                } else if (allPages[i].type == PAGE_TYPE_MUSIC && !cacheModel.music.isEmpty()) {
                    pages.add(allPages[i]);
                } else if (allPages[i].type == PAGE_TYPE_VOICE && !cacheModel.voice.isEmpty()) {
                    pages.add(allPages[i]);
                } else if (allPages[i].type == PAGE_TYPE_STORIES && !cacheModel.stories.isEmpty()) {
                    pages.add(allPages[i]);
                }
            }
        }
        if (pages.size() == 1 && cacheModel.isDialog) {
            tabs.setVisibility(View.GONE);
            ((MarginLayoutParams) viewPagerFixed.getLayoutParams()).topMargin = 0;
        }
        boolean rebuildPager = false;
        if (oldPages.size() == pages.size()) {
            for (int i = 0; i < oldPages.size(); i++) {
                if (oldPages.get(i).type != pages.get(i).type) {
                    rebuildPager = true;
                    break;
                }
            }
        } else {
            rebuildPager = true;
        }
        if (rebuildPager) {
            // Data replacement is not a user page switch. ViewPagerFixed.rebuild uses reversed
            // page slots for its animation; keep that separate from coordinated swipe geometry.
            viewPagerFixed.rebuild(scrollCoordinator == null);
        }
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).adapter != null) {
                pages.get(i).adapter.update();
            }
        }
        for (int i = 0; i < viewPagerFixed.getViewPages().length; i++) {
            View pg = viewPagerFixed.getViewPages()[i];
            if (pg instanceof PageView) {
                ((PageView) pg).list.post(((PageView) pg)::updateSticky);
            }
        }
        if (scrollCoordinator != null) {
            scrollCoordinator.onPagerChanged();
        }
    }

    /** Returns the pager for sibling-layer installation; legacy callers need not use this hook. */
    public ViewPagerFixed getViewPager() {
        return viewPagerFixed;
    }

    /** Resolves either a legacy bare list or a composite page; returns null for an empty page slot. */
    public RecyclerListView getPageListView(View page) {
        if (page == null) return null;
        return page instanceof PageView ? ((PageView) page).list : (RecyclerListView) page;
    }

    @Override
    public RecyclerListView getListView() {
        return getPageListView(viewPagerFixed.getCurrentView());
    }

    @Override
    public boolean isAttached() {
        return true;
    }

    public void updateVisibleRows() {
        for (int i = 0; i < viewPagerFixed.getViewPages().length; i++) {
            RecyclerListView recyclerListView = getPageListView(viewPagerFixed.getViewPages()[i]);
            if (recyclerListView != null) {
                AndroidUtilities.updateVisibleRows(recyclerListView);
            }
        }
    }

    /** Sets legacy embedded-page padding; coordinated pages receive geometry from their root. */
    public void setListPadding(int top, int bottom) {
        if (scrollCoordinator != null) return;
        listPaddingTop = top;
        listPaddingBottom = bottom;
        for (int i = 0; i < viewPagerFixed.getViewPages().length; i++) {
            RecyclerListView recyclerListView = getPageListView(viewPagerFixed.getViewPages()[i]);
            if (recyclerListView != null) {
                recyclerListView.setPadding(recyclerListView.getPaddingLeft(), top, recyclerListView.getPaddingRight(), bottom);
            }
        }
    }

    protected void showActionMode(boolean show) {

    }

    protected boolean actionModeIsVisible() {
        return false;
    }

//    public void showActionMode(boolean show) {
//        AndroidUtilities.updateViewVisibilityAnimated(actionModeLayout, show);
//    }

//    public boolean actionModeIsVisible() {
//        return actionModeLayout.getVisibility() == View.VISIBLE;
//    }

    private final class PageView extends FrameLayout {
        final RecyclerListView list;
        final MonthHeaderCell stickyHeader;
        final FastScrollBar fastScrollBar;

        PageView(Context context, RecyclerListView list) {
            super(context);
            this.list = list;
            setClipChildren(false);
            setClipToPadding(false);
            setLayoutParams(new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            boolean fastScrollbarEnabled = OtherFeatures.isFastScrollbarEnabled();
            list.setVerticalScrollBarEnabled(!fastScrollbarEnabled);
            addView(list, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            stickyHeader = new MonthHeaderCell(context);
            stickyHeader.setVisibility(View.GONE);
            stickyHeader.setClickable(true);
            addView(stickyHeader, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
            fastScrollBar = new FastScrollBar(context, list);
            fastScrollBar.setBarActive(fastScrollbarEnabled);
            addView(fastScrollBar, LayoutHelper.createFrame(dp(140), LayoutHelper.MATCH_PARENT, Gravity.RIGHT | Gravity.TOP));
            fastScrollBar.bringToFront();
            list.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    updateSticky();
                    fastScrollBar.onScrollChanged();
                    if (list.getAdapter() instanceof BaseFilesAdapter) {
                        BaseFilesAdapter adapter = (BaseFilesAdapter) list.getAdapter();
                        if (adapter.hasMore) {
                            RecyclerView.LayoutManager lm = list.getLayoutManager();
                            if (lm instanceof LinearLayoutManager) {
                                int last = ((LinearLayoutManager) lm).findLastVisibleItemPosition();
                                if (last >= adapter.getItemCount() - 12) {
                                    adapter.loadMore();
                                }
                            }
                        }
                    }
                }
            });
            list.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        fastScrollBar.scheduleHide();
                    }
                }
            });
            list.post(() -> {
                updateSticky();
                fastScrollBar.invalidate();
            });
        }

        void updateSticky() {
            if (!(list.getAdapter() instanceof BaseFilesAdapter)) {
                stickyHeader.setVisibility(View.GONE);
                return;
            }
            BaseFilesAdapter adapter = (BaseFilesAdapter) list.getAdapter();
            RecyclerView.LayoutManager lm = list.getLayoutManager();
            int first = RecyclerView.NO_POSITION;
            if (lm instanceof LinearLayoutManager) {
                first = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
            }
            if (first == RecyclerView.NO_POSITION || first >= adapter.itemInners.size()) {
                stickyHeader.setVisibility(View.GONE);
                return;
            }
            int monthPos = -1;
            for (int i = Math.min(first, adapter.itemInners.size() - 1); i >= 0; i--) {
                if (adapter.itemInners.get(i).viewType == VIEW_TYPE_MONTH) {
                    monthPos = i;
                    break;
                }
            }
            if (monthPos < 0 || lm == null) {
                stickyHeader.setVisibility(View.GONE);
                return;
            }
            View monthView = lm.findViewByPosition(monthPos);
            int top = list.getPaddingTop();
            if (monthView != null && monthView.getTop() >= top - 1) {
                stickyHeader.setVisibility(View.GONE);
                return;
            }
            ItemInner item = adapter.itemInners.get(monthPos);
            stickyHeader.setTranslationY(top);
            adapter.bindMonthHeader(stickyHeader, item);
            stickyHeader.setVisibility(View.VISIBLE);
        }
    }

    private class Page {
        final public String title;
        final public int type;
        final public BaseAdapter adapter;

        private Page(String title, int type, BaseAdapter adapter) {
            this.title = title;
            this.type = type;
            this.adapter = adapter;
        }
    }

    private abstract class BaseAdapter extends AdapterWithDiffUtils {


        final int type;

        ArrayList<ItemInner> itemInners = new ArrayList<>();

        protected BaseAdapter(int type) {
            this.type = type;
        }

        @Override
        public int getItemViewType(int position) {
            return itemInners.get(position).viewType;
        }

        @Override
        public int getItemCount() {
            return itemInners.size();
        }

        abstract void update();

        void resetPaging() {
        }

        public ArrayList<Object> getPhotos() {
            return null;
        }
    }

    private class DialogsAdapter extends BaseAdapter {

        ArrayList<ItemInner> old = new ArrayList<>();
        final HashSet<String> collapsedCategories = new HashSet<>();

        private DialogsAdapter() {
            super(PAGE_TYPE_CHATS);
        }

        private String getCategory(CacheControlActivity.DialogFileEntities entity) {
            if (entity == null) return "other";
            if (entity.dialogId == UNKNOWN_CHATS_DIALOG_ID) return "other";
            if (entity.dialogId > 0) return "users";
            TLGen_Chat chat = parentFragment != null && parentFragment.getMessagesController() != null
                    ? parentFragment.getMessagesController().getChat(-entity.dialogId) : null;
            if (chat != null && chat.broadcast) return "channels";
            return "groups";
        }

        private String getCategoryTitle(String key) {
            switch (key) {
                case "channels": return "频道";
                case "groups": return "群组";
                case "users": return "私聊";
                default: return "其他";
            }
        }

        @Override
        void update() {
            old.clear();
            old.addAll(itemInners);
            itemInners.clear();
            if (cacheModel != null) {
                ArrayList<CacheControlActivity.DialogFileEntities> channels = new ArrayList<>();
                ArrayList<CacheControlActivity.DialogFileEntities> groups = new ArrayList<>();
                ArrayList<CacheControlActivity.DialogFileEntities> users = new ArrayList<>();
                ArrayList<CacheControlActivity.DialogFileEntities> others = new ArrayList<>();
                for (int i = 0; i < cacheModel.entities.size(); i++) {
                    CacheControlActivity.DialogFileEntities entity = cacheModel.entities.get(i);
                    String category = getCategory(entity);
                    if ("channels".equals(category)) channels.add(entity);
                    else if ("groups".equals(category)) groups.add(entity);
                    else if ("users".equals(category)) users.add(entity);
                    else others.add(entity);
                }
                addCategory("channels", channels, false);
                addCategory("groups", groups, false);
                addCategory("users", users, false);
                addCategory("other", others, false);
            }
            setItems(old, itemInners);
        }

        private void addCategory(String key, ArrayList<CacheControlActivity.DialogFileEntities> list, boolean dummy) {
            if (list.isEmpty()) return;
            itemInners.add(new ItemInner(VIEW_TYPE_CHAT_CATEGORY, key, getCategoryTitle(key)));
            if (collapsedCategories.contains(key)) return;
            for (int i = 0; i < list.size(); i++) {
                itemInners.add(new ItemInner(VIEW_TYPE_CHAT, list.get(i)));
            }
        }
//            if (loadingDialogs) {
//                itemInners.add(new ItemInner(VIEW_FLICKER_LOADING_DIALOG, null, null));
//            } else if (dialogsFilesEntities != null && dialogsFilesEntities.size() > 0) {
//
//                itemInners.add(new ItemInner(VIEW_TYPE_INFO, null, null));
//            }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = null;
            switch (viewType) {
                case VIEW_TYPE_CHAT:
                    CacheControlActivity.UserCell userCell = new CacheControlActivity.UserCell(getContext(), null);
                    view = userCell;
                    break;
                case VIEW_TYPE_CHAT_CATEGORY:
                    view = new CategoryHeaderCell(getContext());
                    view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    break;
            }
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case VIEW_TYPE_CHAT:
                    CacheControlActivity.UserCell userCell = (CacheControlActivity.UserCell) holder.itemView;
                    CacheControlActivity.DialogFileEntities dialogFileEntities = itemInners.get(position).entities;
                    TLObject object = parentFragment.getMessagesController().getUserOrChat(dialogFileEntities.dialogId);
                    String title;
                    boolean animated = userCell.dialogFileEntities != null && userCell.dialogFileEntities.dialogId == dialogFileEntities.dialogId;
                    if (dialogFileEntities.dialogId == UNKNOWN_CHATS_DIALOG_ID) {
                        title = LocaleController.getString(R.string.CacheOtherChats);
                        userCell.getImageView().getAvatarDrawable().setAvatarType(AvatarDrawable.AVATAR_TYPE_OTHER_CHATS);
                        userCell.getImageView().setForUserOrChat(null, userCell.getImageView().getAvatarDrawable());
                    } else {
                        title = DialogObject.setDialogPhotoTitle(userCell.getImageView(), object);
                    }
                    userCell.dialogFileEntities = dialogFileEntities;
                    userCell.getImageView().setRoundRadius(dp(object instanceof TLGen_Chat && ((TLGen_Chat) object).forum ? 12 : 19));
                    userCell.setTextAndValue(title, AndroidUtilities.formatFileSize(dialogFileEntities.totalSize), position < getItemCount() - 1);
                    userCell.setChecked(cacheModel.isSelected(dialogFileEntities.dialogId), animated);
                    break;
                case VIEW_TYPE_CHAT_CATEGORY: {
                    CategoryHeaderCell header = (CategoryHeaderCell) holder.itemView;
                    ItemInner category = itemInners.get(position);
                    String key = category.monthKey;
                    boolean collapsed = collapsedCategories.contains(key);
                    header.bind(category.monthTitle, collapsed);
                    header.setOnToggleClickListener(() -> {
                        if (collapsedCategories.contains(key)) {
                            collapsedCategories.remove(key);
                        } else {
                            collapsedCategories.add(key);
                        }
                        update();
                    });
                    break;
                }
            }
        }


        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }
    }

    private abstract class BaseFilesAdapter extends BaseAdapter {

        static final int PAGE_SIZE = 120;
        ArrayList<ItemInner> oldItems = new ArrayList<>();
        final HashSet<String> collapsedMonths = new HashSet<>();
        final HashMap<String, ArrayList<CacheModel.FileInfo>> monthFilesCache = new HashMap<>();
        final HashMap<CacheModel.FileInfo, Long> fileDateCache = new HashMap<>();
        boolean monthCacheDirty = true;
        int loadedCount = PAGE_SIZE;
        boolean hasMore;
        boolean loadingMore;

        protected BaseFilesAdapter(int type) {
            super(type);
        }

        @Override
        void resetPaging() {
            loadedCount = PAGE_SIZE;
            hasMore = false;
            loadingMore = false;
            monthFilesCache.clear();
            fileDateCache.clear();
            monthCacheDirty = true;
        }

        void loadMore() {
            if (!hasMore || loadingMore) return;
            loadingMore = true;
            loadedCount += PAGE_SIZE;
            loadingMore = false;
            update();
        }

        RecyclerView.ViewHolder createLoadMoreHolder(ViewGroup parent) {
            return new RecyclerListView.Holder(new LoadMoreCell(parent.getContext()));
        }

        void bindLoadMoreHolder(RecyclerView.ViewHolder holder) {
            ((LoadMoreCell) holder.itemView).bind(v -> loadMore());
        }

        ArrayList<CacheModel.FileInfo> getFiles() {
            if (type == PAGE_TYPE_MEDIA) return cacheModel == null ? null : cacheModel.media;
            if (type == PAGE_TYPE_DOCUMENTS) return cacheModel == null ? null : cacheModel.documents;
            if (type == PAGE_TYPE_MUSIC) return cacheModel == null ? null : cacheModel.music;
            if (type == PAGE_TYPE_VOICE) return cacheModel == null ? null : cacheModel.voice;
            if (type == PAGE_TYPE_STORIES) return cacheModel == null ? null : cacheModel.stories;
            return null;
        }

        boolean matchesFilter(CacheModel.FileInfo file) {
            if (type != PAGE_TYPE_MEDIA || mediaFilter == 0) return true;
            if (mediaFilter == 1) return file.type != TYPE_VIDEOS;
            if (mediaFilter == 2) return file.type == TYPE_VIDEOS;
            return true;
        }

        long getFileDateCached(CacheModel.FileInfo file) {
            Long cached = fileDateCache.get(file);
            if (cached != null) return cached;
            long date = getFileDate(file);
            fileDateCache.put(file, date);
            return date;
        }

        void ensureMonthCache() {
            if (!monthCacheDirty) return;
            monthFilesCache.clear();
            ArrayList<CacheModel.FileInfo> files = getFiles();
            if (files != null) {
                for (int i = 0; i < files.size(); i++) {
                    CacheModel.FileInfo file = files.get(i);
                    if (!matchesFilter(file)) continue;
                    long dateSeconds = getFileDateCached(file);
                    if (dateSeconds > 0) {
                        String key = formatMonthKey(dateSeconds);
                        ArrayList<CacheModel.FileInfo> list = monthFilesCache.get(key);
                        if (list == null) {
                            list = new ArrayList<>();
                            monthFilesCache.put(key, list);
                        }
                        list.add(file);
                    }
                }
            }
            monthCacheDirty = false;
        }

        ArrayList<CacheModel.FileInfo> getMonthFilesList(String monthKey) {
            ensureMonthCache();
            return monthFilesCache.get(monthKey);
        }

        boolean isMonthAllSelected(String monthKey) {
            ArrayList<CacheModel.FileInfo> files = getMonthFilesList(monthKey);
            if (files == null || files.isEmpty()) return false;
            for (int i = 0; i < files.size(); i++) {
                if (!cacheModel.isSelected(files.get(i))) return false;
            }
            return true;
        }

        int getMonthSelectedCount(String monthKey) {
            ArrayList<CacheModel.FileInfo> files = getMonthFilesList(monthKey);
            if (files == null || files.isEmpty()) return 0;
            int count = 0;
            for (int i = 0; i < files.size(); i++) {
                if (cacheModel.isSelected(files.get(i))) count++;
            }
            return count;
        }

        void toggleMonthSelection(String monthKey) {
            if (cacheModel == null) return;
            ArrayList<CacheModel.FileInfo> files = getMonthFilesList(monthKey);
            if (files == null || files.isEmpty()) return;
            boolean select = !isMonthAllSelected(monthKey);
            for (int i = 0; i < files.size(); i++) {
                CacheModel.FileInfo file = files.get(i);
                boolean selected = cacheModel.isSelected(file);
                if (selected != select) {
                    cacheModel.toggleSelect(file);
                }
            }
            if (delegate != null) {
                delegate.onSelectionChanged();
            }
            update();
        }

        int getFileIndex(ItemInner target) {
            int idx = 0;
            for (ItemInner it : itemInners) {
                if (it.viewType == VIEW_TYPE_FILE_ENTRY) {
                    if (it == target) return idx;
                    idx++;
                }
            }
            return -1;
        }

        int getAdapterPositionForFileIndex(int fileIndex) {
            if (fileIndex < 0) return -1;
            int idx = 0;
            for (int i = 0; i < itemInners.size(); i++) {
                if (itemInners.get(i).viewType == VIEW_TYPE_FILE_ENTRY) {
                    if (idx == fileIndex) return i;
                    idx++;
                }
            }
            return -1;
        }

        @Override
        void update() {
            oldItems.clear();
            oldItems.addAll(itemInners);
            itemInners.clear();
            boolean showMonthHeaders = CacheModel.getSortMode() != CacheModel.SORT_MODE_SIZE;
            if (showMonthHeaders) {
                ensureMonthCache();
            }
            if (cacheModel != null) {
                ArrayList<CacheModel.FileInfo> files = null;
                if (type == PAGE_TYPE_MEDIA) {
                    files = cacheModel.media;
                } else if (type == PAGE_TYPE_DOCUMENTS) {
                    files = cacheModel.documents;
                } else if (type == PAGE_TYPE_MUSIC) {
                    files = cacheModel.music;
                } else if (type == PAGE_TYPE_VOICE) {
                    files = cacheModel.voice;
                } else if (type == PAGE_TYPE_STORIES) {
                    files = cacheModel.stories;
                }
                if (files != null) {
                    String lastMonth = null;
                    int matched = 0;
                    hasMore = false;
                    for (int i = 0; i < files.size(); i++) {
                        CacheModel.FileInfo file = files.get(i);
                        if (!matchesFilter(file)) continue;
                        boolean collapsed = false;
                        if (showMonthHeaders) {
                            long dateSeconds = getFileDateCached(file);
                            if (dateSeconds > 0) {
                                String monthKey = formatMonthKey(dateSeconds);
                                if (!TextUtils.equals(lastMonth, monthKey)) {
                                    itemInners.add(new ItemInner(VIEW_TYPE_MONTH, monthKey, formatMonthTitle(dateSeconds)));
                                    lastMonth = monthKey;
                                }
                                collapsed = collapsedMonths.contains(monthKey);
                            }
                        }
                        if (collapsed) continue;
                        if (matched >= loadedCount) {
                            hasMore = true;
                            break;
                        }
                        matched++;
                        itemInners.add(new ItemInner(VIEW_TYPE_FILE_ENTRY, file));
                    }
                    if (hasMore) {
                        itemInners.add(new ItemInner(VIEW_TYPE_LOAD_MORE));
                    }
                }
            }
            setItems(oldItems, itemInners);
        }

        void bindMonthHeader(MonthHeaderCell cell, ItemInner item) {
            String key = item.monthKey;
            boolean collapsed = collapsedMonths.contains(key);
            ArrayList<CacheModel.FileInfo> monthFiles = getMonthFilesList(key);
            int monthTotal = monthFiles == null ? 0 : monthFiles.size();
            cell.bind(item.monthTitle, collapsed, isMonthAllSelected(key), getMonthSelectedCount(key), monthTotal);
            Runnable toggle = () -> {
                if (collapsedMonths.contains(key)) {
                    collapsedMonths.remove(key);
                } else {
                    collapsedMonths.add(key);
                }
                update();
            };
            cell.setOnArrowClickListener(v -> toggle.run());
            cell.setOnToggleClickListener(toggle);
            cell.setOnSelectAllClickListener(v -> toggleMonthSelection(key));
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }
    }

    private class ItemInner extends AdapterWithDiffUtils.Item {

        CacheControlActivity.DialogFileEntities entities;
        CacheModel.FileInfo file;
        String monthKey;
        String monthTitle;

        public ItemInner(int viewType) {
            super(viewType, true);
        }

        public ItemInner(int viewType, CacheControlActivity.DialogFileEntities entities) {
            super(viewType, true);
            this.entities = entities;
        }

        public ItemInner(int viewType, CacheModel.FileInfo file) {
            super(viewType, true);
            this.file = file;
        }

        public ItemInner(int viewType, String monthKey, String monthTitle) {
            super(viewType, true);
            this.monthKey = monthKey;
            this.monthTitle = monthTitle;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            ItemInner itemInner = (ItemInner) o;
            if (viewType == itemInner.viewType) {
                if (viewType == VIEW_TYPE_CHAT && entities != null && itemInner.entities != null) {
                    return entities.dialogId == itemInner.entities.dialogId;
                }
                if (viewType == VIEW_TYPE_FILE_ENTRY && file != null && itemInner.file != null) {
                    return Objects.equals(file.file, itemInner.file.file);
                }
                if (viewType == VIEW_TYPE_MONTH || viewType == VIEW_TYPE_CHAT_CATEGORY) {
                    return Objects.equals(monthKey, itemInner.monthKey);
                }
                if (viewType == VIEW_TYPE_LOAD_MORE) {
                    return true;
                }
                return false;
            }
            return false;
        }
    }

    private class MediaAdapter extends BaseFilesAdapter {

        private SharedPhotoVideoCell2.SharedResources sharedResources;

        boolean isStories;
        private MediaAdapter(boolean stories) {
            super(stories ? PAGE_TYPE_STORIES : PAGE_TYPE_MEDIA);
            this.isStories = stories;
        }

        ArrayList<Object> photoEntries = new ArrayList<>();

        @Override
        void update() {
            super.update();
            photoEntries.clear();
            for (int i = 0; i < itemInners.size(); i++) {
                CacheModel.FileInfo file = itemInners.get(i).file;
                if (file == null) continue;
                photoEntries.add(createPhotoEntry(file));
            }
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == VIEW_TYPE_MONTH) {
                MonthHeaderCell header = new MonthHeaderCell(parent.getContext());
                header.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(header);
            }
            if (viewType == VIEW_TYPE_LOAD_MORE) {
                return createLoadMoreHolder(parent);
            }
            if (sharedResources == null) {
                sharedResources = new SharedPhotoVideoCell2.SharedResources(parent.getContext(), null);
            }
            SharedPhotoVideoCell2 view = new SharedPhotoVideoCell2(parent.getContext(), sharedResources, parentFragment.getCurrentAccount()) {
                @Override
                public void onCheckBoxPressed() {
                    CacheModel.FileInfo file = (CacheModel.FileInfo) getTag();
                    delegate.onItemSelected(null, file, true);
                }
            };
            view.setStyle(SharedPhotoVideoCell2.STYLE_CACHE);
            return new RecyclerListView.Holder(view);
        }

        CombinedDrawable thumb;
        private int storiesPointer;

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == VIEW_TYPE_MONTH) {
                bindMonthHeader((MonthHeaderCell) holder.itemView, itemInners.get(position));
                return;
            }
            if (holder.getItemViewType() == VIEW_TYPE_LOAD_MORE) {
                bindLoadMoreHolder(holder);
                return;
            }
            if (thumb == null) {
                thumb = new CombinedDrawable(new ColorDrawable(Theme.getColor(Theme.key_chat_attachPhotoBackground)), Theme.chat_attachEmptyDrawable);
                thumb.setFullsize(true);
            }
            SharedPhotoVideoCell2 cell = (SharedPhotoVideoCell2) holder.itemView;
            CacheModel.FileInfo file = itemInners.get(position).file;
            boolean animated = file == cell.getTag();
            cell.setTag(file);
            int size = (int) Math.max(100, AndroidUtilities.getRealScreenSize().x / AndroidUtilities.density);
            if (isStories) {
                boolean isVideo = file.file.getAbsolutePath().endsWith(".mp4");
                if (isVideo) {
                    cell.imageReceiver.setImage(ImageLocation.getForPath(file.file.getAbsolutePath()), size + "_" + size + "_pframe", thumb, null, null, 0);
                } else {
                    cell.imageReceiver.setImage(ImageLocation.getForPath(file.file.getAbsolutePath()), size + "_" + size, thumb, null, null, 0);
                }
                cell.storyId = Objects.hash(file.file.getAbsolutePath());
                cell.isStory = true;
                cell.setVideoText(AndroidUtilities.formatFileSize(file.size), true);
            } else if (file.type == TYPE_VIDEOS) {
                cell.imageReceiver.setImage(ImageLocation.getForPath("vthumb://" + 0 + ":" + file.file.getAbsolutePath()), size + "_" + size, thumb, null, null, 0);
                cell.setVideoText(AndroidUtilities.formatFileSize(file.size), true);
            } else {
                cell.imageReceiver.setImage(ImageLocation.getForPath("thumb://" + 0 + ":" + file.file.getAbsolutePath()), size + "_" + size, thumb, null, null, 0);
                cell.setVideoText(AndroidUtilities.formatFileSize(file.size), false);
            }
            cell.setCacheDate(getFileDateCached(file));
            cell.setChecked(cacheModel.isSelected(file), animated);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return false;
        }

        @Override
        public ArrayList<Object> getPhotos() {
            return photoEntries;
        }
    }

    private class DocumentsAdapter extends BaseFilesAdapter {

        private DocumentsAdapter() {
            super(PAGE_TYPE_DOCUMENTS);
        }

        ArrayList<Object> photoEntries = new ArrayList<>();

        @Override
        void update() {
            super.update();
            photoEntries.clear();
            for (int i = 0; i < itemInners.size(); i++) {
                CacheModel.FileInfo file = itemInners.get(i).file;
                if (file == null) continue;
                photoEntries.add(createPhotoEntry(file));
            }
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == VIEW_TYPE_MONTH) {
                MonthHeaderCell header = new MonthHeaderCell(parent.getContext());
                header.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(header);
            }
            if (viewType == VIEW_TYPE_LOAD_MORE) {
                return createLoadMoreHolder(parent);
            }
            CacheCell cacheCell = new CacheCell(parent.getContext()) {
                @Override
                public void onCheckBoxPressed() {
                    CacheModel.FileInfo file = (CacheModel.FileInfo) getTag();
                    delegate.onItemSelected(null, file, true);
                }
            };
            cacheCell.type = TYPE_DOCUMENTS;
            SharedDocumentCell cell = new SharedDocumentCell(parent.getContext(), SharedDocumentCell.VIEW_TYPE_CACHE, null);
            cacheCell.container.addView(cell);
            return new RecyclerListView.Holder(cacheCell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == VIEW_TYPE_MONTH) {
                bindMonthHeader((MonthHeaderCell) holder.itemView, itemInners.get(position));
                return;
            }
            if (holder.getItemViewType() == VIEW_TYPE_LOAD_MORE) {
                bindLoadMoreHolder(holder);
                return;
            }
            CacheCell cacheCell = (CacheCell) holder.itemView;
            SharedDocumentCell cell = (SharedDocumentCell) cacheCell.container.getChildAt(0);
            CacheModel.FileInfo file = itemInners.get(position).file;
            boolean animated = file == holder.itemView.getTag();
            boolean divider = position != itemInners.size() - 1;
            holder.itemView.setTag(file);
            long date = file.file.lastModified();
            String dateText = LocaleController.formatDateAudio(file.publishDate > 0 ? file.publishDate : date / 1000, true);

            cell.setTextAndValueAndTypeAndThumb(file.messageType == MessageObject.TYPE_ROUND_VIDEO ? LocaleController.getString(R.string.AttachRound) : file.file.getName(), dateText, Utilities.getExtension(file.file.getName()), null, 0, divider);
            if (!animated) {
                cell.setPhoto(file.file.getPath());
            }
            cell.getImageView().setRoundRadius(file.messageType == MessageObject.TYPE_ROUND_VIDEO ?  dp(20) : dp(4));
            cacheCell.drawDivider = divider;
            cacheCell.sizeTextView.setText(AndroidUtilities.formatFileSize(file.size));
            cacheCell.checkBox.setChecked(cacheModel.isSelected(file), animated);
        }

        @Override
        public ArrayList<Object> getPhotos() {
            return photoEntries;
        }

    }

    private class MusicAdapter extends BaseFilesAdapter {

        private MusicAdapter() {
            super(PAGE_TYPE_MUSIC);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == VIEW_TYPE_MONTH) {
                MonthHeaderCell header = new MonthHeaderCell(parent.getContext());
                header.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(header);
            }
            if (viewType == VIEW_TYPE_LOAD_MORE) {
                return createLoadMoreHolder(parent);
            }
            CacheCell cacheCell = new CacheCell(parent.getContext()) {
                @Override
                public void onCheckBoxPressed() {
                    CacheModel.FileInfo file = (CacheModel.FileInfo) getTag();
                    delegate.onItemSelected(null, file, true);
                }
            };
            cacheCell.type = TYPE_MUSIC;
            SharedAudioCell cell = new SharedAudioCell(parent.getContext(), SharedDocumentCell.VIEW_TYPE_DEFAULT, null) {
                @Override
                public void didPressedButton() {
                    openItem((CacheModel.FileInfo) cacheCell.getTag(), cacheCell);
                }
            };
            cell.setCheckForButtonPress(true);
            cacheCell.container.addView(cell);
            return new RecyclerListView.Holder(cacheCell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == VIEW_TYPE_MONTH) {
                bindMonthHeader((MonthHeaderCell) holder.itemView, itemInners.get(position));
                return;
            }
            if (holder.getItemViewType() == VIEW_TYPE_LOAD_MORE) {
                bindLoadMoreHolder(holder);
                return;
            }
            CacheCell cacheCell = (CacheCell) holder.itemView;
            SharedAudioCell cell = (SharedAudioCell) cacheCell.container.getChildAt(0);
            CacheModel.FileInfo fileInfo = itemInners.get(position).file;
            boolean animated = fileInfo == cacheCell.getTag();
            boolean divider = position != itemInners.size() - 1;
            cacheCell.setTag(fileInfo);

            checkMessageObjectForAudio(fileInfo, position);
            cell.setMessageObject(fileInfo.messageObject, divider);
            cell.showName(!fileInfo.metadata.loading, animated);
            cacheCell.drawDivider = divider;
            cacheCell.sizeTextView.setText(AndroidUtilities.formatFileSize(fileInfo.size));
            cacheCell.checkBox.setChecked(cacheModel.isSelected(fileInfo), animated);
        }

        public ArrayList<MessageObject> createPlaylist() {
            ArrayList<MessageObject> playlist = new ArrayList<>();
            for (int i = 0; i < itemInners.size(); i++) {
                CacheModel.FileInfo info = itemInners.get(i).file;
                if (info == null) continue;
                checkMessageObjectForAudio(info, i);
                playlist.add(info.messageObject);
            }
            return playlist;
        }
    }

    private void checkMessageObjectForAudio(CacheModel.FileInfo fileInfo, int position) {
        if (fileInfo.messageObject == null) {
            TLRPC.TL_message message = new TLRPC.TL_message();
            message.out = true;
            message.id = position;
            message.peer_id = new TLGen_Peer_peerUser();
            message.from_id = new TLGen_Peer_peerUser();
            message.peer_id.user_id = message.from_id.user_id = UserConfig.getInstance(parentFragment.getCurrentAccount()).getClientUserId();
            message.date = (int) (System.currentTimeMillis() / 1000);
            message.message = "";
            message.attachPath = fileInfo.file.getPath();
            message.media = new TLRPC.TL_messageMediaDocument();
            message.media.flags |= 3;
            message.media.document = new TLRPC.TL_document();
            message.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA | TLRPC.MESSAGE_FLAG_HAS_FROM_ID;
            message.dialog_id = fileInfo.dialogId;

            String ext = FileLoader.getFileExtension(fileInfo.file);

            message.media.document.id = 0;
            message.media.document.access_hash = 0;
            message.media.document.file_reference = new byte[0];
            message.media.document.date = message.date;
            message.media.document.mime_type = "audio/" + (ext.length() > 0 ? ext : "mp3");
            message.media.document.size = fileInfo.size;
            message.media.document.dc_id = 0;

            TLRPC.TL_documentAttributeAudio attributeAudio = new TLRPC.TL_documentAttributeAudio();

            if (fileInfo.metadata == null) {
                fileInfo.metadata = new CacheModel.FileInfo.FileMetadata();
                fileInfo.metadata.loading = true;
                Utilities.globalQueue.postRunnable(() -> {
                    MediaMetadataRetriever mediaMetadataRetriever = null;
                    String title = "";
                    String author = "";
                    try {
                        mediaMetadataRetriever = new MediaMetadataRetriever();
                        Uri uri = Uri.fromFile(fileInfo.file);
                        mediaMetadataRetriever.setDataSource(getContext(), uri);

                        title = mediaMetadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                        author = mediaMetadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                    } catch (Exception e) {
                        FileLog.e(e);
                    } finally {
                        try {
                            if (mediaMetadataRetriever != null) {
                                mediaMetadataRetriever.release();
                            }
                        } catch (Throwable e) {

                        }
                    }
                    String finalTitle = title;
                    String finalAuthor = author;
                    AndroidUtilities.runOnUIThread(() -> {
                        fileInfo.metadata.loading = false;
                        attributeAudio.title = fileInfo.metadata.title = finalTitle;
                        attributeAudio.performer = fileInfo.metadata.author = finalAuthor;
                        updateRow(fileInfo, PAGE_TYPE_MUSIC);
                    });
                });

            }
            attributeAudio.flags |= 3;
            message.media.document.attributes.add(attributeAudio);


            TLRPC.TL_documentAttributeFilename fileName = new TLRPC.TL_documentAttributeFilename();
            fileName.file_name = fileInfo.file.getName();
            message.media.document.attributes.add(fileName);

            fileInfo.messageObject = new MessageObject(parentFragment.getCurrentAccount(), message, false, false);
            fileInfo.messageObject.mediaExists = true;
        }
    }

    private void updateRow(CacheModel.FileInfo fileInfo, int pageType) {
        for (int i = 0; i < viewPagerFixed.getViewPages().length; i++) {
            RecyclerListView recyclerListView = getPageListView(viewPagerFixed.getViewPages()[i]);
            if (recyclerListView != null && ((BaseAdapter)recyclerListView.getAdapter()).type == pageType) {
                BaseAdapter adapter = (BaseAdapter) recyclerListView.getAdapter();
                for (int k = 0; k < adapter.itemInners.size(); k++) {
                    if (adapter.itemInners.get(k).file == fileInfo && fileInfo != null) {
                        adapter.notifyItemChanged(k);
                        break;
                    }
                }
            }
        }
    }

    Delegate delegate;

    public void setDelegate(Delegate delegate) {
        this.delegate = delegate;
    }

    public interface Delegate {
        void onItemSelected(CacheControlActivity.DialogFileEntities entities, CacheModel.FileInfo fileInfo, boolean longPress);

        void clear();

        void clearSelection();

        default void dismiss() {

        }

        default void onSelectionChanged() {

        }
    }

    private class BasePlaceProvider extends PhotoViewer.EmptyPhotoViewerProvider {

        RecyclerListView recyclerListView;
        private ArrayList<Long> publishDates;

        public void setRecyclerListView(RecyclerListView recyclerListView) {
            this.recyclerListView = recyclerListView;
        }

        public void setPublishDates(ArrayList<Long> dates) {
            publishDates = dates;
        }

        @Override
        public CharSequence getSubtitleFor(int i) {
            if (publishDates != null && i >= 0 && i < publishDates.size()) {
                long date = publishDates.get(i);
                if (date > 0) {
                    return LocaleController.formatDateAudio(date, false);
                }
            }
            return null;
        }

        @Override
        public PhotoViewer.PlaceProviderObject getPlaceForPhoto(MessageObject messageObject, TLRPC.FileLocation fileLocation, int index, boolean needPreview, boolean closing) {
            SharedPhotoVideoCell2 cell = getCellForIndex(index);
            if (cell != null) {
                int[] coords = new int[2];
                cell.getLocationInWindow(coords);
                PhotoViewer.PlaceProviderObject object = new PhotoViewer.PlaceProviderObject();
                object.viewX = coords[0];
                object.viewY = coords[1];
                object.parentView = recyclerListView;
                object.imageReceiver = cell.imageReceiver;
                object.thumb = object.imageReceiver.getBitmapSafe();
                object.scale = cell.getScaleX();
                return object;
            }
            return null;
        }
    }

    private class VoiceAdapter extends BaseFilesAdapter {

        private VoiceAdapter() {
            super(PAGE_TYPE_VOICE);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == VIEW_TYPE_MONTH) {
                MonthHeaderCell header = new MonthHeaderCell(parent.getContext());
                header.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(header);
            }
            if (viewType == VIEW_TYPE_LOAD_MORE) {
                return createLoadMoreHolder(parent);
            }
            SharedDocumentCell cell = new SharedDocumentCell(parent.getContext(), SharedDocumentCell.VIEW_TYPE_DEFAULT, null);
            return new RecyclerListView.Holder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == VIEW_TYPE_MONTH) {
                bindMonthHeader((MonthHeaderCell) holder.itemView, itemInners.get(position));
                return;
            }
            if (holder.getItemViewType() == VIEW_TYPE_LOAD_MORE) {
                bindLoadMoreHolder(holder);
                return;
            }
            SharedDocumentCell cell = (SharedDocumentCell) holder.itemView;
            CacheModel.FileInfo file = itemInners.get(position).file;
            boolean animated = file == cell.getTag();
            cell.setTag(file);
            cell.setTextAndValueAndTypeAndThumb(file.file.getName(), AndroidUtilities.formatFileSize(file.size), Utilities.getExtension(file.file.getName()), null, 0, true);
            cell.setPhoto(file.file.getPath());
            cell.setChecked(cacheModel.isSelected(file), animated);
        }
    }

    private class FastScrollBar extends View {
        final RecyclerListView list;
        final FastScrollDateStyle dateStyle;
        boolean dragging;
        float dragOffset;
        boolean active = true;
        boolean visible;
        private final Runnable hideRunnable = () -> { if (!dragging) hideBar(); };

        FastScrollBar(Context context, RecyclerListView list) {
            super(context);
            this.list = list;
            this.dateStyle = new FastScrollDateStyle(context);
            setClickable(true);
            setVisibility(INVISIBLE);
        }

        void setBarActive(boolean active) {
            this.active = active;
            if (!active) {
                visible = false;
                removeCallbacks(hideRunnable);
                setVisibility(INVISIBLE);
            } else if (visible) {
                setVisibility(VISIBLE);
            }
        }

        void onScrollChanged() {
            if (!active) return;
            visible = true;
            if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
            invalidate();
            if (!dragging) scheduleHide();
        }

        void scheduleHide() {
            removeCallbacks(hideRunnable);
            postDelayed(hideRunnable, 1200);
        }

        private void hideBar() {
            if (dragging || !active) return;
            visible = false;
            setVisibility(INVISIBLE);
        }

        private float getBarLeft() {
            float w = dateStyle.getThumbWidth();
            return getWidth() - dateStyle.getThumbEdgeInset() - w;
        }

        private String getBrowsingDateText() {
            if (!(list.getAdapter() instanceof BaseFilesAdapter)) return null;
            BaseFilesAdapter adapter = (BaseFilesAdapter) list.getAdapter();
            RecyclerView.LayoutManager lm = list.getLayoutManager();
            if (!(lm instanceof LinearLayoutManager)) return null;
            int first = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
            if (first == RecyclerView.NO_POSITION || adapter.itemInners.isEmpty()) return null;
            int pos = Math.max(0, Math.min(first, adapter.itemInners.size() - 1));
            CacheModel.FileInfo file = null;
            for (int i = pos; i < adapter.itemInners.size(); i++) {
                ItemInner it = adapter.itemInners.get(i);
                if (it.viewType == VIEW_TYPE_FILE_ENTRY && it.file != null) {
                    file = it.file;
                    break;
                }
                if (it.viewType == VIEW_TYPE_MONTH && i > pos) break;
            }
            if (file == null) {
                for (int i = pos - 1; i >= 0; i--) {
                    ItemInner it = adapter.itemInners.get(i);
                    if (it.viewType == VIEW_TYPE_FILE_ENTRY && it.file != null) {
                        file = it.file;
                        break;
                    }
                }
            }
            if (file == null) return null;
            long dateSeconds = adapter.getFileDateCached(file);
            if (dateSeconds <= 0) return null;
            return new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(dateSeconds * 1000L));
        }

        private float getTrackTop() {
            return list.getPaddingTop();
        }

        private float getTrackBottom() {
            return Math.max(getTrackTop(), getHeight() - list.getPaddingBottom());
        }

        private float getThumbTop() {
            int range = list.computeVerticalScrollRange();
            int extent = list.computeVerticalScrollExtent();
            int offset = list.computeVerticalScrollOffset();
            float trackTop = getTrackTop();
            float trackBottom = getTrackBottom();
            float h = trackBottom - trackTop;
            if (range <= extent || extent <= 0 || h <= 0) return -1f;
            float thumbH = dateStyle.getThumbHeight();
            float maxScroll = range - extent;
            return trackTop + (maxScroll > 0 ? (h - thumbH) * offset / maxScroll : 0);
        }

        private boolean isInsideThumb(float x, float y) {
            float thumbTop = getThumbTop();
            if (thumbTop < 0f) return false;
            int range = list.computeVerticalScrollRange();
            int extent = list.computeVerticalScrollExtent();
            float trackTop = getTrackTop();
            float trackBottom = getTrackBottom();
            float h = trackBottom - trackTop;
            float thumbH = dateStyle.getThumbHeight();
            float w = dateStyle.getThumbWidth();
            float left = getBarLeft();
            return x >= left - dp(10) && x <= left + w + dp(10)
                    && y >= thumbTop - dp(4) && y <= Math.min(thumbTop + thumbH, trackBottom) + dp(4);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int range = list.computeVerticalScrollRange();
            int extent = list.computeVerticalScrollExtent();
            int offset = list.computeVerticalScrollOffset();
            float trackTop = getTrackTop();
            float trackBottom = getTrackBottom();
            float h = trackBottom - trackTop;
            if (range <= 0 || extent <= 0 || range <= extent || h <= 0) return;
            float thumbH = dateStyle.getThumbHeight();
            float maxScroll = range - extent;
            float top = trackTop + (maxScroll > 0 ? (h - thumbH) * offset / maxScroll : 0);
            float w = dateStyle.getThumbWidth();
            float left = getBarLeft();
            dateStyle.drawThumb(canvas, left, top, left + w, top + thumbH);
            if (dragging) {
                String date = getBrowsingDateText();
                if (date != null && !date.isEmpty()) {
                    dateStyle.drawDateBubble(canvas, date, left, top + thumbH / 2f, trackTop + dp(2), trackBottom - dp(2), getWidth(), false);
                }
            }
        }

        void updateScroll(float y) {
            int range = list.computeVerticalScrollRange();
            int extent = list.computeVerticalScrollExtent();
            float trackTop = getTrackTop();
            float trackBottom = getTrackBottom();
            float h = trackBottom - trackTop;
            if (range <= extent || h <= 0) return;
            float thumbH = dateStyle.getThumbHeight();
            float fraction = (y - dragOffset - trackTop) / Math.max(1f, h - thumbH);
            fraction = Math.max(0f, Math.min(1f, fraction));
            int target = (int) (fraction * (range - extent));
            int delta = target - list.computeVerticalScrollOffset();
            if (delta != 0) list.scrollBy(0, delta);
            invalidate();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !isInsideThumb(event.getX(), event.getY())) {
                return false;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    removeCallbacks(hideRunnable);
                    visible = true;
                    if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
                    dragOffset = dateStyle.getThumbHeight() / 2f;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) updateScroll(event.getY());
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    dragOffset = 0f;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    scheduleHide();
                    invalidate();
                    return true;
            }
            return super.onTouchEvent(event);
        }
    }

    private class LoadMoreCell extends FrameLayout {
        final TextView button;

        LoadMoreCell(Context context) {
            super(context);
            setPadding(dp(12), dp(8), dp(12), dp(8));
            button = new TextView(context);
            button.setText("继续加载");
            button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(12), dp(12), dp(12), dp(12));
            ThemeBind.textColor(button, Theme.key_windowBackgroundWhiteBlueText);
            button.setBackground(Theme.createRoundRectDrawable(dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
            addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind(OnClickListener listener) {
            button.setOnClickListener(listener);
            setOnClickListener(listener);
        }
    }

    private class MonthHeaderCell extends FrameLayout {
        final TextView arrowView;
        final TextView titleView;
        final TextView countView;
        final TextView selectAllView;
        final GestureDetector gestureDetector;
        OnClickListener arrowClickListener;
        Runnable toggleClickListener;

        public MonthHeaderCell(Context context) {
            super(context);
            setClickable(true);
            setPadding(dp(4), dp(4), dp(4), dp(4));
            setBackground(Theme.createRoundRectDrawable(dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
            gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (arrowClickListener != null && isPointInView(arrowView, e)) {
                        arrowClickListener.onClick(arrowView);
                        return true;
                    }
                    return false;
                }

                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (toggleClickListener != null && !isPointInView(selectAllView, e)) {
                        toggleClickListener.run();
                        return true;
                    }
                    return false;
                }
            });
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            arrowView = new TextView(context);
            arrowView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            arrowView.setGravity(Gravity.CENTER);
            arrowView.setPadding(dp(8), dp(4), dp(8), dp(4));
            ThemeBind.textColor(arrowView, Theme.key_windowBackgroundWhiteGrayText2);
            arrowView.setClickable(false);
            row.addView(arrowView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setSingleLine(true);
            titleView.setPadding(dp(4), dp(4), 0, dp(4));
            ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteGrayText2);
            row.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            countView = new TextView(context);
            countView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            countView.setSingleLine(true);
            countView.setPadding(dp(6), dp(4), dp(2), dp(4));
            ThemeBind.textColor(countView, Theme.key_windowBackgroundWhiteGrayText2);
            row.addView(countView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            selectAllView = new TextView(context);
            selectAllView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            selectAllView.setPadding(dp(10), dp(4), dp(10), dp(4));
            ThemeBind.textColor(selectAllView, Theme.key_windowBackgroundWhiteBlueText);
            selectAllView.setClickable(true);
            row.addView(selectAllView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind(String title, boolean collapsed, boolean allSelected, int selectedCount, int totalCount) {
            arrowView.setText(collapsed ? "▸" : "▾");
            titleView.setText(title);
            countView.setText("已选 " + selectedCount + "/" + totalCount);
            selectAllView.setText(allSelected ? "取消全选" : "全选");
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            gestureDetector.onTouchEvent(ev);
            return super.dispatchTouchEvent(ev);
        }

        boolean isPointInView(View view, MotionEvent e) {
            int[] loc = new int[2];
            view.getLocationInWindow(loc);
            return e.getRawX() >= loc[0] && e.getRawX() < loc[0] + view.getWidth()
                    && e.getRawY() >= loc[1] && e.getRawY() < loc[1] + view.getHeight();
        }

        void setOnArrowClickListener(OnClickListener listener) {
            arrowClickListener = listener;
        }

        void setOnToggleClickListener(Runnable listener) {
            toggleClickListener = listener;
        }

        void setOnSelectAllClickListener(OnClickListener listener) {
            selectAllView.setOnClickListener(listener);
        }
    }

    private class CategoryHeaderCell extends FrameLayout {
        final TextView arrowView;
        final TextView titleView;
        final GestureDetector gestureDetector;
        Runnable toggleClickListener;

        public CategoryHeaderCell(Context context) {
            super(context);
            setClickable(true);
            setPadding(dp(4), dp(4), dp(4), dp(4));
            setBackground(Theme.createRoundRectDrawable(dp(8), Theme.getColor(Theme.key_windowBackgroundGray)));
            gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (toggleClickListener != null) {
                        toggleClickListener.run();
                        return true;
                    }
                    return false;
                }
            });
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            arrowView = new TextView(context);
            arrowView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            arrowView.setGravity(Gravity.CENTER);
            arrowView.setPadding(dp(8), dp(6), dp(8), dp(6));
            ThemeBind.textColor(arrowView, Theme.key_windowBackgroundWhiteGrayText2);
            row.addView(arrowView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            titleView = new TextView(context);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setSingleLine(true);
            titleView.setPadding(dp(4), dp(6), 0, dp(6));
            ThemeBind.textColor(titleView, Theme.key_windowBackgroundWhiteBlackText);
            row.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        }

        void bind(String title, boolean collapsed) {
            arrowView.setText(collapsed ? "▸" : "▾");
            titleView.setText(title);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            gestureDetector.onTouchEvent(ev);
            return super.dispatchTouchEvent(ev);
        }

        void setOnToggleClickListener(Runnable listener) {
            toggleClickListener = listener;
        }
    }

    private class CacheCell extends FrameLayout {

        CheckBox2 checkBox;
        FrameLayout container;
        TextView sizeTextView;
        boolean drawDivider;
        int type;

        public CacheCell(@NonNull Context context) {
            super(context);
            checkBox = new CheckBox2(context, 21);
            checkBox.setDrawBackgroundAsArc(14);
            checkBox.setColor(Theme.key_checkbox, Theme.key_radioBackground, Theme.key_checkboxCheck);
            View checkBoxClickableView = new View(getContext());
            checkBoxClickableView.setOnClickListener(v -> {
                onCheckBoxPressed();
            });
            container = new FrameLayout(context);

            sizeTextView = new TextView(context);
            sizeTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            sizeTextView.setGravity(Gravity.RIGHT);
            ThemeBind.textColor(sizeTextView, Theme.key_windowBackgroundWhiteBlueText);

            if (LocaleController.isRTL) {
                addView(checkBox, LayoutHelper.createFrame(24, 24, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 18, 0));
                addView(checkBoxClickableView, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                addView(container, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 90, 0, 40, 0));
                addView(sizeTextView, LayoutHelper.createFrame(69, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
            } else {
                addView(checkBox, LayoutHelper.createFrame(24, 24, Gravity.LEFT | Gravity.CENTER_VERTICAL, 18, 0, 0, 0));
                addView(checkBoxClickableView, LayoutHelper.createFrame(40, 40, Gravity.LEFT | Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
                addView(container, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 48, 0, 90, 0));
                addView(sizeTextView, LayoutHelper.createFrame(69, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 21, 0));
            }
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (drawDivider) {
                if (LocaleController.isRTL) {
                    canvas.drawLine(0, getMeasuredHeight() - 1, getMeasuredWidth() - dp(48), getMeasuredHeight() - 1, Theme.dividerPaint);
                } else {
                    canvas.drawLine(getMeasuredWidth() - dp(90), getMeasuredHeight() - 1, getMeasuredWidth(), getMeasuredHeight() - 1, Theme.dividerPaint);
                }
            }
        }

        public void onCheckBoxPressed() {

        }
    }

    public static boolean fileIsMedia(File file) {
        String name = file.getName().toLowerCase();
        return file.getName().endsWith("mp4") || file.getName().endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".gif");
    }

    @Override
    public void updateColors() {
        try {
            backDrawable.setColor(Theme.getColor(Theme.key_actionBarActionModeDefaultIcon));
            invalidate();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
