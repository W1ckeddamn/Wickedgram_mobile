package com.exteragram.messenger.preferences.logs;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import com.exteragram.messenger.logs.ActivityLogModel;
import com.exteragram.messenger.logs.ActivityLogModel.ActivityEntry;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** Time in the app or online: total of the selected day, its hours on a strip and the last seven days as bars. */
@SuppressLint("ViewConstructor")
public class ActivityOverviewView extends View {

    private static final int DAYS = 7;

    private final Theme.ResourcesProvider resourcesProvider;
    private final int totalLabel;
    private final long[] bounds = new long[DAYS + 1];
    private final long[] totals = new long[DAYS];
    private final String[] labels = new String[DAYS];
    private final AnimatedFloat[] heights = new AnimatedFloat[DAYS];
    private final AnimatedFloat[] selections = new AnimatedFloat[DAYS];
    private List<long[]> segments = new ArrayList<>();
    private List<ActivityEntry> entries = new ArrayList<>();
    private long activeStart, now;
    private int selected = DAYS - 1;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public ActivityOverviewView(Context context, Theme.ResourcesProvider resourcesProvider, boolean self) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        totalLabel = self ? R.string.WgActivityInApp : R.string.WgActivityOnline;
        titlePaint.setTypeface(AndroidUtilities.bold());
        titlePaint.setTextSize(dp(26));
        textPaint.setTextSize(dp(13));
        for (int i = 0; i < DAYS; i++) {
            heights[i] = new AnimatedFloat(this, 350, CubicBezierInterpolator.EASE_OUT_QUINT);
            selections[i] = new AnimatedFloat(this, 220, CubicBezierInterpolator.EASE_OUT_QUINT);
        }
    }

    public void set(List<ActivityEntry> entries, long activeStart, long now) {
        this.entries = entries;
        this.activeStart = activeStart;
        this.now = now;
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.DAY_OF_YEAR, 1 - DAYS);
        SimpleDateFormat weekday = new SimpleDateFormat("EE", LocaleController.getInstance().getCurrentLocale());
        for (int i = 0; i <= DAYS; i++) {
            bounds[i] = calendar.getTimeInMillis() / 1000L;
            if (i < DAYS) {
                labels[i] = weekday.format(new Date(bounds[i] * 1000L));
            }
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        for (int i = 0; i < DAYS; i++) {
            totals[i] = ActivityLogModel.totalSeconds(daySegments(i));
        }
        select(selected);
    }

    private List<long[]> daySegments(int day) {
        return ActivityLogModel.mergedSegments(entries, bounds[day], bounds[day + 1], activeStart, now);
    }

    private void select(int day) {
        selected = day;
        segments = daySegments(day);
        StringBuilder description = new StringBuilder(dayTitle(day)).append(", ").append(duration(totals[day])).append(". ");
        for (int i = 0; i < DAYS; i++) {
            description.append(labels[i]).append(" ").append(duration(totals[i])).append(i < DAYS - 1 ? ", " : "");
        }
        setContentDescription(description);
        invalidate();
    }

    private String dayTitle(int day) {
        String name = day == DAYS - 1 ? getString(R.string.WgDayToday) : day == DAYS - 2 ? getString(R.string.WgDayYesterday)
                : LocaleController.formatDate(bounds[day]);
        return formatString(totalLabel, name);
    }

    static String duration(long seconds) {
        return ActivityLogModel.formatDurationMinutes(seconds, getString(R.string.WgTimeZero),
                getString(R.string.WgTimeHour), getString(R.string.WgTimeMinute));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(244));
    }

    private float barsLeft() {
        return dp(20);
    }

    private float dayWidth() {
        return (getMeasuredWidth() - dp(40)) / (float) DAYS;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int day = (int) Math.floor((event.getX() - barsLeft()) / dayWidth());
        final boolean inside = event.getY() > dp(128) && day >= 0 && day < DAYS;
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            return inside;
        }
        if (event.getAction() == MotionEvent.ACTION_UP && inside && day != selected) {
            AndroidUtilities.vibrateCursor(this);
            select(day);
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bounds[DAYS] == 0) {
            return;
        }
        final int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        final int text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
        final float left = dp(20), right = getMeasuredWidth() - dp(20);

        textPaint.setColor(gray);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(dayTitle(selected), left, dp(26), textPaint);
        titlePaint.setColor(text);
        canvas.drawText(duration(totals[selected]), left, dp(56), titlePaint);

        // Hours of the selected day.
        final float top = dp(74), bottom = dp(88);
        rect.set(left, top, right, bottom);
        paint.setColor(Theme.multAlpha(text, 0.06f));
        canvas.drawRoundRect(rect, dp(4), dp(4), paint);
        final long from = bounds[selected];
        final float scale = (right - left) / (bounds[selected + 1] - from);
        paint.setColor(accent);
        for (long[] segment : segments) {
            final float start = left + (segment[0] - from) * scale;
            rect.set(start, top, Math.min(right, Math.max(start + dpf2(2), left + (segment[1] - from) * scale)), bottom);
            canvas.drawRoundRect(rect, dpf2(1.5f), dpf2(1.5f), paint);
        }
        for (int hour = 0; hour <= 24; hour += 6) {
            textPaint.setTextAlign(hour == 0 ? Paint.Align.LEFT : hour == 24 ? Paint.Align.RIGHT : Paint.Align.CENTER);
            canvas.drawText(Integer.toString(hour), left + (right - left) * hour / 24f, dp(106), textPaint);
        }

        // The last seven days; the scale never drops below an hour, so a minute does not fill the chart.
        long max = 3600;
        for (long total : totals) {
            max = Math.max(max, total);
        }
        final float base = dp(214), full = dp(76), dayWidth = dayWidth(), barWidth = Math.min(dp(28), dayWidth - dp(8));
        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < DAYS; i++) {
            final float selection = selections[i].set(i == selected ? 1f : 0f);
            final float height = Math.max(dpf2(3), full * heights[i].set(totals[i] / (float) max));
            final float cx = barsLeft() + dayWidth * (i + 0.5f);
            rect.set(cx - barWidth / 2f, base - height, cx + barWidth / 2f, base);
            paint.setColor(Theme.multAlpha(accent, 0.35f + 0.65f * selection));
            final float radius = Math.min(dp(6), height / 2f);
            canvas.drawRoundRect(rect, radius, radius, paint);
            textPaint.setColor(i == selected ? text : gray);
            canvas.drawText(labels[i], cx, dp(233), textPaint);
        }
    }
}
