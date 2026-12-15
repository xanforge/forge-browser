package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.xanforge.forgebrowser.core.AdIds
import com.xanforge.forgebrowser.core.InterstitialPolicy

/**
 * Google Mobile Ads + UMP consent.
 *
 * Rules enforced here:
 * - Consent first: request UMP consent info, show the form if required,
 *   and only initialise/load ads when `canRequestAds()` is true.
 * - DEBUG builds use Google TEST ad units; release uses the real units
 *   (core/AdIds). Never test with real units — invalid traffic can get
 *   the AdMob account limited/banned.
 * - Pro users never see banner/interstitial (checked by callers via
 *   core policy + here for interstitial).
 * - Rewarded credit only from the reward-earned callback.
 */
object AdsManager {

    @Volatile
    var canRequestAds: Boolean = false
        private set

    @Volatile
    private var initialized = false

    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var rewardedLoading = false
    private var interstitialLoading = false
    private val retryHandler = Handler(Looper.getMainLooper())

    /** One delayed retry after a no-fill/offline load failure. */
    private fun scheduleRetry(context: Context, rewardedAd: Boolean) {
        retryHandler.postDelayed({
            if (!canRequestAds) return@postDelayed
            if (rewardedAd) preloadRewarded(context) else preloadInterstitial(context)
        }, RETRY_DELAY_MS)
    }

    /** Call once from MainActivity.onCreate. [onReady] fires when ads may load. */
    fun initWithConsent(activity: Activity, onReady: () -> Unit = {}) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    // Form dismissed or not required; check canRequestAds either way.
                    maybeInitialize(activity, consentInformation, onReady)
                }
            },
            {
                // Consent info update failed (offline etc.): only proceed if
                // a previous consent state already allows ad requests.
                maybeInitialize(activity, consentInformation, onReady)
            },
        )
        // Returning users with consent already gathered can load immediately.
        maybeInitialize(activity, consentInformation, onReady)
    }

    private fun maybeInitialize(
        activity: Activity,
        consentInformation: ConsentInformation,
        onReady: () -> Unit,
    ) {
        if (!consentInformation.canRequestAds()) return
        canRequestAds = true
        if (!initialized) {
            initialized = true
            MobileAds.initialize(activity.applicationContext)
            preloadInterstitial(activity.applicationContext)
            preloadRewarded(activity.applicationContext)
        }
        onReady()
    }

    fun privacyOptionsRequired(context: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(context)
            .privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            // The user may have revoked consent: re-read UMP state and
            // stop requesting/showing ads immediately if so.
            refreshConsentState(activity)
        }
    }

    /**
     * Re-sync [canRequestAds] with UMP after a privacy-options change.
     * Revocation drops preloaded ads so nothing stale can still show.
     */
    fun refreshConsentState(context: Context) {
        val allowed = UserMessagingPlatform.getConsentInformation(context)
            .canRequestAds()
        canRequestAds = allowed
        if (!allowed) {
            interstitial = null
            rewarded = null
        } else if (initialized) {
            preloadInterstitial(context.applicationContext)
            preloadRewarded(context.applicationContext)
        }
    }

    // ---- Banner (home + downloads only, never over browsing/FAB) ----

    fun bannerView(activity: Activity): AdView {
        val adView = AdView(activity)
        adView.adUnitId = AdIds.banner(BuildConfig.DEBUG)
        val metrics: DisplayMetrics = activity.resources.displayMetrics
        val widthDp = (metrics.widthPixels / metrics.density).toInt()
        adView.setAdSize(
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp),
        )
        adView.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        if (canRequestAds) adView.loadAd(AdRequest.Builder().build())
        return adView
    }

    // ---- Interstitial (after download completes, frequency-capped) ----

    private fun preloadInterstitial(context: Context) {
        if (!canRequestAds || interstitial != null || interstitialLoading) return
        interstitialLoading = true
        InterstitialAd.load(
            context,
            AdIds.interstitial(BuildConfig.DEBUG),
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    interstitialLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null
                    interstitialLoading = false
                    scheduleRetry(context, rewardedAd = false)
                }
            },
        )
    }

    /**
     * Show if policy allows (not Pro, caps, rewarded quiet period).
     * Returns true if shown. Safe to call on every download completion.
     */
    fun maybeShowInterstitial(activity: Activity): Boolean {
        if (!canRequestAds) return false
        val now = System.currentTimeMillis()
        val state = Prefs.interstitialState(activity)
        val allowed = InterstitialPolicy.canShow(
            state = state,
            nowMs = now,
            isPro = Prefs.isPro(activity),
            lastRewardUnlockMs = Prefs.lastRewardUnlockMs(activity),
        )
        val ad = interstitial
        if (!allowed || ad == null) {
            preloadInterstitial(activity.applicationContext)
            return false
        }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                // Frequency cap is consumed only by an ad that showed.
                Prefs.saveInterstitialState(
                    activity, InterstitialPolicy.onShown(state, now),
                )
            }

            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                preloadInterstitial(activity.applicationContext)
            }
        }
        ad.show(activity)
        return true
    }

    // ---- Rewarded (download-button unlock: 3 completed = 24h pass) ----

    fun preloadRewarded(context: Context) {
        if (!canRequestAds || rewarded != null || rewardedLoading) return
        rewardedLoading = true
        RewardedAd.load(
            context,
            AdIds.rewarded(BuildConfig.DEBUG),
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewarded = ad
                    rewardedLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewarded = null
                    rewardedLoading = false
                    scheduleRetry(context, rewardedAd = true)
                }
            },
        )
    }

    fun rewardedReady(): Boolean = rewarded != null

    /**
     * Show a rewarded ad. [onRewardEarned] fires ONLY on the SDK's
     * reward callback (ad watched to completion). [onClosedWithoutReward]
     * fires if the user closes early. [onUnavailable] if no ad is loaded
     * (no-fill/offline) — caller shows an honest retry message; the
     * counter is never incremented for an ad that didn't complete.
     */
    private const val RETRY_DELAY_MS = 60_000L

    fun showRewarded(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onClosedWithoutReward: () -> Unit,
        onUnavailable: () -> Unit,
    ) {
        val ad = rewarded
        if (!canRequestAds || ad == null) {
            preloadRewarded(activity.applicationContext)
            onUnavailable()
            return
        }
        rewarded = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadRewarded(activity.applicationContext)
                // Fire the outcome only now: showing the next unlock
                // sheet while the ad is still fullscreen stacks dialogs
                // underneath it. Credit still comes solely from the
                // reward-earned callback below.
                if (earned) onRewardEarned() else onClosedWithoutReward()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                preloadRewarded(activity.applicationContext)
                onUnavailable()
            }
        }
        ad.show(activity) { earned = true }
    }
}
