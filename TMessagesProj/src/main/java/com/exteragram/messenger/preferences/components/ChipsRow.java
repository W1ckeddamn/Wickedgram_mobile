package com.exteragram.messenger.preferences.components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.util.List;
import java.util.function.IntConsumer;

/** Horizontal row of rounded chips with at most one selected. */
@SuppressLint("ViewConstructor")
public class ChipsRow extends HorizontalScrollView {

    private final LinearLayout row;
    private final Theme.ResourcesProvider resourcesProvider;
    private final IntConsumer onClick;
    private IntConsumer onLongClick;

    public ChipsRow(Context context, Theme.ResourcesProvider resourcesProvider, IntConsumer onClick) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.onClick = onClick;
        setHorizontalScrollBarEnabled(false);
        setClipToPadding(false);
        setPadding(dp(16), dp(6), dp(16), dp(6));
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    public ChipsRow setOnLongClick(IntConsumer callback) {
        onLongClick = callback;
        return this;
    }

    public void setChips(List<? extends CharSequence> titles, int selected) {
        while (row.getChildCount() > titles.size()) {
            row.removeViewAt(row.getChildCount() - 1);
        }
        while (row.getChildCount() < titles.size()) {
            addChip(row.getChildCount());
        }
        for (int i = 0; i < titles.size(); i++) {
            TextView chip = (TextView) row.getChildAt(i);
            if (!TextUtils.equals(chip.getText(), titles.get(i))) {
                chip.setText(titles.get(i));
            }
            final boolean active = i == selected;
            if (!Boolean.valueOf(active).equals(chip.getTag())) {
                chip.setTag(active);
                chip.setSelected(active);
                final int color = Theme.getColor(active ? Theme.key_featuredStickers_buttonText : Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
                chip.setTextColor(color);
                chip.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16),
                        active ? Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider) : Theme.multAlpha(color, 0.06f),
                        Theme.multAlpha(color, 0.12f)));
            }
        }
    }

    private void addChip(int index) {
        TextView chip = new TextView(getContext());
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        chip.setTypeface(AndroidUtilities.bold());
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setMaxWidth(dp(200));
        chip.setPadding(dp(14), 0, dp(14), 0);
        ScaleStateListAnimator.apply(chip, 0.05f, 1.5f);
        chip.setOnClickListener(v -> onClick.accept(index));
        chip.setOnLongClickListener(v -> {
            if (onLongClick == null) {
                return false;
            }
            onLongClick.accept(index);
            return true;
        });
        row.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, 0, 0, 8, 0));
    }
}
