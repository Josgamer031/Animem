package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.model.LaunchDeepLink
import com.example.notifications.DeepLinkIntentHelper
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @org.junit.Before
  fun registerStubAdvertisingIdBinder() {
    val app = ApplicationProvider.getApplicationContext<Context>() as android.app.Application
    org.robolectric.Shadows.shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(
      Intent("com.google.android.gms.ads.identifier.service.START").setPackage("com.google.android.gms"),
      android.content.ComponentName("com.google.android.gms", "GmsAdvertisingIdService"),
      android.os.Binder()
    )
  }

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("KitsuneStream", appName)
    assertEquals("800458776", context.getString(R.string.unity_ads_game_id))
    assertEquals("BP_Interstitial_Android", context.getString(R.string.unity_ads_placement_id))
    assertEquals(false, com.example.ads.InterstitialAdManager.UNITY_TEST_MODE)
  }

  @Test
  fun `parse shared anime and episode deep links`() {
    val customAnime = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("kitsunestream://anime/latanime/dandadan"))
    )
    assertEquals(LaunchDeepLink.OpenAnimeDetail("dandadan", "latanime"), customAnime)

    val customEpisode = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("kitsunestream://episode/jkanime/frieren/18"))
    )
    assertTrue(customEpisode is LaunchDeepLink.OpenPlayer)
    val epLink = customEpisode as LaunchDeepLink.OpenPlayer
    assertEquals("frieren", epLink.slug)
    assertEquals(18, epLink.episodeNumber)
    assertEquals("jkanime", epLink.providerId)

    val jkWeb = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("https://jkanime.net/solo-leveling/12/"))
    ) as LaunchDeepLink.OpenPlayer
    assertEquals("solo-leveling", jkWeb.slug)
    assertEquals(12, jkWeb.episodeNumber)
    assertEquals("jkanime", jkWeb.providerId)

    val latWeb = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("https://latanime.org/ver/frieren-episodio-7"))
    ) as LaunchDeepLink.OpenPlayer
    assertEquals("frieren", latWeb.slug)
    assertEquals(7, latWeb.episodeNumber)
    assertEquals("latanime", latWeb.providerId)
  }

  @Test
  fun `generated share links hide server names round trip and resolve MainActivity`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pm = context.packageManager

    val dubAnimeHttps = DeepLinkIntentHelper.buildAnimeHttpsLink("/dandadan-latino/", com.example.model.AnimeProvider.LATANIME)
    val dubAnimeApp = DeepLinkIntentHelper.buildAnimeAppUri("/dandadan-latino/", com.example.model.AnimeProvider.LATANIME)
    val subEpHttps = DeepLinkIntentHelper.buildEpisodeHttpsLink("frieren 2", 18, com.example.model.AnimeProvider.JKANIME)
    val subEpApp = DeepLinkIntentHelper.buildEpisodeAppUri("frieren 2", 18, com.example.model.AnimeProvider.JKANIME)

    assertEquals("https://kitsunestream.app/anime/dub/dandadan-latino", dubAnimeHttps)
    assertEquals("kitsunestream://anime/dub/dandadan-latino", dubAnimeApp)
    assertEquals("https://kitsunestream.app/episode/sub/frieren%202/18", subEpHttps)
    assertEquals("kitsunestream://episode/sub/frieren%202/18", subEpApp)

    val shareAnimeText = DeepLinkIntentHelper.buildAnimeShareText(
      title = "DanDaDan",
      slug = "dandadan-latino",
      provider = com.example.model.AnimeProvider.LATANIME,
      hasBothAudio = true
    )
    assertTrue(shareAnimeText.contains(dubAnimeHttps))
    assertTrue(shareAnimeText.contains(dubAnimeApp))
    assertTrue(!shareAnimeText.contains("latanime", ignoreCase = true))
    assertTrue(!shareAnimeText.contains("jkanime", ignoreCase = true))

    val shareEpText = DeepLinkIntentHelper.buildEpisodeShareText(
      title = "Frieren",
      episodeNumber = 18,
      slug = "frieren 2",
      provider = com.example.model.AnimeProvider.JKANIME
    )
    assertTrue(shareEpText.contains(subEpHttps))
    assertTrue(shareEpText.contains(subEpApp))
    assertTrue(!shareEpText.contains("jkanime", ignoreCase = true))

    // Round-trip parsing
    assertEquals(
      LaunchDeepLink.OpenAnimeDetail("dandadan-latino", "latanime"),
      DeepLinkIntentHelper.parse(Intent(Intent.ACTION_VIEW, Uri.parse(dubAnimeHttps)))
    )
    assertEquals(
      LaunchDeepLink.OpenAnimeDetail("dandadan-latino", "latanime"),
      DeepLinkIntentHelper.parse(Intent(Intent.ACTION_VIEW, Uri.parse(dubAnimeApp)))
    )
    assertEquals(
      LaunchDeepLink.OpenAnimeDetail("dandadan-latino", "latanime"),
      DeepLinkIntentHelper.parse(Intent(Intent.ACTION_VIEW, Uri.parse("http://www.kitsunestream.app/anime/dub/dandadan-latino")))
    )
    val parsedSubEpHttps = DeepLinkIntentHelper.parse(Intent(Intent.ACTION_VIEW, Uri.parse(subEpHttps))) as LaunchDeepLink.OpenPlayer
    assertEquals("frieren 2", parsedSubEpHttps.slug)
    assertEquals(18, parsedSubEpHttps.episodeNumber)
    assertEquals("jkanime", parsedSubEpHttps.providerId)

    val parsedSubEpApp = DeepLinkIntentHelper.parse(Intent(Intent.ACTION_VIEW, Uri.parse(subEpApp))) as LaunchDeepLink.OpenPlayer
    assertEquals("frieren 2", parsedSubEpApp.slug)
    assertEquals(18, parsedSubEpApp.episodeNumber)
    assertEquals("jkanime", parsedSubEpApp.providerId)

    // AndroidManifest intent-filter resolution
    listOf(
      dubAnimeHttps,
      dubAnimeApp,
      subEpHttps,
      subEpApp,
      "http://kitsunestream.app/anime/sub/naruto",
      "https://www.kitsunestream.app/episode/dub/naruto/3"
    ).forEach { url ->
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
      val matches = pm.queryIntentActivities(intent, 0)
      assertTrue(
        "Expected MainActivity to resolve $url, got $matches",
        matches.any { it.activityInfo?.name == MainActivity::class.java.name }
      )
    }
  }

  @Test
  fun `repository queues and consumes explore category and genre filters`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = com.example.data.JkAnimeRepository(context)

    repository.requestExploreCategory(
      provider = com.example.model.AnimeProvider.JKANIME,
      type = "peliculas"
    )
    val catFilter = repository.pendingExploreFilter.value
    assertEquals(com.example.model.AnimeProvider.JKANIME, catFilter?.provider)
    assertEquals("peliculas", catFilter?.type)
    assertEquals("", catFilter?.status)

    repository.consumePendingExploreFilter()
    assertEquals(null, repository.pendingExploreFilter.value)

    repository.requestExploreGenre(
      provider = com.example.model.AnimeProvider.LATANIME,
      rawGenre = "Ciencia Ficción"
    )
    val genreFilter = repository.pendingExploreFilter.value
    assertEquals(com.example.model.AnimeProvider.LATANIME, genreFilter?.provider)
    assertEquals("sci-fi", genreFilter?.genre)
  }

  @Test
  fun `widget tab deep links and snapshot store theme persist cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scheduleIntent = DeepLinkIntentHelper.putOpenTabExtras(
      Intent(),
      DeepLinkIntentHelper.TAB_SCHEDULE
    )
    val parsedTab = DeepLinkIntentHelper.parse(scheduleIntent)
    assertEquals(LaunchDeepLink.OpenTab(DeepLinkIntentHelper.TAB_SCHEDULE), parsedTab)

    com.example.widget.WidgetSnapshotStore.updateTheme(
      context = context,
      colorTheme = com.example.model.AppColorTheme.CYBER_CYAN,
      amoledBlack = true
    )
    val loaded = com.example.widget.WidgetSnapshotStore.load(context)
    assertEquals(com.example.model.AppColorTheme.CYBER_CYAN, loaded.resolvedColorTheme())
    assertTrue(loaded.amoledBlack)
  }

  @Test
  fun `user preferences store triggers ad on first episode and every 3 episodes thereafter`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.data.UserPreferencesStore(context)

    val c1 = com.example.ads.EpisodeAdCadence.evaluate(store.resetEpisodesWatchedForAdsToFirst())
    val c2 = com.example.ads.EpisodeAdCadence.evaluate(store.incrementEpisodesWatchedForAds())
    val c3 = com.example.ads.EpisodeAdCadence.evaluate(store.incrementEpisodesWatchedForAds())
    val c4 = com.example.ads.EpisodeAdCadence.evaluate(store.incrementEpisodesWatchedForAds())

    assertEquals(true, c1.shouldShowAd)
    assertEquals(false, c2.shouldShowAd)
    assertEquals(false, c3.shouldShowAd)
    assertEquals(true, c4.shouldShowAd)
  }

  @Test
  fun `repository triggers ad on first episode of session even if previous runs saved higher count`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.data.UserPreferencesStore(context)
    // Simulate a previous app session that ended on episode 2
    store.incrementEpisodesWatchedForAds()
    store.incrementEpisodesWatchedForAds()

    val repository = com.example.data.JkAnimeRepository(context)
    val ep1 = repository.recordEpisodeStartedForAdCadence()
    val ep2 = repository.recordEpisodeStartedForAdCadence()
    val ep3 = repository.recordEpisodeStartedForAdCadence()
    val ep4 = repository.recordEpisodeStartedForAdCadence()

    assertEquals(true, ep1.shouldShowAd)
    assertEquals(1, ep1.totalEpisodesCount)
    assertEquals(false, ep2.shouldShowAd)
    assertEquals(false, ep3.shouldShowAd)
    assertEquals(true, ep4.shouldShowAd)
  }

  @Test
  fun `interstitial ad manager activates and dismisses fallback overlay when Unity Ads is unavailable`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.example.ads.InterstitialAdManager(context)

    assertEquals(false, manager.isAdShowing.value)
    assertEquals(false, manager.showFallbackAd.value)

    assertTrue(manager.showFallbackNow())
    assertEquals(true, manager.isAdShowing.value)
    assertEquals(true, manager.showFallbackAd.value)

    manager.dismissFallbackAd()
    assertEquals(false, manager.isAdShowing.value)
    assertEquals(false, manager.showFallbackAd.value)
  }

  @Test
  fun `webview cache sanitizer creates and repairs code cache wasm directory`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val codeCache = java.io.File(context.cacheDir, "WebView/Default/HTTP Cache/Code Cache")
    codeCache.mkdirs()
    val blockingFile = java.io.File(codeCache, "wasm")
    blockingFile.writeText("corrupt")
    assertTrue(blockingFile.isFile)

    WebViewCacheSanitizer.prepare(context, forceRecheck = true)

    assertTrue(blockingFile.exists())
    assertTrue(blockingFile.isDirectory)
    assertTrue(blockingFile.canWrite())
  }

  @Test
  fun `ad-free entitlement persists in store and suppresses episode ad cadence`() = kotlinx.coroutines.test.runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repository = com.example.data.JkAnimeRepository(context)

    repository.setAdFreePurchased(true)
    val cadence = repository.recordEpisodeStartedForAdCadence()
    assertEquals(false, cadence.shouldShowAd)
    assertEquals(0, cadence.totalEpisodesCount)

    repository.setAdFreePurchased(false)
    val enabledCadence = repository.recordEpisodeStartedForAdCadence()
    assertEquals(true, enabledCadence.shouldShowAd)
    assertEquals(1, enabledCadence.totalEpisodesCount)
  }

  @Test
  fun `interstitial ad manager suppresses ads and clears fallback when ad-free is enabled`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.example.ads.InterstitialAdManager(context)

    assertTrue(manager.showFallbackNow())
    assertEquals(true, manager.showFallbackAd.value)

    manager.setAdFree(true)
    assertEquals(true, manager.isAdFree.value)
    assertEquals(false, manager.showFallbackAd.value)
    assertEquals(false, manager.isAdShowing.value)
    assertEquals(false, manager.showFallbackNow())
    assertEquals(false, manager.showIfReadyOrFallback(null))
  }

  @Test
  fun `paypal deep links and url allowlist validate safely`() {
    val ret = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("kitsunestream://paypal-return?token=5O190127TN364715T&PayerID=ABC123"))
    )
    assertEquals(LaunchDeepLink.PayPalReturn("5O190127TN364715T"), ret)

    val cancel = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("kitsunestream://paypal-cancel?token=5O190127TN364715T"))
    )
    assertEquals(LaunchDeepLink.PayPalCancel("5O190127TN364715T"), cancel)

    val invalidToken = DeepLinkIntentHelper.parse(
      Intent(Intent.ACTION_VIEW, Uri.parse("kitsunestream://paypal-return?token=bad%20token!"))
    )
    assertEquals(LaunchDeepLink.PayPalReturn(""), invalidToken)

    assertTrue(
      com.example.billing.PayPalCheckoutManager.isAllowedPayPalUrl(
        "https://www.sandbox.paypal.com/checkoutnow?token=5O190127TN364715T",
        null
      )
    )
    assertEquals(
      false,
      com.example.billing.PayPalCheckoutManager.isAllowedPayPalUrl(
        "http://www.paypal.com/checkoutnow?token=5O190127TN364715T",
        null
      )
    )
    assertEquals(
      false,
      com.example.billing.PayPalCheckoutManager.isAllowedPayPalUrl(
        "https://evil-phishing.example.com/paypal",
        null
      )
    )

    val placeholderCfg = com.example.billing.PayPalConfig(
      clientId = "PAYPAL_CLIENT_ID_PLACEHOLDER",
      clientSecret = "PAYPAL_CLIENT_SECRET_PLACEHOLDER",
      environment = "sandbox",
      priceUsd = "2.00",
      backendBaseUrl = ""
    )
    assertEquals(false, placeholderCfg.isConfigured)
  }

  @Test
  fun `paypal checkout manager captures completed order and persists ad-free entitlement`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.data.UserPreferencesStore(context)
    val config = com.example.billing.PayPalConfig(
      clientId = "test_client_id_123",
      clientSecret = "test_client_secret_456",
      environment = "sandbox",
      priceUsd = "2.00",
      backendBaseUrl = ""
    )
    val fakeClient = okhttp3.OkHttpClient.Builder()
      .addInterceptor { chain ->
        val req = chain.request()
        val url = req.url.toString()
        val jsonBody = when {
          url.endsWith("/v1/oauth2/token") -> """{"access_token":"tok_abc","expires_in":3600}"""
          url.endsWith("/v2/checkout/orders/5O190127TN364715T") ->
            """{"id":"5O190127TN364715T","status":"APPROVED","purchase_units":[{"amount":{"currency_code":"USD","value":"2.00"}}]}"""
          url.endsWith("/v2/checkout/orders/5O190127TN364715T/capture") ->
            """{"id":"5O190127TN364715T","status":"COMPLETED","purchase_units":[{"payments":{"captures":[{"status":"COMPLETED","amount":{"currency_code":"USD","value":"2.00"}}]}}]}"""
          else -> "{}"
        }
        okhttp3.Response.Builder()
          .request(req)
          .protocol(okhttp3.Protocol.HTTP_1_1)
          .code(200)
          .message("OK")
          .body(jsonBody.toResponseBody("application/json".toMediaType()))
          .build()
      }
      .build()

    var verifiedOrderId = ""
    val manager = com.example.billing.PayPalCheckoutManager(
      appContext = context,
      config = config,
      okHttpClient = fakeClient,
      ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      onPaymentVerified = { receipt ->
        verifiedOrderId = receipt.orderId
        store.setPayPalAdFreeVerified(receipt.orderId)
      }
    )

    manager.handleReturnDeepLink("5O190127TN364715T")
    val deadline = System.currentTimeMillis() + 5_000L
    while (manager.uiState.value.isBusy && System.currentTimeMillis() < deadline) {
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    assertEquals("5O190127TN364715T", verifiedOrderId)
    assertEquals("5O190127TN364715T", manager.uiState.value.verifiedOrderId)
    assertEquals(null, manager.uiState.value.pendingOrderId)
    assertEquals(false, manager.uiState.value.isError)
  }

  @Test
  fun `paypal checkout requires google sign-in and hosted button approval persists owner uid`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.data.UserPreferencesStore(context)
    val hostedOnlyConfig = com.example.billing.PayPalConfig(
      clientId = "BAAFMvYPvOh_Tt6WPGuBCTZrsL9RsqooSWeiXmVZmn5yR8_6PNmAwzL1icWy-Z5O1GRhsgeGVxDQg01pSA",
      clientSecret = "PAYPAL_CLIENT_SECRET_PLACEHOLDER",
      environment = "live",
      priceUsd = "2.00",
      backendBaseUrl = ""
    )

    var savedOrder = ""
    val manager = com.example.billing.PayPalCheckoutManager(
      appContext = context,
      config = hostedOnlyConfig,
      ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined,
      onPaymentVerified = { receipt ->
        savedOrder = receipt.orderId
        store.setPayPalAdFreeVerified(receipt.orderId, ownerUid = "google_uid_abc")
      }
    )

    // Without signed-in Google userId, checkout must be blocked
    manager.startCheckout(activity = null, userId = null)
    assertEquals(false, manager.uiState.value.showHostedButtonDialog)
    assertEquals(true, manager.uiState.value.isError)

    // With signed-in Google userId, hosted button checkout opens and approves cleanly
    manager.startCheckout(activity = null, userId = "google_uid_abc")
    assertEquals(true, manager.uiState.value.showHostedButtonDialog)
    assertEquals(false, manager.uiState.value.isError)

    manager.confirmHostedButtonApproval("HOSTED_ORDER_987654")
    val deadline = System.currentTimeMillis() + 5_000L
    while (manager.uiState.value.isBusy && System.currentTimeMillis() < deadline) {
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      Thread.sleep(20)
    }
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    assertEquals("HOSTED_ORDER_987654", savedOrder)
    assertEquals("HOSTED_ORDER_987654", manager.uiState.value.verifiedOrderId)
    val prefs = store.preferencesFlow.first()
    assertEquals(true, prefs.isAdFree)
    assertEquals("google_uid_abc", prefs.adFreeOwnerUid)

    store.clearAdFreeEntitlement()
    val cleared = store.preferencesFlow.first()
    assertEquals(false, cleared.isAdFree)
    assertEquals("", cleared.adFreeOwnerUid)
  }

  @Test
  fun `unity ads manager starts loading immediately on app entry and cancels pending load cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.example.ads.InterstitialAdManager(context)

    // Entry initialization immediately transitions out of Idle toward Loading/Ready/Failed without manual reload
    manager.initializeAndPreload()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    assertTrue(manager.adStatus.value != com.example.ads.InterstitialAdStatus.Idle)

    // Pure SDK-only mode remains available without eager load
    val passiveManager = com.example.ads.InterstitialAdManager(context)
    passiveManager.initializeSdkOnly(preloadWhenReady = false)
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    assertEquals(com.example.ads.InterstitialAdStatus.Idle, passiveManager.adStatus.value)

    manager.cancelPendingLoad()
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    assertEquals(false, manager.isAdReady.value)
  }

  @Test
  fun `http client uses secure IPv4 DoH DNS and sorts IPv4 addresses first`() {
    val httpClient = com.example.data.JkAnimeHttpClient()
    assertTrue(httpClient.okHttpClient.dns is com.example.data.SecureIpv4DohDns)

    val sampleDohJson = """
      {
        "Status": 0,
        "Answer": [
          {"name": "example.com", "type": 28, "TTL": 300, "data": "2606:2800:220:1:248:1893:25c8:1946"},
          {"name": "example.com", "type": 1, "TTL": 120, "data": "93.184.216.34"}
        ]
      }
    """.trimIndent()
    val (parsedIps, ttl) = com.example.data.SecureIpv4DohDns.parseDohIpv4Json(sampleDohJson)
    assertEquals(1, parsedIps.size)
    assertEquals("93.184.216.34", parsedIps.first().hostAddress)
    assertEquals(120L, ttl)

    val v6 = java.net.InetAddress.getByName("2606:4700:4700::1111")
    val v4 = java.net.InetAddress.getByName("1.1.1.1")
    val sorted = com.example.data.SecureIpv4DohDns.sortIpv4First(listOf(v6, v4))
    assertEquals(listOf(v4, v6), sorted)
  }

  @Test
  fun `unity ads DI network client uses OkHttp3Client with SecureIpv4DohDns and guards AdServices`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.unity3d.services.core.properties.ClientProperties.setApplicationContext(context)

    val applied = com.example.ads.UnityAdsNetworkConfigurator.installSecureDohDns(
      context = context,
      forceReapply = true
    )
    assertEquals(null, com.example.ads.UnityAdsNetworkConfigurator.lastError)
    assertTrue(applied)
    assertEquals(null, System.getProperty("java.net.preferIPv6Addresses"))
    assertTrue(com.example.ads.UnityAdsNetworkConfigurator.okHttpClient.dns is com.example.data.SecureIpv4DohDns)
    assertTrue(com.example.ads.UnityAdsNetworkConfigurator.shouldDisableAdServicesMeasurement(context))

    val registry = com.unity3d.services.core.di.ServiceProvider.getRegistry()
    val httpClient = registry.resolveService<com.unity3d.services.core.network.core.HttpClient>(
      com.unity3d.services.core.di.ServiceKey("", com.unity3d.services.core.network.core.HttpClient::class)
    )
    assertEquals("com.unity3d.services.core.network.core.OkHttp3Client", httpClient.javaClass.name)
    assertEquals(com.example.ads.UnityAdsNetworkConfigurator.installedHttpClient, httpClient)

    val clientField = httpClient.javaClass
      .getDeclaredField("client")
      .apply { isAccessible = true }
    val internalOkHttp = clientField.get(httpClient) as okhttp3.OkHttpClient
    assertTrue(internalOkHttp.dns is com.example.data.SecureIpv4DohDns)

    val provider = registry.resolveService<com.unity3d.ads.core.domain.HttpClientProvider>(
      com.unity3d.services.core.di.ServiceKey("", com.unity3d.ads.core.domain.HttpClientProvider::class)
    )
    val providedClient = provider.invoke()
    assertEquals(httpClient, providedClient)

    assertEquals(
      android.content.pm.PackageManager.PERMISSION_DENIED,
      context.checkSelfPermission("android.permission.ACCESS_ADSERVICES_ATTRIBUTION")
    )

    val attrClass = Class.forName("com.unity3d.ads.core.domain.attribution.AndroidAttribution")
    val attrKey = com.unity3d.services.core.di.ServiceKey("", attrClass.kotlin)
    val attrInstance = registry.resolveServiceOrNull<Any>(attrKey)
    org.junit.Assert.assertNotNull(attrInstance)
    val mmDelegate = attrClass.getDeclaredField("measurementManager\$delegate")
      .apply { isAccessible = true }
      .get(attrInstance!!) as Lazy<*>
    assertEquals(null, mmDelegate.value)
  }

  @Test
  fun `interstitial ad manager auto-closes stuck ad within 20 seconds and finishes tracked ad activity`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = com.example.ads.InterstitialAdManager(context)
    assertEquals(20_000L, com.example.ads.InterstitialAdManager.ACTIVE_SHOW_TIMEOUT_MS)

    val hostController = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).create().start().resume()
    val adActivityController = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).create().start().resume()
    val adActivity = adActivityController.get()

    manager.setHasLoadedPlacementForTest(true)
    manager.unityShowLauncher = { _, placementId, _, listener ->
      manager.trackUnityAdActivityForTest(adActivity)
      listener.onUnityAdsShowStart(placementId)
    }

    var completed = false
    val started = manager.showIfReady(hostController.get()) {
      completed = true
    }
    assertTrue(started)
    assertEquals(true, manager.isAdShowing.value)

    // Still showing at 19s
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
      .idleFor(java.time.Duration.ofMillis(19_000L))
    assertEquals(false, completed)
    assertEquals(true, manager.isAdShowing.value)
    assertEquals(false, adActivity.isFinishing)

    // Auto-closed after 20s
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
      .idleFor(java.time.Duration.ofMillis(1_500L))
    assertTrue(completed)
    assertEquals(false, manager.isAdShowing.value)
    assertTrue(adActivity.isFinishing)
  }
}


