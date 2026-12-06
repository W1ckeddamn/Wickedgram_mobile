package com.exteragram.messenger.preferences.automation

import android.content.DialogInterface
import android.view.View
import android.widget.TextView
import com.exteragram.messenger.automation.AntiSpamController
import com.exteragram.messenger.automation.AntiSpamPolicy
import com.exteragram.messenger.automation.AutomationController
import com.exteragram.messenger.automation.ContentFilterController
import com.exteragram.messenger.automation.ShadowbanController
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/** Hub screen for Content Filter, Anti-Spam, Shadowban, and Automation Rules (8C). */
class AutomationPreferencesActivity : BasePreferencesActivity() {

    enum class AutomationHubItem {
        CONTENT_FILTER,
        SHADOWBAN,
        AUTOMATION_RULES,
        ANTISPAM_ENABLED,
        ANTISPAM_UNKNOWN_LINKS,
        ANTISPAM_KEYWORDS,
        ANTISPAM_ACTION,
        ANTISPAM_RESET_COUNT;

        val id: Int = ordinal + 1
    }

    private lateinit var antiSpamActionLabels: Array<CharSequence>

    override fun getTitle(): String = getString(R.string.WgFiltersAndAutomation)

    override fun initializeOptionStrings() {
        antiSpamActionLabels = arrayOf(
            getString(R.string.WgAntiSpamActionMute),
            getString(R.string.WgAntiSpamActionArchiveMute),
            getString(R.string.WgAntiSpamActionBlock),
        )
    }

    override fun onResume() {
        super.onResume()
        if (::listView.isInitialized) {
            listView.adapter?.update(true)
        }
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val filter = ContentFilterController.getInstance(currentAccount)
        val shadowban = ShadowbanController.getInstance(currentAccount)
        val automation = AutomationController.getInstance(currentAccount)
        val antiSpam = AntiSpamController.getInstance(currentAccount)

        val filterStatus = if (filter.isEnabled) {
            formatString(R.string.WgContentFilterSummary, filter.rulesCount, filter.filteredCount)
        } else {
            getString(R.string.WgStateOff)
        }
        items.add(UItem.asHeader(getString(R.string.WgFiltersAndAutomation)))
        items.add(uButton(AutomationHubItem.CONTENT_FILTER, getString(R.string.WgContentFilter), R.drawable.msg_clear, value = filterStatus, linkAlias = "contentFilter"))
        items.add(uButton(AutomationHubItem.SHADOWBAN, getString(R.string.WgShadowbanTitle), R.drawable.msg_block2, value = shadowban.count.toString(), linkAlias = "shadowban"))
        items.add(uButton(AutomationHubItem.AUTOMATION_RULES, getString(R.string.WgAutomationRulesTitle), R.drawable.msg_bot, value = "${automation.enabledCount}/${automation.rulesCount}", linkAlias = "automationRules"))
        items.add(UItem.asShadow(getString(R.string.WgFiltersAndAutomationInfo)))

        items.add(UItem.asHeader(getString(R.string.WgAntiSpamTitle)))
        items.add(uCheck(AutomationHubItem.ANTISPAM_ENABLED, getString(R.string.WgAntiSpamEnable), antiSpam.isEnabled, getString(R.string.WgAntiSpamEnableInfo), linkAlias = "antiSpamEnabled"))
        items.add(uCheck(AutomationHubItem.ANTISPAM_UNKNOWN_LINKS, getString(R.string.WgAntiSpamBlockLinks), antiSpam.isBlockUnknownLinks, getString(R.string.WgAntiSpamBlockLinksInfo), linkAlias = "antiSpamBlockLinks"))
        val kwValue = antiSpam.keywords.ifEmpty { getString(R.string.WgNone) }
        items.add(uButton(AutomationHubItem.ANTISPAM_KEYWORDS, getString(R.string.WgAntiSpamKeywords), R.drawable.msg_edit, value = kwValue, linkAlias = "antiSpamKeywords"))
        items.add(uButton(AutomationHubItem.ANTISPAM_ACTION, getString(R.string.WgAntiSpamAction), R.drawable.msg_markread, value = antiSpamActionLabels[antiSpam.action.code], linkAlias = "antiSpamAction"))
        items.add(
            uButton(
                AutomationHubItem.ANTISPAM_RESET_COUNT,
                getString(R.string.WgAntiSpamBlockedCount),
                R.drawable.msg_reset,
                value = antiSpam.blockedCount.toString(),
                linkAlias = "antiSpamBlockedCount",
            )
        )
        items.add(UItem.asShadow(getString(R.string.WgAntiSpamFooterInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > AutomationHubItem.entries.size) return
        val antiSpam = AntiSpamController.getInstance(currentAccount)
        when (AutomationHubItem.entries[item.id - 1]) {
            AutomationHubItem.CONTENT_FILTER -> presentFragment(ContentFilterActivity())
            AutomationHubItem.SHADOWBAN -> presentFragment(ShadowbanActivity())
            AutomationHubItem.AUTOMATION_RULES -> presentFragment(AutomationRulesActivity())
            AutomationHubItem.ANTISPAM_ENABLED -> toggleBooleanSettingAndRefresh(item) { antiSpam.isEnabled = it }
            AutomationHubItem.ANTISPAM_UNKNOWN_LINKS -> toggleBooleanSettingAndRefresh(item) { antiSpam.isBlockUnknownLinks = it }
            AutomationHubItem.ANTISPAM_KEYWORDS -> {
                AutomationInputSheet.show(
                    fragment = this,
                    title = getString(R.string.WgAntiSpamKeywords),
                    label = getString(R.string.WgAntiSpamKeywordsHint),
                    initialValue = antiSpam.keywords,
                    maxLength = 512,
                ) { text ->
                    antiSpam.keywords = text
                    listView.adapter?.update(true)
                    true
                }
            }
            AutomationHubItem.ANTISPAM_ACTION -> {
                showListDialog(item, antiSpamActionLabels, getString(R.string.WgAntiSpamAction), antiSpam.action.code) { idx ->
                    antiSpam.action = AntiSpamPolicy.Action.fromCode(idx)
                }
            }
            AutomationHubItem.ANTISPAM_RESET_COUNT -> {
                if (antiSpam.blockedCount == 0) return
                val dialog = AlertDialog.Builder(parentActivity ?: return, resourceProvider)
                    .setTitle(getString(R.string.WgAntiSpamResetTitle))
                    .setMessage(getString(R.string.WgAntiSpamResetConfirm))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(getString(R.string.Reset)) { _: DialogInterface?, _: Int ->
                        antiSpam.resetBlockedCount()
                        listView.adapter?.update(true)
                        BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, getString(R.string.WgCounterResetDone)).show()
                    }
                    .create()
                showDialog(dialog)
                (dialog.getButton(DialogInterface.BUTTON_POSITIVE) as? TextView)?.setTextColor(Theme.getColor(Theme.key_text_RedBold, resourceProvider))
            }
        }
    }
}
