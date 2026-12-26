package org.telegram.ui;

import android.content.Context;
import android.os.Bundle;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.CombinedDrawable;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SiblingRecyclerPagerLayout;
import org.telegram.ui.Components.StorageDiagramView;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Storage.CacheModel;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

public class CacheDetailFragment extends BaseFragment {

    private final CacheControlActivity parentActivity;
    CacheControlActivity.DialogFileEntities entities;
    private final CacheModel cacheModel;
    private StorageDiagramView circleDiagramView;
    private CacheControlActivity.ClearCacheButton button;
    private StorageDiagramView.ClearViewData[] clearViewData = new StorageDiagramView.ClearViewData[8];
    CheckBoxCell[] checkBoxes = new CheckBoxCell[8];

    private LinearLayout linearLayout;
    private CachedMediaLayout cachedMediaLayout;
    private RecyclerListView outerListView;
    private SiblingRecyclerPagerLayout scrollCoordinator;
    private FrameLayout tabsContainer;
    private int contentInsetTop;
    private int contentInsetBottom;
    private int cachePagerRow = RecyclerView.NO_POSITION;
    long dialogId;
    private ActionBarMenuSubItem sortSizeItem;
    private ActionBarMenuSubItem sortDownloadItem;
    private ActionBarMenuSubItem sortPublishItem;
    private ActionBarMenuSubItem filterAllItem;
    private ActionBarMenuSubItem filterPhotoItem;
    private ActionBarMenuSubItem filterVideoItem;
    private int mediaFilter;

    private int savedFirstVisible = -1;
    private int savedFirstTop = 0;

    public CacheDetailFragment(CacheControlActivity parentActivity, CacheControlActivity.DialogFileEntities entities, CacheModel cacheModel) {
        this.parentActivity = parentActivity;
        this.entities = entities;
        this.cacheModel = cacheModel;
        this.dialogId = entities.dialogId;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        contentInsetTop = top;
        contentInsetBottom = bottom;
        setListViewParams(top, bottom);
    }

    private void setListViewParams(int insetTop, int insetBottom) {
        if (outerListView == null) {
            return;
        }
        final int paddingTop = ActionBar.getCurrentActionBarHeight() / 2;
        final int mT = Math.min(-AndroidUtilities.dp(8), insetTop - AndroidUtilities.dp(48));
        final int pT = insetTop + paddingTop - mT;
        final int mB = Math.min(-AndroidUtilities.dp(8), insetBottom - AndroidUtilities.dp(48));
        final int pB = insetBottom - mB;
        AndroidUtilities.setViewLayoutMargins(outerListView, 0, mT, 0, mB);
        outerListView.setPadding(0, pT, 0, pB);
        if (scrollCoordinator != null) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) outerListView.getLayoutParams();
            scrollCoordinator.setVerticalBleed(-margins.topMargin, -margins.bottomMargin);
            scrollCoordinator.invalidateGeometry();
        }
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(getMessagesController().getFullName(dialogId));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == 10 || id == 11 || id == 12) {
                    int mode = id == 10 ? CacheModel.SORT_MODE_SIZE : (id == 11 ? CacheModel.SORT_MODE_DOWNLOAD : CacheModel.SORT_MODE_PUBLISH);
                    CacheModel.setSortMode(mode);
                    cacheModel.sortByCurrentMode();
                    updateSortMenu();
                    if (cachedMediaLayout != null) {
                        cachedMediaLayout.update();
                    }
                } else if (id == 20 || id == 21 || id == 22) {
                    mediaFilter = id == 21 ? 1 : (id == 22 ? 2 : 0);
                    updateMediaFilterMenu();
                    if (cachedMediaLayout != null) {
                        cachedMediaLayout.setMediaFilter(mediaFilter);
                    }
                }
            }
        });

        ActionBarMenuItem sortItem = simpleActionBar.createMenu().addItem(9, R.drawable.ic_ab_other);
        sortSizeItem = sortItem.addSubItem(10, 0, "按大小排序", true);
        sortDownloadItem = sortItem.addSubItem(11, 0, "按下载时间排序", true);
        sortPublishItem = sortItem.addSubItem(12, 0, "按发布时间排序", true);
        updateSortMenu();
        ActionBarMenuItem filterItem = simpleActionBar.createMenu().addItem(13, R.drawable.ic_ab_other);
        filterAllItem = filterItem.addSubItem(20, 0, "全部媒体", true);
        filterPhotoItem = filterItem.addSubItem(21, 0, "仅图片", true);
        filterVideoItem = filterItem.addSubItem(22, 0, "仅视频", true);
        updateMediaFilterMenu();

        buildHeader(context);

        scrollCoordinator = new SiblingRecyclerPagerLayout(context);
        scrollCoordinator.setDebugLoggingEnabled(false);
        scrollCoordinator.setCommonInsetsManagedExternally(true);
        scrollCoordinator.setGeometry(new SiblingRecyclerPagerLayout.Geometry() {
            @Override
            public float tabsPinnedTop(SiblingRecyclerPagerLayout parent) {
                return Math.max(0, BaseFragmentSimpleGlass.getPillGlassTop(contentInsetTop) - AndroidUtilities.dp(9.66f));
            }

            @Override
            public int pageBottomInset(SiblingRecyclerPagerLayout parent) {
                return contentInsetBottom;
            }
        });

        cachedMediaLayout = new CachedMediaLayout(context, this, glassEngine, scrollCoordinator);
        cachedMediaLayout.setCacheModel(cacheModel);
        cachedMediaLayout.setDelegate(new CachedMediaLayout.Delegate() {
            @Override
            public void onItemSelected(CacheControlActivity.DialogFileEntities entities, CacheModel.FileInfo fileInfo, boolean longPress) {
                if (fileInfo != null) {
                    cacheModel.toggleSelect(fileInfo);
                    cachedMediaLayout.updateVisibleRows();
                    syncCheckBoxes();
                    long totalSize = circleDiagramView.updateDescription();
                    button.setSize(true, totalSize);
                    circleDiagramView.update(true);
                }
            }

            @Override
            public void onSelectionChanged() {
                if (cachedMediaLayout != null) {
                    cachedMediaLayout.updateVisibleRows();
                }
                syncCheckBoxes();
                long totalSize = circleDiagramView.updateDescription();
                button.setSize(true, totalSize);
                circleDiagramView.update(true);
            }

            @Override
            public void clear() {
            }

            @Override
            public void clearSelection() {
            }
        });

        createButton();

        fragmentView = scrollCoordinator;
        FrameLayout frameLayout = scrollCoordinator;
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        outerListView = new RecyclerListView(context);
        outerListView.setClipToPadding(false);
        outerListView.setVerticalScrollBarEnabled(false);
        outerListView.setLayoutManager(scrollCoordinator.createCommonLayoutManager(context));
        cachePagerRow = cacheModel.isEmpty() ? RecyclerView.NO_POSITION : 1;
        scrollCoordinator.setCommonRecyclerView(outerListView, () -> cachePagerRow);
        outerListView.setClipToPadding(false);
        outerListView.setAdapter(new RecyclerListView.SelectionAdapter() {
            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return false;
            }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View view;
                if (viewType == 0) {
                    view = linearLayout;
                } else {
                    view = scrollCoordinator.createBoundarySpacer(parent.getContext());
                }
                return new RecyclerListView.Holder(view);
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            }

            @Override
            public int getItemViewType(int position) {
                return position;
            }

            @Override
            public int getItemCount() {
                return cacheModel.isEmpty() ? 1 : 2;
            }
        });

        tabsContainer = cachedMediaLayout.takeTabsContainer();
        tabsContainer.setBackground(getBaseSimpleGlass().factory
                .create(tabsContainer)
                .setColorProvider(BlurredBackgroundProviderImpl.simpleActionBar(resourceProvider))
                .setPadding(AndroidUtilities.dp(9.66f))
                .setRadius(AndroidUtilities.dp(18)));
        scrollCoordinator.setPager(cachedMediaLayout, cachedMediaLayout.getViewPager(), cachedMediaLayout::getPageListView);
        scrollCoordinator.setTabs(tabsContainer, LayoutHelper.WRAP_CONTENT);
        tabsContainer.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, -4, 0, -4, 0));
        simpleActionBar.bringToFront();
        tabsContainer.bringToFront();

        getBaseSimpleGlass().setViews(frameLayout, outerListView, simpleActionBar, resourceProvider);

        FrameLayout.LayoutParams blp = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 72, Gravity.BOTTOM);
        blp.bottomMargin = AndroidUtilities.navigationBarHeight;
        frameLayout.addView(button, blp);

        setListViewParams(contentInsetTop, contentInsetBottom);
        return fragmentView;
    }

    private void buildHeader(Context context) {
        linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(LinearLayout.VERTICAL);
        circleDiagramView = new StorageDiagramView(context, entities.dialogId) {
            @Override
            protected void onAvatarClick() {
                if (dialogId == 0) {
                    return;
                }
                Bundle args = new Bundle();
                if (dialogId > 0) {
                    args.putLong("user_id", dialogId);
                } else {
                    args.putLong("chat_id", -dialogId);
                }
                presentFragment(new ProfileActivity(args, null));
            }
        };
        linearLayout.addView(circleDiagramView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 16));
        CheckBoxCell lastCreatedCheckbox = null;
        for (int a = 0; a < 8; a++) {
            long size = 0;
            String name;
            int color;
            if (a == CacheControlActivity.TYPE_PHOTOS) {
                name = LocaleController.getString(R.string.LocalPhotoCache);
                color = Theme.key_statisticChartLine_lightblue;
            } else if (a == CacheControlActivity.TYPE_VIDEOS) {
                name = LocaleController.getString(R.string.LocalVideoCache);
                color = Theme.key_statisticChartLine_blue;
            } else if (a == CacheControlActivity.TYPE_DOCUMENTS) {
                name = LocaleController.getString(R.string.LocalDocumentCache);
                color = Theme.key_statisticChartLine_green;
            } else if (a == CacheControlActivity.TYPE_MUSIC) {
                name = LocaleController.getString(R.string.LocalMusicCache);
                color = Theme.key_statisticChartLine_red;
            } else if (a == CacheControlActivity.TYPE_VOICE) {
                name = LocaleController.getString(R.string.LocalAudioCache);
                color = Theme.key_statisticChartLine_lightgreen;
            } else if (a == CacheControlActivity.TYPE_ANIMATED_STICKERS_CACHE) {
                name = LocaleController.getString(R.string.LocalStickersCache);
                color = Theme.key_statisticChartLine_orange;
            } else if (a == CacheControlActivity.TYPE_STORIES) {
                name = LocaleController.getString(R.string.LocalStoriesCache);
                color = Theme.key_statisticChartLine_indigo;
            } else {
                name = LocaleController.getString(R.string.LocalMiscellaneousCache);
                color = Theme.key_statisticChartLine_purple;
            }
            CacheControlActivity.FileEntities fileEntities = entities.entitiesByType.get(a);
            if (fileEntities != null) {
                size = fileEntities.totalSize;
            }
            if (size > 0) {
                clearViewData[a] = new StorageDiagramView.ClearViewData(circleDiagramView);
                clearViewData[a].size = size;
                clearViewData[a].colorKey = color;
                CheckBoxCell checkBoxCell = new CheckBoxCell(context, 4, 21, null);
                lastCreatedCheckbox = checkBoxCell;
                checkBoxCell.setTag(a);
                checkBoxCell.setBackgroundDrawable(Theme.getSelectorDrawable(false));
                linearLayout.addView(checkBoxCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));
                checkBoxCell.setText(name, AndroidUtilities.formatFileSize(size), true, true);
                if (checkBoxCell.getTextView() != null) {
                    ThemeBind.textColor(checkBoxCell.getTextView(), Theme.key_dialogTextBlack);
                } else {
                    checkBoxCell.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                }
                checkBoxCell.setCheckBoxColor(color, Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_checkboxCheck);
                checkBoxCell.setOnClickListener(v -> {
                    CheckBoxCell cell = (CheckBoxCell) v;
                    int num = (Integer) cell.getTag();
                    clearViewData[num].setClear(!clearViewData[num].clear);
                    cell.setChecked(clearViewData[num].clear, true);
                    cacheModel.allFilesSelcetedByType(num, clearViewData[num].clear);
                    if (cachedMediaLayout != null) {
                        cachedMediaLayout.update();
                    }
                    long totalSize = circleDiagramView.updateDescription();
                    if (button != null) {
                        button.setSize(true, totalSize);
                    }
                    circleDiagramView.update(true);
                });
                checkBoxes[a] = checkBoxCell;
            } else {
                clearViewData[a] = null;
                checkBoxes[a] = null;
            }
        }
        if (lastCreatedCheckbox != null) {
            lastCreatedCheckbox.setNeedDivider(false);
        }
        circleDiagramView.setData(cacheModel, clearViewData);

        TextView openChatView = new TextView(context);
        openChatView.setText("打开对话");
        openChatView.setGravity(Gravity.CENTER);
        openChatView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        openChatView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        openChatView.setBackgroundDrawable(Theme.getSelectorDrawable(false));
        ThemeBind.textColor(openChatView, Theme.key_windowBackgroundWhiteBlueText);
        openChatView.setOnClickListener(v -> {
            if (dialogId == 0) {
                return;
            }
            Bundle args = new Bundle();
            if (dialogId > 0) {
                args.putLong("user_id", dialogId);
            } else {
                args.putLong("chat_id", -dialogId);
            }
            presentFragment(new ChatActivity(args));
        });
        linearLayout.addView(openChatView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
    }

    private void syncCheckBoxes() {
        if (checkBoxes[CacheControlActivity.TYPE_PHOTOS] != null) {
            checkBoxes[CacheControlActivity.TYPE_PHOTOS].setChecked(clearViewData[CacheControlActivity.TYPE_PHOTOS].clear = cacheModel.allPhotosSelected, true);
        }
        if (checkBoxes[CacheControlActivity.TYPE_VIDEOS] != null) {
            checkBoxes[CacheControlActivity.TYPE_VIDEOS].setChecked(clearViewData[CacheControlActivity.TYPE_VIDEOS].clear = cacheModel.allVideosSelected, true);
        }
        if (checkBoxes[CacheControlActivity.TYPE_DOCUMENTS] != null) {
            checkBoxes[CacheControlActivity.TYPE_DOCUMENTS].setChecked(clearViewData[CacheControlActivity.TYPE_DOCUMENTS].clear = cacheModel.allDocumentsSelected, true);
        }
        if (checkBoxes[CacheControlActivity.TYPE_MUSIC] != null) {
            checkBoxes[CacheControlActivity.TYPE_MUSIC].setChecked(clearViewData[CacheControlActivity.TYPE_MUSIC].clear = cacheModel.allMusicSelected, true);
        }
        if (checkBoxes[CacheControlActivity.TYPE_VOICE] != null) {
            checkBoxes[CacheControlActivity.TYPE_VOICE].setChecked(clearViewData[CacheControlActivity.TYPE_VOICE].clear = cacheModel.allVoiceSelected, true);
        }
    }

    private void updateSortMenu() {
        int mode = CacheModel.getSortMode();
        if (sortSizeItem != null) sortSizeItem.setChecked(mode == CacheModel.SORT_MODE_SIZE);
        if (sortDownloadItem != null) sortDownloadItem.setChecked(mode == CacheModel.SORT_MODE_DOWNLOAD);
        if (sortPublishItem != null) sortPublishItem.setChecked(mode == CacheModel.SORT_MODE_PUBLISH);
    }

    private void updateMediaFilterMenu() {
        if (filterAllItem != null) filterAllItem.setChecked(mediaFilter == 0);
        if (filterPhotoItem != null) filterPhotoItem.setChecked(mediaFilter == 1);
        if (filterVideoItem != null) filterVideoItem.setChecked(mediaFilter == 2);
    }

    private void createButton() {
        button = new CacheControlActivity.ClearCacheButton(getContext());
        button.button.setOnClickListener(v -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
            builder.setTitle(LocaleController.getString(R.string.ClearCache));
            builder.setMessage(LocaleController.getString(R.string.ClearCacheForChat));
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), (di, which) -> {
            });
            builder.setPositiveButton(LocaleController.getString(R.string.Clear), (di, which) -> {
                parentActivity.cleanupDialogFiles(entities, clearViewData, cacheModel);
                finishFragment();
            });
            AlertDialog alertDialog = builder.create();
            alertDialog.show();
            alertDialog.redPositive();
        });
        if (circleDiagramView != null) {
            long totalSize = circleDiagramView.calculateSize();
            button.setSize(true, totalSize);
        }
    }

    @Override
    public void onPause() {
        if (outerListView != null && outerListView.getLayoutManager() instanceof LinearLayoutManager) {
            LinearLayoutManager lm = (LinearLayoutManager) outerListView.getLayoutManager();
            int pos = lm.findFirstVisibleItemPosition();
            View v = lm.findViewByPosition(pos);
            savedFirstVisible = pos;
            savedFirstTop = v == null ? 0 : v.getTop() - outerListView.getPaddingTop();
        }
        super.onPause();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (outerListView != null && savedFirstVisible >= 0 && outerListView.getLayoutManager() instanceof LinearLayoutManager) {
            final int pos = savedFirstVisible;
            final int top = savedFirstTop;
            outerListView.post(() -> ((LinearLayoutManager) outerListView.getLayoutManager()).scrollToPositionWithOffset(pos, top + outerListView.getPaddingTop()));
        }
    }
}
