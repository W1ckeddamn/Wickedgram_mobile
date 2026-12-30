package com.exteragram.messenger.utils.chats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.preferences.components.PeerRow;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.LineProgressView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;
import java.util.List;

/** Chosen chats with message counts, then the progress of {@link DeleteMyMessages} with a Stop button. */
@SuppressLint("ViewConstructor")
final class DeleteMineSheet extends BottomSheetWithRecyclerListView {

    private static final int ID_ADD = 1;
    private static final int ID_SUMMARY = 2;
    private static final int ID_FIRST_CHAT = 100;

    // Assigned from the super constructor, so there must be no initializer here.
    private UniversalAdapter adapter;

    private final DeleteMyMessages job;
    private final LinearLayout summary;
    private final TextView summaryTitle;
    private final TextView summaryText;
    private final LineProgressView progress;
    private final ButtonWithCounterView button;

    DeleteMineSheet(BaseFragment fragment, DeleteMyMessages job) {
        super(fragment, false, false, ActionBarType.SLIDING);
        this.job = job;
        final Context context = getContext();
        topPadding = 0.3f;
        setShowHandle(true);
        setSlidingActionBar();
        setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        fixNavigationBar(getThemedColor(Theme.key_windowBackgroundGray));

        summary = new LinearLayout(context);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(dp(21), dp(16), dp(21), dp(18));
        summaryTitle = new TextView(context);
        summaryTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        summaryTitle.setTypeface(AndroidUtilities.bold());
        summaryTitle.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        summary.addView(summaryTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        summaryText = new TextView(context);
        summaryText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        summaryText.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        summary.addView(summaryText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        progress = new LineProgressView(context);
        progress.setProgressColor(getThemedColor(Theme.key_featuredStickers_addButton));
        progress.setBackColor(Theme.multAlpha(getThemedColor(Theme.key_featuredStickers_addButton), 0.2f));
        summary.addView(progress, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 4, 0, 14, 0, 0));

        recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, dp(72));
        recyclerListView.setClipToPadding(false);
        recyclerListView.setSections();
        recyclerListView.setOnItemClickListener((view, position) -> {
            final UItem item = adapter.getItem(position - 1);
            if (item != null && item.id == ID_ADD && !job.isStarted()) {
                dismiss();
                List<Long> selected = new ArrayList<>();
                for (DeleteMyMessages.Target target : job.targets) {
                    selected.add(target.dialogId);
                }
                DeleteMyMessages.pick(fragment, selected);
            }
        });

        button = new ButtonWithCounterView(context, true, resourcesProvider);
        button.setRound();
        button.setOnClickListener(v -> onButton());
        containerView.addView(button, LayoutHelper.createFrameMarginPx(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL,
                backgroundPaddingLeft + dp(14), 0, backgroundPaddingLeft + dp(14), dp(12)));

        job.setListener(this::refresh);
        refresh();
        if (!job.isStarted()) {
            job.count();
        }
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.WgDeleteMine);
    }

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        adapter = new UniversalAdapter(listView, getContext(), currentAccount, getBaseFragment().getClassGuid(), false, this::fillItems, resourcesProvider);
        adapter.setApplyBackground(false);
        return adapter;
    }

    private void onButton() {
        if (job.isFinished()) {
            dismiss();
        } else if (job.isStarted()) {
            job.stop();
        } else if (job.isCounted() && job.total() > 0) {
            new AlertDialog.Builder(getContext(), resourcesProvider)
                    .setTitle(getString(R.string.WgDeleteMine))
                    .setMessage(AndroidUtilities.replaceTags(formatString(R.string.WgDeleteMineConfirm, job.total(), job.targets.size())))
                    .setPositiveButton(getString(R.string.Delete), (d, w) -> {
                        job.start();
                        refresh();
                    })
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .makeRed(AlertDialog.BUTTON_POSITIVE)
                    .show();
        }
    }

    private void refresh() {
        final int total = job.total();
        final int deleted = job.deleted();
        if (job.isFinished()) {
            summaryTitle.setText(getString(job.isStopped() ? R.string.WgDeleteMineStopped : R.string.WgDeleteMineReady));
            summaryText.setText(formatString(R.string.WgDeleteMineDone, deleted));
        } else if (job.isStarted()) {
            summaryTitle.setText(formatString(R.string.WgDeleteMineOf, deleted, total));
            summaryText.setText(getString(R.string.WgDeleteMineBackground));
        } else {
            summaryTitle.setText(job.isCounted() ? formatString(R.string.WgDeleteMineFound, total) : getString(R.string.WgDeleteMineCounting));
            summaryText.setText(getString(R.string.WgDeleteMineAsk));
        }
        progress.setVisibility(job.isStarted() ? android.view.View.VISIBLE : android.view.View.GONE);
        progress.setProgress(BulkDeletePolicy.progress(deleted, total), true);

        if (job.isFinished()) {
            button.setColor(getThemedColor(Theme.key_featuredStickers_addButton));
            button.setText(getString(R.string.Done), true);
        } else {
            button.setColor(getThemedColor(Theme.key_fill_RedNormal));
            button.setText(getString(job.isStarted() ? R.string.Stop : R.string.Delete), true);
        }
        button.setEnabled(job.isStarted() || job.isCounted() && total > 0);
        adapter.update(true);
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (job == null || summary == null) {
            return;
        }
        items.add(UItem.asCustom(ID_SUMMARY, summary));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.WgDeleteMineChats)));
        for (int i = 0; i < job.targets.size(); i++) {
            final DeleteMyMessages.Target target = job.targets.get(i);
            items.add(PeerRow.of(ID_FIRST_CHAT + i, target.dialogId, DialogObject.getName(job.account, target.dialogId), status(target)));
        }
        if (!job.isStarted()) {
            items.add(UItem.asButton(ID_ADD, R.drawable.msg_add, getString(R.string.WgDeleteMineAdd)).accent());
        }
        items.add(UItem.asShadow(null));
    }

    private static CharSequence status(DeleteMyMessages.Target target) {
        switch (target.state) {
            case FAILED:
                return getString(R.string.WgDeleteMineChatFailed);
            case DONE:
                return target.deleted > 0 ? formatString(R.string.WgDeleteMineDone, target.deleted) : getString(R.string.WgDeleteMineEmpty);
            case RUNNING:
                return formatString(R.string.WgDeleteMineOf, target.deleted, Math.max(target.total, target.deleted));
            default:
                if (target.total < 0) return getString(R.string.WgDeleteMineCounting);
                return target.total == 0 ? getString(R.string.WgDeleteMineEmpty) : formatString(R.string.WgDeleteMineFound, target.total);
        }
    }

    @Override
    public void dismiss() {
        job.setListener(null);
        if (!job.isStarted()) {
            job.stop();
        }
        super.dismiss();
    }
}
