package com.taki.getgo.v3.ui.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.taki.getgo.R
import com.taki.getgo.v3.domain.usecase.EnqueueDownloadUseCase
import com.taki.getgo.v3.service.GetGoDownloadService
import com.taki.getgo.v3.util.LinkParser
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * v3 share target: "Share -> GetGo" from any app starts a download
 * WITHOUT opening GetGo's main screen. No UI at all: the link is
 * extracted, enqueued in Room, the foreground service is started
 * (progress notification), and this activity finishes at once, so
 * the user stays in the app they shared from.
 *
 * Shared links always use Video / Best — the share sheet carries
 * no quality choice. A paused download owns the one-download slot,
 * so a shared link cannot start until it is resumed or cancelled;
 * that is said out loud instead of failing silently.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject
    lateinit var enqueueDownload: EnqueueDownloadUseCase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = LinkParser.extractLink(intent?.getStringExtra(Intent.EXTRA_TEXT))
        if (link == null) {
            Toast.makeText(this, getString(R.string.share_no_link), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        lifecycleScope.launch {
            when (enqueueDownload(link, false, "Best")) {
                is EnqueueDownloadUseCase.Result.Enqueued -> {
                    GetGoDownloadService.startQueue(this@ShareReceiverActivity)
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        getString(R.string.share_downloading),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is EnqueueDownloadUseCase.Result.AlreadyQueued ->
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        "That link is already downloading.",
                        Toast.LENGTH_LONG
                    ).show()
                is EnqueueDownloadUseCase.Result.Rejected ->
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        getString(R.string.status_paused_exists),
                        Toast.LENGTH_LONG
                    ).show()
            }
            finish()
            overridePendingTransition(0, 0)
        }
    }
}
