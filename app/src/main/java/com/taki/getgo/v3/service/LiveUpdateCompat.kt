package com.taki.getgo.v3.service

import android.app.Notification
import android.os.Build
import android.util.Log

/**
 * Beta3: Android 16 Live Updates (Fluid Cloud on ColorOS).
 * Beta4: the app now compiles against SDK 36 (targetSdk 36).
 *
 * The typed promotion API is split across API levels:
 * - [Notification.Builder.setShortCriticalText] exists in API
 *   36.0, so the platform-Builder notification path uses it
 *   directly (see GetGoDownloadService).
 * - `Builder.setRequestPromotedOngoing` only exists in SDK
 *   36.1, which this app does not compile against — so the
 *   promotion request is still written by hand, with the same
 *   extras the platform Builder writes
 *   ("android.requestPromotedOngoing" and
 *   "android.shortCriticalText"). Google's own docs bless the
 *   extras key as a valid promotion request, and it IS the
 *   mechanism on Android 16.0.
 *
 * What it does on Android 16: the progress notification is
 * promoted to a Live Update — the system shows it in the
 * capsule (Fluid Cloud) with the short critical text (the
 * percent) and the file name, and tapping it expands the same
 * notification into the full card. It is the SAME notification
 * object as the shade progress notification, so the design
 * language (% + speed + ETA + Pause/Resume/Cancel) is identical
 * everywhere by construction; the glass, the arc and the
 * animation live in the in-app card, because Android restricts
 * custom shade layouts since 12.
 *
 * Eligibility rules (Google's Live Updates docs): the
 * notification must be ongoing, must have a content title,
 * must use a standard style (BigTextStyle / ProgressStyle /
 * CallStyle / MetricStyle — NOT a custom RemoteViews), the
 * channel must not be IMPORTANCE_MIN, and the manifest must
 * declare POST_PROMOTED_NOTIFICATIONS. The API-36+ progress
 * notification in GetGoDownloadService is built to exactly
 * those rules (platform Builder + ProgressStyle, no custom
 * views); the pre-36 path keeps the custom GetGo layout.
 *
 * Do NOT gate posting on
 * NotificationManager.canPostPromotedNotifications(): on
 * ColorOS it returns false even when the chip renders
 * (tigerduck-app PR #126), so gating on it would hide the
 * notification. This helper never checks it — it only writes
 * the request extras, and logs hasPromotableCharacteristics()
 * so a logcat read tells whether the built notification is
 * eligible at all.
 *
 * Needs on-device confirmation on Taqi's OnePlus Ace 3: does
 * GetGo now appear in Settings > Live Alerts, and does the
 * capsule show during a download? Known open question: Android
 * 16 does not promote foreground-service notifications (that
 * only arrives in Android 17), so if the capsule still does
 * not appear, the next experiment is posting the Live Update
 * as a separate notification (NotificationManager.notify)
 * instead of as the foreground-service notification.
 */
object LiveUpdateCompat {

    private const val MIN_SDK = 36

    /**
     * Promote an already-built [notification] to a Live Update
     * with [shortCriticalText] in the capsule (e.g. "45%").
     * Call on the notification right before posting it
     * (notify / startForeground). Safe on any API level.
     */
    fun promote(notification: Notification, shortCriticalText: String) {
        if (Build.VERSION.SDK_INT < MIN_SDK) return
        runCatching {
            notification.extras.putBoolean("android.requestPromotedOngoing", true)
            notification.extras.putCharSequence("android.shortCriticalText", shortCriticalText)
            // Debug only: logcat tells whether this notification
            // is even eligible — if this is false, the capsule
            // cannot appear no matter what the toggle says.
            Log.d(
                "GetGoLiveUpdate",
                "requestPromotedOngoing shortCriticalText=$shortCriticalText " +
                    "hasPromotableCharacteristics=${notification.hasPromotableCharacteristics()}"
            )
        }
    }
}
