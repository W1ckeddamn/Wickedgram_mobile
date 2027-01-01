package com.exteragram.messenger.preferences.automation

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.exteragram.messenger.automation.ContentFilterPolicy
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.OutlineTextContainerView
import org.telegram.ui.Stories.recorder.ButtonWithCounterView

/** A tall sheet with the keyboard open would push its title under the clock, so the content gives up that height. */
internal class BelowStatusBarScrollView(context: Context) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val height = (MeasureSpec.getSize(heightMeasureSpec) - AndroidUtilities.statusBarHeight).coerceAtLeast(0)
        super.onMeasure(widthMeasureSpec, if (mode == MeasureSpec.AT_MOST) MeasureSpec.makeMeasureSpec(height, mode) else heightMeasureSpec)
    }
}

/** Native Telegram outlined input BottomSheet shared across automation/filter/shadowban screens. */
internal object AutomationInputSheet {

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        fragment: BaseFragment,
        title: String,
        label: String,
        initialValue: String = "",
        buttonText: String = getString(R.string.Save),
        maxLength: Int = 256,
        inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT,
        enableRegexTester: Boolean = false,
        validator: ((String) -> String?)? = null,
        onSubmit: (String) -> Boolean,
    ) {
        val context: Context = fragment.parentActivity ?: return
        val resourcesProvider = fragment.resourceProvider

        val sheet = object : BottomSheet(context, true, resourcesProvider) {
            init {
                waitingKeyboard = true
                smoothKeyboardAnimationEnabled = true
            }
        }
        sheet.fixNavigationBar()
        sheet.setTitle(title, true)

        val scrollView = BelowStatusBarScrollView(context)
        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(4f), dp(20f), dp(4f))
            setOnTouchListener { _, _ -> true }
        }
        scrollView.addView(contentLayout, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT or Gravity.TOP))

        val outline = OutlineTextContainerView(context, resourcesProvider).apply {
            setText(label)
        }

        val editText = object : EditTextBoldCursor(context) {
            override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
                super.onFocusChanged(focused, direction, previouslyFocusedRect)
                outline.animateSelection(if (focused || isFocused) 1f else 0f)
            }
        }.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
            setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourcesProvider))
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider))
            setCursorSize(dp(20f))
            setCursorWidth(1.5f)
            background = null
            isSingleLine = true
            typeface = Typeface.DEFAULT
            setInputType(inputType)
            imeOptions = EditorInfo.IME_ACTION_DONE
            setPadding(dp(15f), 0, dp(15f), 0)
            filters = arrayOf(InputFilter.LengthFilter(maxLength))
            setText(initialValue)
            setSelection(length())
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    outline.animateError(0f)
                }
            })
        }
        outline.attachEditText(editText)
        outline.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
        contentLayout.addView(outline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 0f, 8f, 0f, 0f))

        var refreshTester: (() -> Unit)? = null
        if (enableRegexTester) {
            val testOutline = OutlineTextContainerView(context, resourcesProvider).apply {
                setText(getString(R.string.WgContentFilterRegexTestHint))
            }
            val testInput = object : EditTextBoldCursor(context) {
                override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
                    super.onFocusChanged(focused, direction, previouslyFocusedRect)
                    testOutline.animateSelection(if (focused || isFocused) 1f else 0f)
                }
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
                setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourcesProvider))
                setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourcesProvider))
                setCursorSize(dp(18f))
                setCursorWidth(1.5f)
                background = null
                isSingleLine = true
                setPadding(dp(15f), 0, dp(15f), 0)
            }
            testOutline.attachEditText(testInput)
            testOutline.addView(testInput, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
            contentLayout.addView(testOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 54, 0f, 12f, 0f, 0f))

            val statusTv = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                typeface = AndroidUtilities.bold()
                visibility = View.GONE
            }
            contentLayout.addView(statusTv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4f, 6f, 4f, 0f))

            val updateStatus = {
                val patternStr = editText.text?.toString()?.trim().orEmpty()
                val sampleStr = testInput.text?.toString().orEmpty()
                if (patternStr.isEmpty() || sampleStr.isEmpty()) {
                    statusTv.visibility = View.GONE
                } else {
                    statusTv.visibility = View.VISIBLE
                    try {
                        val compiled = ContentFilterPolicy.validateAndCompile(patternStr)
                        val matched = compiled.matcher(sampleStr).find()
                        statusTv.text = getString(if (matched) R.string.WgContentFilterRegexMatch else R.string.WgContentFilterRegexNoMatch)
                        statusTv.setTextColor(
                            if (matched) Theme.getColor(Theme.key_windowBackgroundWhiteGreenText, resourcesProvider) else Theme.getColor(Theme.key_text_RedRegular, resourcesProvider)
                        )
                    } catch (_: Exception) {
                        statusTv.text = getString(R.string.WgContentFilterInvalidRegex)
                        statusTv.setTextColor(Theme.getColor(Theme.key_text_RedRegular, resourcesProvider))
                    }
                }
            }
            refreshTester = updateStatus
            testInput.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = updateStatus()
            })
            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    refreshTester?.invoke()
                }
            })
        }

        val submitButton = ButtonWithCounterView(context, resourcesProvider).setRound().apply {
            setText(buttonText, false)
            setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourcesProvider))
        }
        contentLayout.addView(submitButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0f, 16f, 0f, 16f))

        fun trySubmit() {
            val value = editText.text.toString().trim()
            val errorMessage = validator?.invoke(value)
            if (errorMessage != null) {
                outline.animateError(1f)
                outline.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                AndroidUtilities.shakeView(outline)
                if (errorMessage.isNotEmpty()) {
                    sheet.dismiss()
                    fragment.showDialog(
                        org.telegram.ui.ActionBar.AlertDialog.Builder(context, resourcesProvider)
                            .setTitle(getString(R.string.AppName))
                            .setMessage(errorMessage)
                            .setPositiveButton(getString(R.string.OK), null)
                            .create()
                    )
                }
                return
            }
            if (onSubmit(value)) {
                sheet.dismiss()
            } else {
                outline.animateError(1f)
                outline.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                AndroidUtilities.shakeView(outline)
            }
        }

        submitButton.setOnClickListener { trySubmit() }
        editText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                trySubmit()
                true
            } else {
                false
            }
        }

        sheet.setCustomView(scrollView)
        sheet.setOnShowListener {
            AndroidUtilities.runOnUIThread({
                editText.requestFocus()
                AndroidUtilities.showKeyboard(editText)
            }, 80)
        }
        fragment.showDialog(sheet)
    }
}
