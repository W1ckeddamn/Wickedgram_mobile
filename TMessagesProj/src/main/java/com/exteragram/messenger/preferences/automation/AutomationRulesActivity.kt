package com.exteragram.messenger.preferences.automation

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.exteragram.messenger.automation.AutomationController
import com.exteragram.messenger.automation.AutomationRuleModel
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ContactsController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BottomSheet
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.TextCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.OutlineTextContainerView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.DialogsActivity
import org.telegram.ui.Stories.recorder.ButtonWithCounterView
import java.util.ArrayList

/** Account-isolated message automation rules manager and native BottomSheet editor (AUTO09-AUTO11). */
class AutomationRulesActivity : BasePreferencesActivity() {

    enum class RulesItem {
        CREATE_RULE;

        val id: Int = ordinal + 1
    }

    private companion object {
        const val RULE_BASE_ID = 1000
    }

    private var displayedRules: List<AutomationRuleModel> = emptyList()
    private var pendingSheet: BottomSheet? = null
    private lateinit var mediaTypeLabels: Array<CharSequence>

    override fun getTitle(): String = getString(R.string.WgAutomationRulesTitle)

    override fun createView(context: android.content.Context): View {
        val v = super.createView(context)
        val addMenu = actionBar.createMenu().addItem(0, R.drawable.msg_add)
        addMenu.contentDescription = getString(R.string.WgAutomationCreateRule)
        addMenu.setOnClickListener { openRuleEditor(null) }
        return v
    }

    override fun onResume() {
        super.onResume()
        val resumeSheet = pendingSheet ?: return
        pendingSheet = null
        AndroidUtilities.runOnUIThread {
            if (parentActivity != null && !resumeSheet.isShowing) {
                resumeSheet.show()
            }
        }
    }

    override fun initializeOptionStrings() {
        mediaTypeLabels = arrayOf(
            getString(R.string.WgAutomationMediaAny),
            getString(R.string.AttachPhoto),
            getString(R.string.AttachVideo),
            getString(R.string.AttachDocument),
            getString(R.string.WgAutomationMediaVoiceRound),
        )
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val controller = AutomationController.getInstance(currentAccount)
        displayedRules = controller.rules

        items.add(uButton(RulesItem.CREATE_RULE, getString(R.string.WgAutomationCreateRule), R.drawable.msg_add, accent = true, linkAlias = "automationCreateRule"))
        items.add(UItem.asShadow(getString(R.string.WgAutomationRulesInfo)))

        if (displayedRules.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.WgAutomationRulesEmpty)))
        } else {
            items.add(UItem.asHeader(getString(R.string.WgAutomationRulesListHeader)))
            displayedRules.forEachIndexed { idx, rule ->
                val title = rule.name?.takeIf { it.isNotEmpty() } ?: getString(R.string.WgAutomationRule)
                val summary = buildRuleSummary(rule)
                items.add(
                    uCheck(
                        id = RULE_BASE_ID + idx,
                        text = title,
                        checked = rule.enabled,
                        subtext = summary,
                        searchable = false,
                    )
                )
            }
            items.add(UItem.asShadow(getString(R.string.WgAutomationRulesHint)))
        }
    }

    private fun buildRuleSummary(rule: AutomationRuleModel): String {
        val parts = ArrayList<String>()
        parts.add(if (rule.dialogId == 0L) getString(R.string.WgAutomationAnyChat) else resolvePeerLabel(rule.dialogId))
        if (rule.mediaType != AutomationRuleModel.MediaType.ANY) {
            parts.add(mediaTypeLabels[rule.mediaType.code].toString())
        }
        val kw = rule.keyword?.trim().orEmpty()
        if (kw.isNotEmpty()) {
            parts.add("\"$kw\"")
        }
        val actions = ArrayList<String>()
        if (rule.saveToSaved) actions.add(getString(R.string.SavedMessages))
        if (rule.markAsRead) actions.add(getString(R.string.MarkAsRead))
        if (rule.saveToGallery) actions.add(getString(R.string.SaveToGallery))
        if (rule.forwardToChatId != 0L) actions.add(getString(R.string.Forward))
        if (rule.priorityNotify) actions.add(getString(R.string.Notifications))
        return if (actions.isEmpty()) parts.joinToString(" · ") else parts.joinToString(" · ") + " → " + actions.joinToString(", ")
    }

    private fun resolvePeerLabel(peerId: Long): String {
        if (peerId == 0L) return getString(R.string.WgAutomationAnyChat)
        if (peerId > 0L) {
            val u = messagesController.getUser(peerId)
            if (u != null) {
                val n = ContactsController.formatName(u.first_name, u.last_name)
                if (n.isNotEmpty()) return n
            }
            return "ID $peerId"
        }
        val c = messagesController.getChat(-peerId)
        return c?.title?.takeIf { it.isNotEmpty() } ?: "ID $peerId"
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val controller = AutomationController.getInstance(currentAccount)
        val id = item.id
        if (id >= RULE_BASE_ID) {
            val rule = displayedRules.getOrNull(id - RULE_BASE_ID) ?: return
            showRuleOptions(view, controller, rule)
            return
        }
        if (id == RulesItem.CREATE_RULE.id) {
            openRuleEditor(null)
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        val controller = AutomationController.getInstance(currentAccount)
        val id = item.id
        if (id >= RULE_BASE_ID) {
            val rule = displayedRules.getOrNull(id - RULE_BASE_ID) ?: return false
            showRuleOptions(view, controller, rule)
            return true
        }
        return super.onLongClick(item, view, position, x, y)
    }

    private fun showRuleOptions(view: View, controller: AutomationController, rule: AutomationRuleModel) {
        ItemOptions.makeOptions(this, view).apply {
            add(
                if (rule.enabled) R.drawable.msg_block2 else R.drawable.msg_round_play_m,
                getString(if (rule.enabled) R.string.Disable else R.string.Enable)
            ) {
                controller.toggleRule(rule.id, !rule.enabled)
                listView.adapter?.update(true)
            }
            add(R.drawable.msg_edit, getString(R.string.Edit)) {
                openRuleEditor(rule)
            }
            add(R.drawable.msg_copy, getString(R.string.WgAutomationDuplicateRule)) {
                val copy = rule.copy()
                copy.id = AutomationRuleModel().id
                controller.addOrUpdateRule(copy)
                listView.adapter?.update(true)
            }
            add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                controller.deleteRule(rule.id)
                listView.adapter?.update(true)
            }
            setScrimViewBackground(listView.getClipBackground(view))
            setDismissOnMoveOutside(true)
            show()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun openRuleEditor(existing: AutomationRuleModel?) {
        val activity = parentActivity ?: return
        val draft = existing?.copy() ?: AutomationRuleModel()

        val sheet = object : BottomSheet(activity, true, resourceProvider) {
            init {
                waitingKeyboard = true
                smoothKeyboardAnimationEnabled = true
            }
        }
        sheet.fixNavigationBar()
        sheet.setTitle(getString(if (existing == null) R.string.WgAutomationCreateRule else R.string.WgAutomationEditRule), true)

        val scroll = ScrollView(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(4f), dp(16f), dp(8f))
            setOnTouchListener { _, _ -> true }
        }
        scroll.addView(root, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT or Gravity.TOP))

        fun makeOutlinedInput(label: String, initial: String, hint: String = ""): Pair<OutlineTextContainerView, EditTextBoldCursor> {
            val outline = OutlineTextContainerView(activity, resourceProvider).apply { setText(label) }
            val edit = object : EditTextBoldCursor(activity) {
                override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
                    super.onFocusChanged(focused, direction, previouslyFocusedRect)
                    outline.animateSelection(if (focused || isFocused) 1f else 0f)
                }
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
                setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resourceProvider))
                setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
                setCursorSize(dp(18f))
                setCursorWidth(1.5f)
                background = null
                isSingleLine = true
                if (hint.isNotEmpty()) setHint(hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                setPadding(dp(15f), 0, dp(15f), 0)
                filters = arrayOf(InputFilter.LengthFilter(160))
                setText(initial)
                setSelection(length())
            }
            outline.attachEditText(edit)
            outline.addView(edit, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL))
            return outline to edit
        }

        val (nameOutline, nameEdit) = makeOutlinedInput(getString(R.string.WgAutomationRuleName), draft.name ?: "")
        nameEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { nameOutline.animateError(0f) }
        })
        root.addView(nameOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, 4f, 8f, 4f, 8f))

        val (kwOutline, kwEdit) = makeOutlinedInput(getString(R.string.WgAutomationRuleKeyword), draft.keyword ?: "")
        root.addView(kwOutline, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, 4f, 0f, 4f, 8f))

        val chatCell = TextCell(activity, resourceProvider).apply {
            background = Theme.getSelectorDrawable(false)
        }
        fun refreshChatCell() {
            chatCell.setTextAndValue(getString(R.string.WgAutomationSourceChat), resolvePeerLabel(draft.dialogId), true)
        }
        refreshChatCell()
        chatCell.setOnClickListener {
            pickDialog(sheet, clearLabel = getString(R.string.WgAutomationAnyChat)) { selectedId ->
                draft.dialogId = selectedId
                refreshChatCell()
            }
        }
        root.addView(chatCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val mediaCell = TextCell(activity, resourceProvider).apply {
            background = Theme.getSelectorDrawable(false)
        }
        fun refreshMediaCell() {
            mediaCell.setTextAndValue(getString(R.string.WgAutomationMediaType), mediaTypeLabels[draft.mediaType.code].toString(), true)
        }
        refreshMediaCell()
        mediaCell.setOnClickListener {
            AlertDialog.Builder(activity, resourceProvider)
                .setTitle(getString(R.string.WgAutomationMediaType))
                .setItems(mediaTypeLabels) { _, which ->
                    draft.mediaType = AutomationRuleModel.MediaType.fromCode(which)
                    refreshMediaCell()
                }
                .setNegativeButton(getString(R.string.Cancel), null)
                .show()
        }
        root.addView(mediaCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        fun addCheck(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            val cell = TextCheckCell(activity, resourceProvider).apply {
                background = Theme.getSelectorDrawable(false)
                setTextAndCheck(label, checked, true)
                setOnClickListener {
                    val next = !isChecked
                    isChecked = next
                    onToggle(next)
                }
            }
            root.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        }

        addCheck(getString(R.string.WgAutomationActionSaved), draft.saveToSaved) { draft.saveToSaved = it }
        addCheck(getString(R.string.WgAutomationActionMarkRead), draft.markAsRead) { draft.markAsRead = it }
        addCheck(getString(R.string.WgAutomationActionGallery), draft.saveToGallery) { draft.saveToGallery = it }
        addCheck(getString(R.string.WgAutomationActionPriority), draft.priorityNotify) { draft.priorityNotify = it }

        val forwardCell = TextCell(activity, resourceProvider).apply {
            background = Theme.getSelectorDrawable(false)
        }
        fun refreshForwardCell() {
            val label = if (draft.forwardToChatId == 0L) getString(R.string.WgNone) else resolvePeerLabel(draft.forwardToChatId)
            forwardCell.setTextAndValue(getString(R.string.WgAutomationActionForward), label, false)
        }
        refreshForwardCell()
        forwardCell.setOnClickListener {
            pickDialog(sheet, clearLabel = getString(R.string.WgNone)) { selectedId ->
                draft.forwardToChatId = selectedId
                refreshForwardCell()
            }
        }
        root.addView(forwardCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))

        val saveBtn = ButtonWithCounterView(activity, resourceProvider).setRound().apply {
            setText(getString(if (existing == null) R.string.Create else R.string.Save), false)
            setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, resourceProvider))
        }
        saveBtn.setOnClickListener {
            val ruleName = nameEdit.text.toString().trim()
            if (ruleName.isEmpty()) {
                nameOutline.animateError(1f)
                nameOutline.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                AndroidUtilities.shakeView(nameOutline)
                return@setOnClickListener
            }
            draft.name = ruleName
            draft.keyword = kwEdit.text.toString().trim()
            if (!draft.hasAnyAction()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.WgAutomationSelectAction)).show()
                return@setOnClickListener
            }
            AutomationController.getInstance(currentAccount).addOrUpdateRule(draft)
            listView.adapter?.update(true)
            sheet.dismiss()
        }
        root.addView(saveBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 4f, 16f, 4f, 12f))

        sheet.setCustomView(scroll)
        showDialog(sheet)
    }

    private fun pickDialog(sheet: BottomSheet, clearLabel: String, onPicked: (Long) -> Unit) {
        val activity = parentActivity ?: return
        val chooseFromList = {
            val args = Bundle().apply {
                putBoolean("onlySelect", true)
                putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD)
            }
            val picker = DialogsActivity(args)
            picker.setDelegate { fragment, dids, _, _, _, _, _, _ ->
                if (!dids.isNullOrEmpty()) {
                    onPicked(dids[0].dialogId)
                }
                fragment.finishFragment()
                true
            }
            pendingSheet = sheet
            sheet.hide()
            presentFragment(picker)
        }
        val items = arrayOf(clearLabel, getString(R.string.WgAutomationChooseChat))
        AlertDialog.Builder(activity, resourceProvider)
            .setItems(items) { _, idx ->
                if (idx == 0) {
                    onPicked(0L)
                } else {
                    chooseFromList()
                }
            }
            .show()
    }
}
