package com.exteragram.messenger.preferences.chats

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.exteragram.messenger.utils.text.JsonPrettyPrinter
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.LayoutHelper

/** Syntax-highlighted Pretty JSON viewer BottomSheet with selectable monospace text and Copy action (MSG21). */
class JsonViewerBottomSheet(
    context: Context,
    rawJson: String,
    resourcesProvider: Theme.ResourcesProvider? = null,
    private val onCopied: (() -> Unit)? = null,
) : BottomSheet(context, false, resourcesProvider) {

    init {
        val pretty = JsonPrettyPrinter.prettyPrint(rawJson) ?: rawJson
        setBackgroundColor(getThemedColor(Theme.key_dialogBackground))
        fixNavigationBar()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(12f), dp(18f), dp(14f))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(context).apply {
            text = getString(R.string.WgPrettyJson)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            typeface = AndroidUtilities.bold()
            setTextColor(getThemedColor(Theme.key_dialogTextBlack))
        }
        headerRow.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f))

        val copyBtn = TextView(context).apply {
            text = getString(R.string.Copy)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            typeface = AndroidUtilities.bold()
            val accent = getThemedColor(Theme.key_featuredStickers_addButton)
            setTextColor(getThemedColor(Theme.key_featuredStickers_buttonText))
            background = Theme.createRoundRectDrawable(dp(8f), accent)
            setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
            setOnClickListener {
                AndroidUtilities.addToClipboard(pretty)
                onCopied?.invoke()
                dismiss()
            }
        }
        headerRow.addView(copyBtn, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT))
        root.addView(headerRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 12f))

        val codeBgColor = ColorUtils.blendARGB(
            getThemedColor(Theme.key_dialogBackground),
            getThemedColor(Theme.key_dialogTextBlack),
            0.06f,
        )
        val styled = buildHighlightedSpan(pretty)
        val textView = TextView(context).apply {
            text = styled
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f)
            setLineSpacing(dp(2f).toFloat(), 1.0f)
            setTextIsSelectable(true)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        }
        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = true
            addView(textView)
        }
        val vScroll = ScrollView(context).apply {
            background = Theme.createRoundRectDrawable(dp(12f), codeBgColor)
            addView(hScroll)
        }
        val maxH = (AndroidUtilities.displaySize.y * 0.6f).toInt().coerceAtLeast(dp(220f))
        root.addView(vScroll, LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, maxH))

        setCustomView(root)
    }

    private fun buildHighlightedSpan(pretty: String): SpannableStringBuilder {
        val sb = SpannableStringBuilder(pretty)
        val isDark = Theme.isCurrentThemeDark()
        val keyColor = if (isDark) Color.rgb(130, 170, 255) else Color.rgb(25, 92, 196)
        val strColor = if (isDark) Color.rgb(195, 232, 141) else Color.rgb(34, 128, 56)
        val numColor = if (isDark) Color.rgb(247, 140, 108) else Color.rgb(184, 72, 16)
        val litColor = if (isDark) Color.rgb(199, 146, 234) else Color.rgb(142, 46, 178)
        val punctColor = ColorUtils.setAlphaComponent(getThemedColor(Theme.key_dialogTextBlack), 185)

        var pos = 0
        for (tok in JsonPrettyPrinter.tokenize(pretty)) {
            val end = pos + tok.text.length
            val color = when (tok.kind) {
                JsonPrettyPrinter.TokenKind.KEY -> keyColor
                JsonPrettyPrinter.TokenKind.STRING -> strColor
                JsonPrettyPrinter.TokenKind.NUMBER -> numColor
                JsonPrettyPrinter.TokenKind.LITERAL -> litColor
                JsonPrettyPrinter.TokenKind.PUNCTUATION -> punctColor
                JsonPrettyPrinter.TokenKind.WHITESPACE -> 0
            }
            if (color != 0 && end > pos && end <= sb.length) {
                sb.setSpan(ForegroundColorSpan(color), pos, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            pos = end
        }
        return sb
    }
}
