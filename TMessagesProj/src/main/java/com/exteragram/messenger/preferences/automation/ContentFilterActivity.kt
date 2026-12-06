package com.exteragram.messenger.preferences.automation

import android.text.InputType
import android.view.View
import com.exteragram.messenger.automation.ContentFilterController
import com.exteragram.messenger.automation.ContentFilterPolicy
import com.exteragram.messenger.preferences.BasePreferencesActivity
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList
import java.util.regex.PatternSyntaxException

/** Native screen for content filtering scopes, presets, custom keywords, and regex patterns (AUTO01-AUTO04). */
class ContentFilterActivity : BasePreferencesActivity() {

    enum class FilterItem {
        ENABLED,
        FILTER_CHANNELS,
        FILTER_GROUPS,
        FILTER_DMS,
        PRESET_CRYPTO,
        PRESET_LINKS,
        ADD_KEYWORD,
        ADD_REGEX,
        RESET_COUNTER;

        val id: Int = ordinal + 1
    }

    private companion object {
        const val KEYWORD_BASE_ID = 1000
        const val REGEX_BASE_ID = 2000
    }

    private var displayedKeywords: List<String> = emptyList()
    private var displayedRegexes: List<String> = emptyList()

    override fun getTitle(): String = getString(R.string.WgContentFilter)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        val controller = ContentFilterController.getInstance(currentAccount)
        displayedKeywords = controller.keywords
        displayedRegexes = controller.regexPatterns

        items.add(uCheck(FilterItem.ENABLED, getString(R.string.WgContentFilterEnable), controller.isEnabled, getString(R.string.WgContentFilterEnableInfo), linkAlias = "contentFilterEnable"))
        items.add(UItem.asShadow())

        if (controller.isEnabled) {
            items.add(UItem.asHeader(getString(R.string.WgContentFilterScopes)))
            items.add(uCheck(FilterItem.FILTER_CHANNELS, getString(R.string.ChannelsTab), controller.isFilterChannels, linkAlias = "contentFilterChannels"))
            items.add(uCheck(FilterItem.FILTER_GROUPS, getString(R.string.SaveToGalleryGroups), controller.isFilterGroups, linkAlias = "contentFilterGroups"))
            items.add(uCheck(FilterItem.FILTER_DMS, getString(R.string.PrivateChats), controller.isFilterDms, linkAlias = "contentFilterDms"))
            items.add(UItem.asShadow())

            items.add(UItem.asHeader(getString(R.string.WgContentFilterPresets)))
            items.add(uCheck(FilterItem.PRESET_CRYPTO, getString(R.string.WgContentFilterPresetCrypto), controller.isPresetCrypto, getString(R.string.WgContentFilterPresetCryptoInfo), linkAlias = "contentFilterPresetCrypto"))
            items.add(uCheck(FilterItem.PRESET_LINKS, getString(R.string.WgContentFilterPresetLinks), controller.isPresetLinks, getString(R.string.WgContentFilterPresetLinksInfo), linkAlias = "contentFilterPresetLinks"))
            items.add(UItem.asShadow())
        }

        items.add(UItem.asHeader(getString(R.string.WgContentFilterKeywords)))
        items.add(uButton(FilterItem.ADD_KEYWORD, getString(R.string.WgContentFilterAddKeyword), R.drawable.msg_add, accent = true, linkAlias = "contentFilterAddKeyword"))
        displayedKeywords.forEachIndexed { idx, kw ->
            items.add(uButton(KEYWORD_BASE_ID + idx, kw, R.drawable.msg_clear, searchable = false))
        }
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.WgContentFilterRegex)))
        items.add(uButton(FilterItem.ADD_REGEX, getString(R.string.WgContentFilterAddRegex), R.drawable.msg_add, accent = true, linkAlias = "contentFilterAddRegex"))
        displayedRegexes.forEachIndexed { idx, pattern ->
            items.add(uButton(REGEX_BASE_ID + idx, pattern, R.drawable.msg_edit, searchable = false))
        }
        items.add(UItem.asShadow())

        items.add(
            uButton(
                FilterItem.RESET_COUNTER,
                getString(R.string.WgContentFilterFilteredCount),
                R.drawable.msg_reset,
                value = controller.filteredCount.toString(),
                linkAlias = "contentFilterFilteredCount",
            )
        )
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val controller = ContentFilterController.getInstance(currentAccount)
        val id = item.id

        if (id >= KEYWORD_BASE_ID && id < REGEX_BASE_ID) {
            val kw = displayedKeywords.getOrNull(id - KEYWORD_BASE_ID) ?: return
            ItemOptions.makeOptions(this, view).apply {
                add(R.drawable.msg_edit, getString(R.string.Edit)) {
                    openKeywordSheet(controller, kw)
                }
                add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                    controller.removeKeyword(kw)
                    listView.adapter?.update(true)
                }
                setScrimViewBackground(listView.getClipBackground(view))
                setDismissOnMoveOutside(true)
                show()
            }
            return
        }

        if (id >= REGEX_BASE_ID) {
            val rgx = displayedRegexes.getOrNull(id - REGEX_BASE_ID) ?: return
            ItemOptions.makeOptions(this, view).apply {
                add(R.drawable.msg_edit, getString(R.string.Edit)) {
                    openRegexSheet(controller, rgx)
                }
                add(R.drawable.msg_delete, getString(R.string.Delete), true) {
                    controller.removeRegexPattern(rgx)
                    listView.adapter?.update(true)
                }
                setScrimViewBackground(listView.getClipBackground(view))
                setDismissOnMoveOutside(true)
                show()
            }
            return
        }

        if (id <= 0 || id > FilterItem.entries.size) return
        when (FilterItem.entries[id - 1]) {
            FilterItem.ENABLED -> toggleBooleanSettingAndRefresh(item) { controller.isEnabled = it }
            FilterItem.FILTER_CHANNELS -> toggleBooleanSettingAndRefresh(item) { controller.isFilterChannels = it }
            FilterItem.FILTER_GROUPS -> toggleBooleanSettingAndRefresh(item) { controller.isFilterGroups = it }
            FilterItem.FILTER_DMS -> toggleBooleanSettingAndRefresh(item) { controller.isFilterDms = it }
            FilterItem.PRESET_CRYPTO -> toggleBooleanSettingAndRefresh(item) { controller.isPresetCrypto = it }
            FilterItem.PRESET_LINKS -> toggleBooleanSettingAndRefresh(item) { controller.isPresetLinks = it }
            FilterItem.ADD_KEYWORD -> openKeywordSheet(controller, null)
            FilterItem.ADD_REGEX -> openRegexSheet(controller, null)
            FilterItem.RESET_COUNTER -> {
                controller.resetFilteredCount()
                listView.adapter?.update(true)
                BulletinFactory.of(this).createSimpleBulletin(R.raw.contact_check, getString(R.string.WgCounterResetDone)).show()
            }
        }
    }

    private fun openKeywordSheet(controller: ContentFilterController, existing: String?) {
        AutomationInputSheet.show(
            fragment = this,
            title = getString(if (existing == null) R.string.WgContentFilterAddKeyword else R.string.WgContentFilterEditKeyword),
            label = getString(R.string.WgContentFilterKeywordHint),
            initialValue = existing ?: "",
            buttonText = getString(if (existing == null) R.string.Add else R.string.Save),
            maxLength = 128,
            validator = { text -> if (text.isEmpty()) "" else null },
        ) { kw ->
            if (existing != null && existing != kw) {
                controller.removeKeyword(existing)
            }
            controller.addKeyword(kw)
            listView.adapter?.update(true)
            true
        }
    }

    private fun openRegexSheet(controller: ContentFilterController, existing: String?) {
        AutomationInputSheet.show(
            fragment = this,
            title = getString(if (existing == null) R.string.WgContentFilterAddRegex else R.string.WgContentFilterEditRegex),
            label = getString(R.string.WgContentFilterRegexHint),
            initialValue = existing ?: "",
            buttonText = getString(if (existing == null) R.string.Add else R.string.Save),
            maxLength = ContentFilterPolicy.MAX_REGEX_LENGTH,
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            enableRegexTester = true,
            validator = { text ->
                if (text.isEmpty()) {
                    ""
                } else {
                    try {
                        ContentFilterPolicy.validateAndCompile(text)
                        null
                    } catch (e: PatternSyntaxException) {
                        getString(R.string.WgContentFilterInvalidRegex) + "\n" + (e.description ?: "")
                    }
                }
            },
        ) { rgx ->
            if (existing != null && existing != rgx) {
                controller.removeRegexPattern(existing)
            }
            controller.addRegexPattern(rgx)
            listView.adapter?.update(true)
            true
        }
    }
}
