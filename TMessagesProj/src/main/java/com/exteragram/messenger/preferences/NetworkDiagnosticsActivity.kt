package com.exteragram.messenger.preferences

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import android.view.View
import com.exteragram.messenger.downloadSpeedBoost
import com.exteragram.messenger.uploadSpeedBoost
import com.exteragram.messenger.utils.network.NetworkDiagnosticsPolicy
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.StatsController
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter

/**
 * Measures Telegram response time (three RPC round trips) and the traffic the app is already
 * moving, then offers a Download/Upload boost recommendation. Nothing is applied without a tap.
 */
class NetworkDiagnosticsActivity : BasePreferencesActivity() {

    private enum class Item {
        RUN,
        APPLY,
    }

    private var running = false
    private var samples: LongArray? = null
    private var recommendation: NetworkDiagnosticsPolicy.Recommendation? = null
    private var receivedPerSecond = 0L
    private var sentPerSecond = 0L
    private var failed = false

    override fun getTitle(): String = getString(R.string.WgNetworkDiagnostics)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.WgNetworkDiagnostics)))
        items.add(
            uButton(
                Item.RUN,
                getString(if (running) R.string.WgNetworkRunning else R.string.WgNetworkRun),
                subtext = getString(R.string.WgNetworkRunInfo),
                searchable = false,
            )
        )
        items.add(UItem.asShadow())

        val current = samples
        if (failed) {
            items.add(UItem.asHeader(getString(R.string.WgNetworkResult)))
            items.add(UItem.asShadow(getString(R.string.WgNetworkFailed)))
        } else if (current != null) {
            items.add(UItem.asHeader(getString(R.string.WgNetworkResult)))
            for (i in current.indices) {
                items.add(UItem.asButton(100 + i, LocaleController.formatString(R.string.WgNetworkPingN, i + 1), "${current[i]} ms"))
            }
            items.add(UItem.asButton(110, getString(R.string.WgNetworkDownload), formatRate(receivedPerSecond)))
            items.add(UItem.asButton(111, getString(R.string.WgNetworkUpload), formatRate(sentPerSecond)))
            items.add(UItem.asShadow(getString(R.string.WgNetworkRateInfo)))
            recommendation?.let { rec ->
                items.add(UItem.asHeader(getString(R.string.WgNetworkRecommendation)))
                items.add(UItem.asButton(112, getString(R.string.DownloadSpeedBoost), boostName(rec.downloadMode())))
                items.add(UItem.asButton(113, getString(R.string.UploadSpeedBoost), getString(if (rec.uploadBoost()) R.string.WgNetworkOn else R.string.WgNetworkOff)))
                items.add(uButton(Item.APPLY, getString(R.string.WgNetworkApply), accent = true, searchable = false))
                items.add(UItem.asShadow(getString(R.string.WgNetworkApplyInfo)))
            }
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        when (item.id) {
            Item.RUN.ordinal + 1 -> runTest()
            Item.APPLY.ordinal + 1 -> applyRecommendation()
        }
    }

    private fun boostName(mode: Int) = getString(
        when (mode) {
            1 -> R.string.SpeedFast
            2 -> R.string.Ultra
            else -> R.string.BlurOff
        }
    )

    private fun formatRate(bytes: Long) = AndroidUtilities.formatFileSize(bytes) + "/s"

    private fun trafficTotals(): LongArray {
        val stats = StatsController.getInstance(currentAccount)
        var received = 0L
        var sent = 0L
        for (type in intArrayOf(StatsController.TYPE_MOBILE, StatsController.TYPE_WIFI)) {
            received += stats.getReceivedBytesCount(type, StatsController.TYPE_TOTAL)
            sent += stats.getSentBytesCount(type, StatsController.TYPE_TOTAL)
        }
        return longArrayOf(received, sent)
    }

    private fun runTest() {
        if (running) return
        running = true
        failed = false
        samples = null
        recommendation = null
        listView.adapter?.update(true)

        val before = trafficTotals()
        val started = SystemClock.elapsedRealtime()
        val results = LongArray(NetworkDiagnosticsPolicy.SAMPLES)
        measure(0, results) { ok ->
            val elapsed = SystemClock.elapsedRealtime() - started
            val after = trafficTotals()
            running = false
            if (!ok) {
                failed = true
            } else {
                receivedPerSecond = NetworkDiagnosticsPolicy.bytesPerSecond(before[0], after[0], elapsed)
                sentPerSecond = NetworkDiagnosticsPolicy.bytesPerSecond(before[1], after[1], elapsed)
                samples = results
                val manager = ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val unmetered = ApplicationLoader.isConnectedToWiFi() && manager?.isActiveNetworkMetered == false
                recommendation = NetworkDiagnosticsPolicy.recommend(
                    results,
                    ApplicationLoader.isConnectionSlow() || ApplicationLoader.isRoaming(),
                    unmetered,
                    receivedPerSecond,
                    sentPerSecond,
                    uploadSpeedBoost,
                )
            }
            if (fragmentView != null) listView.adapter?.update(true)
        }
    }

    private fun measure(index: Int, results: LongArray, done: (Boolean) -> Unit) {
        if (index >= results.size) {
            done(true)
            return
        }
        val sent = SystemClock.elapsedRealtime()
        ConnectionsManager.getInstance(currentAccount).sendRequest(TLRPC.TL_help_getNearestDc()) { _, error ->
            val spent = SystemClock.elapsedRealtime() - sent
            AndroidUtilities.runOnUIThread {
                if (error != null || isFinishing) {
                    done(false)
                } else {
                    results[index] = spent
                    measure(index + 1, results, done)
                }
            }
        }
    }

    private fun applyRecommendation() {
        val rec = recommendation ?: return
        downloadSpeedBoost = rec.downloadMode()
        uploadSpeedBoost = rec.uploadBoost()
        BulletinFactory.of(this).createSimpleBulletin(R.raw.done, getString(R.string.WgNetworkApplied)).show()
    }
}
