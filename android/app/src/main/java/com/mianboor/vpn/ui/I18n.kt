package com.mianboor.vpn.ui

/** Bilingual strings for the Mianboor Android app (ported 1:1 from the web demo). */

enum class Lang { EN, FA }

const val TG_SUPPORT = "https://t.me/member9"
/** کانال رسمی مین‌بور — از صفحهٔ اصلی (کنار لوکیشن مقصد) و انتهای حریم خصوصی لینک می‌شود. */
const val TG_CHANNEL = "https://t.me/Mianboor"

interface Strings {
    val home: String
    val servers: String
    val account: String
    val settings: String
    val notConnected: String
    val connecting: String
    val connected: String
    val tapProtect: String
    val download: String
    val upload: String
    val tabAll: String
    val tabFree: String
    val tabPremium: String
    // v2.8: پنل حساب — مطابق دمو
    val verified: String
    // v3.2 — نشان ترافیک واقعی + شیت تازه‌ها
    val trafficOk: String
    val whatsNewTitle: String
    val whatsNewOk: String
    val sessionLabel: String
    val setPass: String
    val passPlaceholder: String
    val passSaved: String
    val deleteAcc: String
    val deleteAccAsk: String
    val deleteAccWarn: String
    val deleteAccYes: String
    val deleteAccDone: String
    val svCurrent: String
    val allServices: String
    val moreOptions: String
    val lessOptions: String
    val vipData: String
    val usersOnline: String
    val credit: String
    val days: String
    val autoReconnect: String
    val autoReconnectSub: String
    val cancel: String
    val inboxRowSub: String
    val selectLocation: String
    val search: String
    val smart: String
    val smartSub: String
    val locations: String
    val noMatch: String
    val livePing: String
    val syncErrorTitle: String
    val inbox: String
    val inboxEmpty: String
    val markAllRead: String
    val popupOk: String
    val best: String
    val premiumLockSub: String
    val planFree: String
    val planFreeSub: String
    val planPremium: String
    val planPremiumSub: String
    fun quotaOf(u: String, total: String): String
    val dataUsage: String
    val resetsOn: String
    val trialUsedTitle: String
    val trialUsedSub: String
    val unlimited: String
    val validUntil: String
    val killSwitch: String
    val killSwitchSub: String
    val autoConnect: String
    val autoConnectSub: String
    val split: String
    val splitSubOff: String
    fun splitSubOn(n: Int, mode: String): String
    val modeExcl: String
    val modeIncl: String
    val support: String
    val supportSub: String
    val renewRow: String
    val renewWhat: String
    val renewExplain: String
    val deviceId: String
    val deviceIdSub: String
    val copied: String
    val upgrade: String
    val renewBtn: String
    val trialOverUpsell: String
    val plansTitle: String
    val currentPlan: String
    val freeFeat: String
    val premFeat: String
    val pickPlan: String
    val m1: String
    val m3: String
    val m6: String
    val price1: String
    val price3: String
    val price6: String
    val sub1: String
    val sub3: String
    val sub6: String
    val popular: String
    val bestValue: String
    val continuePay: String
    val payTitle: String
    val payGateway: String
    val payGatewaySub: String
    val viaTelegram: String
    val viaTelegramSub: String
    val payCardLabel: String
    val payHolderLabel: String
    val payAmountLabel: String
    val payCardHint: String
    val payCopiedCard: String
    val payOrderId: String
    val processing: String
    val paySuccess: String
    val orderPlaced: String
    val orderPlacedSub: String
    val openTelegram: String
    val done: String
    val orderApprovedToast: String
    val orderRejectedToast: String
    val orderPlacedToast: String
    val splitTitle: String
    val splitSearch: String
    val splitModeExcl: String
    val splitModeIncl: String
    val splitExclHint: String
    val splitInclHint: String
    fun exclCount(n: Int): String
    fun inclCount(n: Int): String
    val exclCount0: String
    val inclCount0: String
    val resetSplit: String
    val splitApplyHint: String
    val theme: String
    val themeSub: String
    val reinstallSim: String
    val reinstallSimSub: String
    val reinstallDoneToast: String
    val language: String
    val livePingSet: String
    val livePingSetDesc: String
    val blockQuic: String
    val blockQuicSub: String
    val about: String
    fun aboutLine(v: String): String
    val noKey: String
    val noServers: String
    val syncRefresh: String
    val syncing: String
    val syncNever: String
    fun syncOkAgo(mins: String): String
    val syncFail: String
    val syncRetry: String
    val connectingMsgs: List<String>
    val scanningMsgs: List<String>
    val errPermission: String
    val errNoConfig: String
    val errSetup: String
    val errServer: String
    val errNetwork: String
    val errGeneric: String
    val setupTitle: String
    val setupDesc: String
    val saveBtn: String
    val savedToast: String
    val yourIp: String
    fun connectFlash(from: String, to: String): String
    val usageDetails: String
    val usageThisMonth: String
    val usageByApp: String
    val usageAppSub: String
    val usageByServer: String
    val usageSrvSub: String
    val updateTitle: String
    fun updateSub(v: String): String
    val updateBtn: String
    val updateLater: String
    fun pendingOrders(n: Int): String
    val serverOldWarn: String

    // ── referral — دعوت دوستان ──
    val invite: String
    val inviteSub: String
    val giftNote: String
    val yourCode: String
    val copyBtn: String
    val copyLink: String
    val friendsJoined: String
    val giftDaysLabel: String
    fun claimGift(days: Int): String
    val noGiftYet: String
    val friendJoined: String
    val friendBought: String
    fun daysShort(days: Int): String
    val inviteHow: String
    val invStep1: String
    val invStep2: String
    val invStep3: String
    val enterCodeTitle: String
    val enterCodeSub: String
    val applyCode: String
    val refOk: String
    val refAlready: String
    val refBad: String
    val refSelf: String
    val refOffline: String
    fun claimedOk(days: Int): String

    // ── پشتیبانی آنلاین ──
    val supportOnline: String
    val supportSubChat: String
    // v3.1 — پشتیبانی آنلاین ویژهٔ پرمیوم (روی قفل)
    val supportPremiumLock: String
    val supportPremiumLockSub: String
    val chatWith: String
    val aiOnline: String
    val chatWelcome: String
    val chatPlaceholder: String
    val quick1: String
    val quick2: String
    val quick3: String
    val quick4: String
    val aiFailed: String
    val chatHuman: String

    // ── پنل مدیریت: تب Update + آهنگساز اعلان ──
    val tabUpdate: String
    val updCurVer: String
    val updCurSub: String
    val updPubTitle: String
    val updVerLabel: String
    val updCodeLabel: String
    val updUrlLabel: String
    val updPublish: String
    val updOk: String
    val updFail: String
    val updNoKey: String
    val nTypeLabel: String
    val nAudience: String
    val nDelivery: String
    val nSend: String
    val kInfo: String
    val kGift: String
    val kWarn: String
    val kUpdate: String
    val aAll: String
    val aFree: String
    val aPremium: String
    val dInbox: String
    val dPopup: String
    val dPush: String

    // ── v2: محافظت اتصال + امکانات جدید ──
    val connSection: String
    val failover: String
    val failoverSub: String
    val autoReconn: String
    val autoReconnSub: String
    val stealth: String
    val stealthSub: String
    val stealthNormal: String
    val stealthStrict: String
    val stealthBadge: String
    val blockedTitle: String
    val blockedSub: String
    val dns: String
    val dnsSub: String
    val dnsAuto: String
    val dnsCf: String
    val dnsGoogle: String
    val dnsCustom: String
    val dnsCustomHint: String
    val speedTest: String
    val speedResultSub: String
    val speedPing: String
    val speedDown: String
    val speedUp: String
    val speedTesting: String
    val speedDone: String
    val speedFail: String
    val speedNeedConn: String
    val importTitle: String
    val importLinkTab: String
    val importSubTab: String
    val importLinkHint: String
    val importSubHint: String
    val importName: String
    val importDefaultName: String
    val importAdd: String
    val importInvalid: String
    val importFetch: String
    val importFetching: String
    val importAdded: String
    val importSubOk: String
    val importSubFail: String
    val qrScan: String
    val qrPrompt: String
    val qrNote: String
    val wallet: String
    val walletSub: String
    val walletBalance: String
    val toman: String
    val walletTopupNote: String
    val walletRedeem: String
    val walletRedeemPh: String
    val walletRedeemBtn: String
    val walletTxs: String
    val txTopup: String
    val txPay: String
    val walletRedeemOk: String
    val walletRedeemBad: String
    val walletPayOk: String
    val walletPayLow: String
    val walletOff: String
    val promoPh: String
    val promoApply: String
    val promoBad: String
    val payWallet: String
    val walletPayNote: String
    val walletOpenRow: String
    val quotaWarnCta: String
    val expiryWarnCta: String
    val usageChart: String
    val usageChartSub: String
    val chartToday: String
    val privacyRow: String
    val privacyRowSub: String
    val privacyTitle: String
    val p1t: String
    val p1b: String
    val p2t: String
    val p2b: String
    val p3t: String
    val p3b: String
    val p4t: String
    val p4b: String
    val p5t: String
    val p5b: String
    val p6t: String
    val p6b: String
    val codesTab: String
    val codesGift: String
    val codesPromo: String
    val codesAmount: String
    val codesPercent: String
    val codesCreate: String
    val codesDelete: String
    val codesUsed: String
    val codesCreated: String

    fun quotaWarn(pct: Int): String
    fun expiryWarn(days: Int): String
    fun failoverToast(server: String): String
    fun promoOk(pct: Int): String

    // ── v2.1: توضیح ضد-فیلترینگ + اعمال فوری DNS + پروکسی تلگرام ──
    val stealthNote: String
    val dnsAppliedToast: String
    val tgProxy: String
    val tgFastest: String
    val tgLoading: String
    val tgInAppToast: String
    val tgNote: String

    // ── v2.7 ──
    val tgEmpty: String
    val guardian: String
    val guardianSub: String
    val guardianCount: (Int) -> String
    val guardianCta: String
    val gBlocked: String
    val gAllowed: String
    val gAds: String
    val gTrackers: String
    val gAdult: String
    val gYt: String
    val gGambling: String
    val gGov: String
    val gPay: String
    val gSocial: String
    val gCrypto: String
    val gFake: String
    val advEngine: String
    val proxyMode: String
    val proxyModeSub: String
    val mux: String
    val muxSub: String
    val tether: String
    val tetherSub: String
    val tetherTitle: String
    val tetherOn: String
    val tetherDesc: String
    val tetherHost: String
    val tetherPort: String
    val tetherOnToast: String
    val socksPortRow: String
    val batteryOff: String
    val batteryOffSub: String
    val batteryOffDone: String
    val batteryOffIdle: String
    val serverListSec: String
    val groupCountry: String
    val groupCountrySub: String
    val sortTip: String
    val sortPing: String
    val sortAz: String
    val versionRow: String
    val verUpToDate: String
    val verReady: String
    val verChecking: String
    val verNewAvailable: (String) -> String
    val verNewSub: String
    val verDownloadBtn: String
    val verDownloading: (Int) -> String
    val verReadyInstall: String
    val verInstallBtn: String
    val verPermNeeded: String
    val verCheckFail: String
    val verStaleRe: String
    val verInAppNote: String
    val favSection: String
    val blockIr: String
    val blockIrSub: String
    val applyNextConn: String
    // ── v2.9.7: fragment / قفل اپ / اشتراک ──
    val fragment: String
    val fragmentSub: String
    val bioLock: String
    val bioLockSub: String
    val bioPromptTitle: String
    val bioPromptSub: String
    val bioNeedPass: String
    val bioWrongPass: String
    val passClear: String
    val unlockBtn: String
    val usePassBtn: String
    val subAuto: String
    val subAutoSub: String
    fun subStatusLine(count: Int): String
    fun subUpdatedAgo(mins: String): String
    val subRefreshNow: String
    val subRemove: String
    val subRemoved: String

    // ── TgTunnel — وبگردی کامل (v2.2) ──
    val ttTitle: String
    val ttSub: String
    val ttHint: String
    val ttChipExample: String
    val ttChipWiki: String
    val ttVideoTitle: String
    val ttVideoSub: String
    val ttVideo360: String
    val ttVideo480: String
    val ttVideoLoading: String
    val ttVideoFail: String
    val ttVideoNote: String
    val ttGo: String
    val ttPhaseHs: String
    val ttPhaseUp: String
    val ttPhaseEgress: String
    val ttPhaseDown: String
    val ttPhaseRender: String
    val ttSecured: String
    val ttFailed: String
    val ttOffline: String
    val ttStatTime: String
    val ttStatSize: String
    val ttStatFrames: String
    val ttNote: String

    // ── اینترنت رایگان (v2.9.9) — شبکه‌ها + دکمهٔ پاور ──
    val freeTitle: String
    val freeSub: String
    // v3.1 — دکمهٔ طلایی صفحهٔ اصلی: «پروتکل های رایگان»
    val freeProtoTitle: String
    // v2.20 — نشان «آزمایشی» روی کارت بخش رایگان
    val freeBeta: String
    // v2.20 — زیرتب‌های تنظیمات (زبان و تم بیرون از تب‌ها هستند)
    val setTabConn: String
    val setTabNet: String
    val setTabTools: String
    val setTabAbout: String
    val freeBrand: String
    val freeNav: String
    val freeReady: String
    val freeConnecting: String
    val freeConnected: String
    val freeDisconnecting: String
    val freeErrFetch: String
    val freeErrNone: String
    // ── v2.24: متن‌های مرحله‌به‌مرحلهٔ واقعی اتصال رایگان + پینگ زندهٔ خانه‌ها ──
    val freeStepPool: String
    fun freeStepWave(n: String): String
    val freeStepEngine: String
    val freePingEngine: String
    val freePingAlive: String
    // ── v2.34: بخش‌بندی گرید شبکه‌ها ──
    val freeSecMain: String
    val freeSecProto: String
    val freeStatTime: String
    val freeStatUp: String
    val freeStatDown: String

    // ── v2.17: سرعت زنده + پروفایل‌ها + تایمر + بررسی IP + پشتیبان ──
    val liveSpeed: String
    val profileNormal: String
    val profileGaming: String
    val profileStreaming: String
    val profileDownload: String
    val profileApplied: String
    // v2.25 — توضیح واقعی هر حالت + پیام بخش خاموش‌شده از پنل
    val modeHintNormal: String
    val modeHintGaming: String
    val modeHintStreaming: String
    val modeHintDownload: String
    val freeDisabled: String
    val timerTitle: String
    val timerCut: String
    val timerOff: String
    fun timerMin(m: String): String
    val timerAt: String
    val timerAtHint: String
    val ipCheckRow: String
    val ipCheckRowSub: String
    val ipCheckTitle: String
    val ipCheckSub: String
    val ipTunnel: String
    val ipReal: String
    val ipVerdictOk: String
    val ipVerdictLeak: String
    val ipVerdictForced: String
    val ipErr: String
    val dnsRow: String
    val dnsOk: String
    val dnsFail: String
    val retest: String
    val testing: String
    val backupTitle: String
    val backupSub: String
    val backupExport: String
    val backupImport: String
    val backupOk: String
    val backupRestored: String
    val backupFailed: String
}

object EnStrings : Strings {
    override val home = "Home"
    override val servers = "Servers"
    override val account = "Account"
    override val settings = "Settings"
    override val notConnected = "Not connected"
    override val connecting = "Connecting…"
    override val connected = "Connected"
    override val tapProtect = "Tap to protect your connection"
    override val download = "Download"
    override val upload = "Upload"
    override val tabAll = "All"
    override val tabFree = "Free"
    override val tabPremium = "Premium"
    override val verified = "Verified"
    override val trafficOk = "Real traffic verified"
    override val whatsNewTitle = "What's new in this version"
    override val whatsNewOk = "Great, let's start"
    override val sessionLabel = "Session"
    override val setPass = "App lock password"
    override val passPlaceholder = "New lock password (4+ digits)"
    override val passSaved = "Password saved"
    override val deleteAcc = "Wipe app data"
    override val deleteAccAsk = "Wipe app data?"
    override val deleteAccWarn = "All Mianboor data on this phone is wiped (servers, settings, token). Your plan on the server is not touched. This cannot be undone."
    override val deleteAccYes = "Yes, wipe"
    override val deleteAccDone = "App data wiped from this device"
    override val svCurrent = "Current server"
    override val allServices = "Show all services"
    override val moreOptions = "More options"
    override val lessOptions = "Show less"
    override val vipData = "VIP data (gift)"
    override val usersOnline = "Connected users"
    override val credit = "Credit"
    override val days = "days"
    override val autoReconnect = "Auto reconnect"
    override val autoReconnectSub = "Rejoin after Wi-Fi / data changes"
    override val cancel = "Cancel"
    override val inboxRowSub = "Announcements & news"
    override val selectLocation = "Select Location"
    override val search = "Search countries…"
    override val smart = "Smart Connect"
    override val smartSub = "Fastest server for you"
    override val locations = "Locations"
    override val noMatch = "No servers match."
    override val livePing = "Live ping"
    override val syncErrorTitle = "Last sync to server failed"
    override val inbox = "Inbox"
    override val inboxEmpty = "No notices yet — you're all caught up"
    override val markAllRead = "Mark all read"
    override val popupOk = "Got it"
    override val best = "BEST"
    override val premiumLockSub = "Premium server · tap to unlock"
    override val planFree = "Free Plan"
    override val planFreeSub = "5 GB every month · standard servers"
    override val planPremium = "Premium"
    override val planPremiumSub = "Unlimited data · every server unlocked"
    override fun quotaOf(u: String, total: String) = "$u of $total"
    override val dataUsage = "Data usage"
    override val resetsOn = "Monthly reset · free tier renews every 30 days"
    override val trialUsedTitle = "Free quota used on this device"
    override val trialUsedSub =
        "The 5 GB free tier is locked to this device — reinstalling the app won't reset it."
    override val unlimited = "Unlimited"
    override val validUntil = "Valid until"
    override val killSwitch = "Kill Switch"
    override val killSwitchSub = "Reconnects automatically if the VPN drops"
    override val autoConnect = "Auto Connect"
    override val autoConnectSub = "When the phone boots"
    override val split = "Split Tunneling"
    override val splitSubOff = "Choose apps that use VPN"
    override fun splitSubOn(n: Int, mode: String) = "$n apps · $mode"
    override val modeExcl = "excluded"
    override val modeIncl = "VPN-only"
    override val support = "Support"
    override val supportSub = "Telegram · @member9"
    override val renewRow = "Renew Subscription"
    override val renewWhat = "What is “Renew Subscription”?"
    override val renewExplain =
        "When your plan runs out, buy the same plan (or a different one) and the new period is added " +
        "to your account — same device, same settings, no interruption. Your premium servers and " +
        "unlimited data simply keep working."
    override val deviceId = "Device ID"
    override val deviceIdSub = "Binds your free tier & subscription to this phone"
    override val copied = "Copied!"
    override val upgrade = "Go Premium"
    override val renewBtn = "Renew / Extend plan"
    override val trialOverUpsell = "Free quota is finished on this device — pick a plan to continue."
    override val plansTitle = "Go Premium"
    override val currentPlan = "Current plan"
    override val freeFeat = "5 GB / month · standard servers"
    override val premFeat = "Unlimited data · all servers incl. premium"
    override val pickPlan = "Choose your plan"
    override val m1 = "1 month"
    override val m3 = "3 months"
    override val m6 = "6 months"
    override val price1 = "200,000 T"
    override val price3 = "400,000 T"
    override val price6 = "700,000 T"
    override val sub1 = "200,000 T per month"
    override val sub3 = "≈ 133,000 T per month"
    override val sub6 = "≈ 117,000 T per month"
    override val popular = "Popular"
    override val bestValue = "Best value"
    override val continuePay = "Continue to payment"
    override val payTitle = "Payment method"
    override val payGateway = "Card to card"
    override val payGatewaySub = "Transfer to the card, then send the receipt"
    override val viaTelegram = "Telegram · @member9"
    override val viaTelegramSub = "Pay via admin, activation by admin"
    override val payCardLabel = "Card number"
    override val payHolderLabel = "Card holder"
    override val payAmountLabel = "Amount"
    override val payCardHint =
        "Transfer the exact amount, put your order ID in the description, then send the receipt on Telegram."
    override val payCopiedCard = "Card number copied"
    override val payOrderId = "Order ID"
    override val processing = "Connecting to the gateway…"
    override val paySuccess = "Payment successful"
    override val orderPlaced = "Order placed — waiting for admin approval"
    override val orderPlacedSub =
        "The admin sees your order instantly and activates your plan. Follow up: @member9"
    override val openTelegram = "Open Telegram"
    override val done = "Done"
    override val orderApprovedToast = "Premium activated 🎉"
    override val orderRejectedToast = "Order was rejected"
    override val orderPlacedToast = "Order sent to admin"
    override val splitTitle = "Split Tunneling"
    override val splitSearch = "Search apps…"
    override val splitModeExcl = "Exclude from VPN"
    override val splitModeIncl = "Only these apps use VPN"
    override val splitExclHint =
        "Excluded apps bypass the VPN and use your real network."
    override val splitInclHint =
        "Only selected apps go through the VPN — everything else uses your real network."
    override fun exclCount(n: Int) = "$n apps excluded from VPN"
    override fun inclCount(n: Int) = "$n apps routed through VPN"
    override val exclCount0 = "No apps excluded — everything goes through VPN"
    override val inclCount0 = "Nothing selected — everything goes through VPN"
    override val resetSplit = "Clear selection"
    override val splitApplyHint = "Changes apply the next time you connect."
    override val theme = "Theme"
    override val themeSub = "Soft palettes · applies instantly"
    override val reinstallSim = "Simulate reinstall"
    override val reinstallSimSub =
        "Anti-fraud demo: resets the app like a fresh install — the free tier stays consumed on this device."
    override val reinstallDoneToast = "App reset — but your device keeps its free-tier state!"
    override val language = "Language"
    override val livePingSet = "Live ping refresh"
    override val livePingSetDesc = "Re-measure server pings every 3 seconds"
    override val blockQuic = "Faster browsing (block QUIC)"
    override val blockQuicSub = "Forces browsers onto fast HTTP/2-over-TCP inside the tunnel. Recommended ON."
    override val about = "About"
    override fun aboutLine(v: String) = "Mianboor VPN · v$v"
    override val noKey = "No key, no sign-up — install & connect."
    override val noServers = "No servers available yet — the admin hasn't published any."
    override val syncRefresh = "Refresh"
    override val syncing = "Syncing…"
    override val syncNever = "Not synced yet"
    override fun syncOkAgo(mins: String) = "Synced $mins ago"
    override val syncFail = "Sync failed"
    override val syncRetry = "Tap ↻ to retry"
    override val connectingMsgs = listOf(
        "Establishing the secure tunnel…",
        "Encryption keys are being exchanged…",
        "Your connection is getting safer…",
        "Almost ready…",
    )
    override val scanningMsgs = listOf(
        "Checking secure routes…",
        "Finding your best shortcut…",
        "Preparing backup routes…",
        "Optimizing the network…",
    )
    override val errPermission = "VPN permission was not granted"
    override val errNoConfig = "No active configs available"
    override val errSetup = "Enter the Mianboor server settings first"
    override val errServer = "Mianboor server not found — check the address"
    override val errNetwork = "Can't reach the server — check your internet"
    override val errGeneric = "Connection failed; try again"
    override val setupTitle = "First-time setup"
    override val setupDesc = "Enter the Mianboor server address and client token once."
    override val saveBtn = "Save"
    override val savedToast = "Saved"
    override val yourIp = "Your IP"
    override fun connectFlash(from: String, to: String) = "Connected from $from to $to"
    override val usageDetails = "Usage details"
    override val usageThisMonth = "This month"
    override val usageByApp = "By app"
    override val usageAppSub = "Apps that used the VPN tunnel"
    override val usageByServer = "By server"
    override val usageSrvSub = "Data routed through each server"
    override val updateTitle = "New version available"
    override fun updateSub(v: String) = "Mianboor v$v is out — updated servers & fixes."
    override val updateBtn = "Update now"
    override val updateLater = "Later"
    override fun pendingOrders(n: Int) = "You have $n pending orders"
    override val serverOldWarn =
        "Server runs an old version — publishing configs & orders won't reach it. Redeploy the project on Vercel."

    override val invite = "Invite Friends"
    override val inviteSub = "Give 3 days, get 3 days"
    override val giftNote = "Gift days turn into premium time on your account."
    override val yourCode = "Your referral code"
    override val copyBtn = "Copy"
    override val copyLink = "Copy invite link"
    override val friendsJoined = "Friends joined"
    override val giftDaysLabel = "Gift days"
    override fun claimGift(days: Int) = "Claim $days gift days"
    override val noGiftYet = "No gift days yet — invite a friend!"
    override val friendJoined = "joined with your code"
    override val friendBought = "went Premium"
    override fun daysShort(days: Int) = "+$days days"
    override val inviteHow = "How it works"
    override val invStep1 = "Share your code with friends"
    override val invStep2 = "They install Mianboor and enter your code"
    override val invStep3 = "You both get 3 days — 7 more if they go Premium"
    override val enterCodeTitle = "Have a friend's code?"
    override val enterCodeSub = "Enter their referral code — you both get 3 gift days"
    override val applyCode = "Apply"
    override val refOk = "Code applied — 3 gift days for each of you! 🎁"
    override val refAlready = "You already joined with a code"
    override val refBad = "Code not found"
    override val refSelf = "That's your own code!"
    override val refOffline = "Couldn't reach the server — check your internet"
    override fun claimedOk(days: Int) = "$days premium days added to your account 🎉"

    override val supportOnline = "Online Support"
    override val supportSubChat = "AI chat · 24/7"
    override val supportPremiumLock = "Online Support — Premium"
    override val supportPremiumLockSub = "Go premium to chat with support"
    override val chatWith = "Support Chat"
    override val aiOnline = "AI assistant · online"
    override val chatWelcome = "Hi 👋 I'm the Mianboor assistant. Ask me anything — connection, plans, or your account."
    override val chatPlaceholder = "Write a message…"
    override val quick1 = "How do I connect?"
    override val quick2 = "Speed is slow"
    override val quick3 = "How to go premium?"
    override val quick4 = "When is my order approved?"
    override val aiFailed = "Couldn't reach the assistant — try again."
    override val chatHuman = "For a human: @member9 on Telegram"

    override val tabUpdate = "Update"
    override val updCurVer = "Announced version"
    override val updCurSub = "Apps compare their build against this on every sync — a higher code shows the update banner."
    override val updPubTitle = "Announce a new version"
    override val updVerLabel = "Version name — e.g. 1.7.0"
    override val updCodeLabel = "versionCode — a number greater than the previous one"
    override val updUrlLabel = "APK URL (GitHub Releases)"
    override val updPublish = "Publish update announce"
    override val updOk = "Announced — users get the update banner 🚀"
    override val updFail = "Publish failed — check the server key"
    override val updNoKey = "Set the server key in the Server tab first"
    override val nTypeLabel = "Type"
    override val nAudience = "Audience"
    override val nDelivery = "Delivery"
    override val nSend = "Send to users"
    override val kInfo = "Info"
    override val kGift = "Gift"
    override val kWarn = "Warning"
    override val kUpdate = "Update"
    override val aAll = "Everyone"
    override val aFree = "Free users"
    override val aPremium = "Premium users"
    override val dInbox = "Inbox"
    override val dPopup = "Popup"
    override val dPush = "Push"

    // ── v2 ──
    override val connSection = "Connection protection"
    override val failover = "Auto failover"
    override val failoverSub = "Switch to the best server if the current one dies"
    override val autoReconn = "Auto reconnect"
    override val autoReconnSub = "Rejoin after Wi-Fi / data changes"
    override val stealth = "Anti-censorship mode"
    override val stealthSub = "Strict mode fragments TLS to beat heavy filtering"
    override val stealthNormal = "Normal"
    override val stealthStrict = "Strict"
    override val stealthBadge = "Stealth"
    override val blockedTitle = "Blocked by Kill Switch"
    override val blockedSub = "Internet is cut to protect your IP — tap to reconnect"
    override val dns = "DNS"
    override val dnsSub = "Encrypted DNS inside the tunnel"
    override val dnsAuto = "Auto"
    override val dnsCf = "Cloudflare DoH"
    override val dnsGoogle = "Google DoH"
    override val dnsCustom = "Custom IP"
    override val dnsCustomHint = "e.g. 178.22.122.100"
    override val speedTest = "Speed test"
    override val speedResultSub = "Measured over the live tunnel"
    override val speedPing = "Latency"
    override val speedDown = "Download"
    override val speedUp = "Upload"
    override val speedTesting = "Testing…"
    override val speedDone = "Done"
    override val speedFail = "Test failed — connect first, then try again"
    override val speedNeedConn = "Connect first — the test runs inside the tunnel"
    override val importTitle = "Import config"
    override val importLinkTab = "Share link"
    override val importSubTab = "Subscription"
    override val importLinkHint = "vless:// · vmess:// · trojan:// · ss://"
    override val importSubHint = "https://your-subscription-url"
    override val importName = "Name (optional)"
    override val importDefaultName = "Custom server"
    override val importAdd = "Add server"
    override val importInvalid = "Link looks invalid — check and try again"
    override val importFetch = "Fetch servers"
    override val importFetching = "Fetching…"
    override val importAdded = "Server added to your list"
    override val importSubOk = "Servers imported from subscription"
    override val importSubFail = "Couldn't fetch the subscription URL"
    override val qrScan = "Scan QR code"
    override val qrPrompt = "Point the camera at the config QR code"
    override val qrNote = "Camera permission is asked only for scanning — nothing is recorded"
    override val wallet = "Wallet"
    override val walletSub = "Balance, gift codes & payments"
    override val walletBalance = "Balance"
    override val toman = "T"
    override val walletTopupNote = "Top up with gift codes from support, or ask the team to charge your wallet."
    override val walletRedeem = "Redeem gift code"
    override val walletRedeemPh = "e.g. MB-XXXXXX"
    override val walletRedeemBtn = "Redeem"
    override val walletTxs = "Transactions"
    override val txTopup = "Wallet top-up"
    override val txPay = "Plan purchase"
    override val walletRedeemOk = " added to your wallet 🎉"
    override val walletRedeemBad = "Invalid or already-used code"
    override val walletPayOk = "Paid from wallet — premium activated 🎉"
    override val walletPayLow = "Not enough balance — redeem a gift code first"
    override val walletOff = "Couldn't reach the wallet — check your connection"
    override val promoPh = "Promo code"
    override val promoApply = "Apply"
    override val promoBad = "Invalid promo code"
    override val payWallet = "Pay with wallet · "
    override val walletPayNote = "Instant activation from your balance"
    override val walletOpenRow = "Open wallet →"
    override val quotaWarnCta = "Get a plan"
    override val expiryWarnCta = "Renew now"
    override val usageChart = "Last 14 days"
    override val usageChartSub = "Daily tunnel usage (GB)"
    override val chartToday = "Today"
    override val privacyRow = "Privacy & No-logs"
    override val privacyRowSub = "Exactly what Mianboor stores — and what it never touches"
    override val privacyTitle = "Privacy & No-logs"
    override val p1t = "What we store"
    override val p1b = "Only the anonymous device ID the app generates itself, your plan state (free/VIP) and aggregate data usage. No name, no email, no phone number — there is no account to begin with."
    override val p2t = "What we never store"
    override val p2b = "No browsing history, no DNS queries, no requested URLs, no traffic content, no destination IPs and no connection timestamps. Data that is never collected cannot be sold or leaked."
    override val p3t = "How your traffic is protected"
    override val p3b = "Traffic is encrypted end-to-end (VLESS · Reality · TLS · WireGuard) and DNS is resolved inside the tunnel. If the tunnel ever drops, Kill Switch blocks all traffic so your real IP never leaks."
    override val p4t = "What runs on your phone only"
    override val p4b = "The free-protocol pool and Telegram proxies are fetched from public sources and applied locally on your device; Guardian blocklists are enforced inside the app itself. Split tunneling and your DNS choice stay fully in your hands."
    override val p5t = "Your data, your control"
    override val p5b = "Everything Mianboor keeps on this device — servers, settings, tokens, usage history — can be wiped in one tap from Settings → Delete data. Because there is no account, nothing is stored anywhere else that would need deleting. We never sell, share or broker data — there is nothing to sell."
    override val p6t = "Transparency & contact"
    override val p6b = "This policy describes exactly how the app behaves today; if it ever changes, this screen is updated before the new version ships. Questions, reports or data requests — official Telegram channel: @Mianboor."
    override val codesTab = "Codes"
    override val codesGift = "Gift codes"
    override val codesPromo = "Promo codes"
    override val codesAmount = "Amount (T)"
    override val codesPercent = "Percent %"
    override val codesCreate = "Create"
    override val codesDelete = "Delete"
    override val codesUsed = "used"
    override val codesCreated = "Code created: "

    override fun quotaWarn(pct: Int) = "$pct% of your free quota is used — grab a plan before it runs out"
    override fun expiryWarn(days: Int) = "Your plan ends in $days days — renew to stay protected"
    override fun failoverToast(server: String) = "Server dropped — switched to $server"
    override fun promoOk(pct: Int) = "$pct% off applied 🎉"

    // ── v2.1 ──
    override val stealthNote =
        "Splits the TLS handshake so DPI cannot read the SNI — real effect on TLS/Reality servers."
    override val dnsAppliedToast = "New DNS applied — the tunnel restarts in a moment"
    override val tgProxy = "Telegram Proxy"
    override val tgFastest = "Fastest"
    override val tgLoading = "Finding the fastest proxy…"
    override val tgInAppToast =
        "Connecting inside the app — nothing is added to your Telegram"
    override val tgNote =
        "The Telegram proxy is always free and connects inside Mianboor — it is never saved into your Telegram app, and it never expires with any plan. Only Telegram goes through this tunnel; for full browsing and everything else, use the Free Internet protocols or the Configs section."

    // ── v2.7 ──
    override val tgEmpty =
        "No proxy is available right now. Ask support to add one — it will appear here instantly."
    override val guardian = "Guardian"
    override val guardianSub = "Guardian blocks unwanted content like ads and harmful material"
    override val guardianCount = { n: Int -> "$n categories blocked" }
    override val guardianCta = "Tap a category to block or allow it"
    override val gBlocked = "Blocked"
    override val gAllowed = "Allowed"
    override val gAds = "Ads"
    override val gTrackers = "Trackers"
    override val gAdult = "Adult content"
    override val gYt = "YouTube ads"
    override val gGambling = "Gambling"
    override val gGov = "Government sites"
    override val gPay = "Payment gateways"
    override val gSocial = "Social networks"
    override val gCrypto = "Crypto"
    override val gFake = "Fake news"
    override val advEngine = "Advanced engine"
    override val proxyMode = "Proxy mode"
    override val proxyModeSub = "Route apps through the local proxy instead of the VPN tun"
    override val mux = "Multiplexer"
    override val muxSub = "Bundle many streams over one connection"
    override val tether = "Connection sharing"
    override val tetherSub = "Share the VPN with hotspot devices"
    override val tetherTitle = "Share connection point (VPN hotspot)"
    override val tetherOn = "Enable connection sharing"
    override val tetherDesc =
        "Devices on your hotspot use the VPN through the local proxy — set their proxy to the host and port below."
    override val tetherHost = "Host"
    override val tetherPort = "Port"
    override val tetherOnToast = "Hotspot sharing is live — devices behind your hotspot now use the VPN"
    override val socksPortRow = "SOCKS5 & HTTP port"
    override val batteryOff = "Disable battery optimization"
    override val batteryOffSub = "Keeps the tunnel alive under aggressive power saving"
    override val batteryOffDone = "Optimization disabled"
    override val batteryOffIdle = "Optimization is on"
    override val serverListSec = "Server list"
    override val groupCountry = "Group servers by country"
    override val groupCountrySub = "Collapse the list into country sections"
    override val sortTip = "Sort"
    override val sortPing = "By lowest ping"
    override val sortAz = "A-Z"
    override val versionRow = "Version"
    override val verUpToDate = "Perfect! Mianboor is up to date"
    override val verReady = "You are ready for a fast and stable connection!"
    override val verChecking = "Checking for a new version…"
    override val verNewAvailable = { v: String -> "New version v$v is ready" }
    override val verNewSub = "Download & install happen fully inside the app"
    override val verDownloadBtn = "Download update"
    override val verDownloading = { p: Int -> if (p in 0..100) "Downloading… $p%" else "Downloading…" }
    override val verReadyInstall = "Download complete — tap to install"
    override val verInstallBtn = "Install now"
    override val verPermNeeded = "Allow installing once — then updates happen fully inside the app"
    override val verCheckFail = "Could not check for updates — try again"
    override val verStaleRe = "The downloaded file was outdated — downloading the new version again…"
    override val verInAppNote = "Checking, downloading and installing updates all happen inside Mianboor — no browser, no GitHub."
    override val favSection = "Added"
    override val blockIr = "Iran sites go direct"
    override val blockIrSub = "Iranian domains and IPs stay out of the tunnel — faster and quota-free"
    override val applyNextConn = "Applied on the next connection"
    // ── v2.9.7 ──
    override val fragment = "TLS fragmentation (fragment)"
    override val fragmentSub = "Splits the TLS hello into small pieces to slip through heavy DPI filtering"
    override val bioLock = "App lock (fingerprint)"
    override val bioLockSub = "Ask for fingerprint or the lock password when opening the app"
    override val bioPromptTitle = "Unlock Mianboor"
    override val bioPromptSub = "Verify it’s you"
    override val bioNeedPass = "No fingerprint on this phone — set the lock password first"
    override val bioWrongPass = "Wrong password"
    override val passClear = "Remove password"
    override val unlockBtn = "Unlock"
    override val usePassBtn = "Use password"
    override val subAuto = "Auto-update subscription"
    override val subAutoSub = "Subscription servers refresh every 6 hours while the app is open"
    override fun subStatusLine(count: Int) = "Subscription active · $count servers"
    override fun subUpdatedAgo(mins: String) = "Updated $mins min ago"
    override val subRefreshNow = "Update now"
    override val subRemove = "Remove subscription"
    override val subRemoved = "Subscription removed"

    // ── TgTunnel — Full browsing (v2.2) ──
    override val ttTitle = "Full browsing"
    override val ttSub = "The destination page loads through Mianboor's own encrypted bridge — no VPS, no browser."
    override val ttHint = "https://example.com"
    override val ttChipExample = "example.com"
    override val ttChipWiki = "Wikipedia"
    override val ttVideoTitle = "Demo clip"
    override val ttVideoSub = "Streamed through the same encrypted frames"
    override val ttVideo360 = "360p"
    override val ttVideo480 = "480p"
    override val ttVideoLoading = "Loading video…"
    override val ttVideoFail = "Video playback failed"
    override val ttVideoNote = "Video is fetched frame-by-frame through the tunnel — slower than direct playback."
    override val ttGo = "GO"
    override val ttPhaseHs = "Handshake"
    override val ttPhaseUp = "Sending request"
    override val ttPhaseEgress = "Bridge egress"
    override val ttPhaseDown = "Receiving"
    override val ttPhaseRender = "Rendering"
    override val ttSecured = "Page secured through the tunnel"
    override val ttFailed = "Load failed"
    override val ttOffline = "Content is unreachable — the bridge or destination is down."
    override val ttStatTime = "Time"
    override val ttStatSize = "Size"
    override val ttStatFrames = "Frames"
    override val ttNote = "Only what you open goes through this bridge; the rest of the internet is untouched."

    // ── free internet (v2.9.9) ──
    override val freeTitle = "Free Internet"
    override val freeSub = "No personal server — pick a protocol, hit power"
    override val freeProtoTitle = "Free Protocols"
    // v2.20
    override val freeBeta = "BETA"
    override val setTabConn = "Connection"
    override val setTabNet = "Network & speed"
    override val setTabTools = "Tools"
    override val setTabAbout = "About"
    override val freeBrand = "Mianboor Free"
    override val freeNav = "Free"
    override val freeReady = "Pick a protocol, then hit the power button"
    override val freeConnecting = "Connecting…"
    override val freeConnected = "Connected"
    override val freeDisconnecting = "Disconnecting…"
    override val freeErrFetch =
        "Couldn't fetch configs — either the internet is off or the sources are unreachable right now."
    override val freeErrNone = "No alive node found right now — try again later."
    override val freeStepPool = "Refreshing the server pool…"
    override fun freeStepWave(n: String) = "Real-testing configs — wave $n…"
    override val freeStepEngine = "Starting the real engine…"
    override val freePingEngine = "engine"
    override val freePingAlive = "alive"
    override val freeSecMain = "Main app networks"
    override val freeSecProto = "Anti-censorship protocols"
    override val freeStatTime = "Time"
    override val freeStatUp = "Upload"
    override val freeStatDown = "Download"

    // ── v2.17 ──
    override val liveSpeed = "Live speed"
    override val profileNormal = "Normal"
    override val profileGaming = "Gaming"
    override val profileStreaming = "Streaming"
    override val profileDownload = "Download"
    override val profileApplied = "Mode applied — connection restarts"
    // v2.25 — توضیح واقعی هر حالت (همان تنظیماتی که واقعاً به هسته می‌رود)
    override val modeHintNormal = "Default core settings — the usual balance of speed and stability"
    override val modeHintGaming = "Fragment & mux off — lowest latency for online games; auto-picks the lowest real ping"
    override val modeHintStreaming = "Fragment on to slip past filtering — smooth video without stalls"
    override val modeHintDownload = "Multi-connection mux on — higher throughput on big downloads"
    override val freeDisabled = "This section is disabled right now"
    override val timerTitle = "Connection timer"
    override val timerCut = "Auto-disconnect after"
    override val timerOff = "Off"
    override fun timerMin(m: String) = "$m min"
    override val timerAt = "Auto-connect daily at (HH:MM) — empty = off"
    override val timerAtHint = "23:30"
    override val ipCheckRow = "IP & leak check"
    override val ipCheckRowSub = "Is your traffic really inside the tunnel?"
    override val ipCheckTitle = "IP & leak check"
    override val ipCheckSub =
        "Two real requests: one through the tunnel, one bound to your underlying network — the comparison is the verdict."
    override val ipTunnel = "Tunnel IP (what the world sees while VPN is on)"
    override val ipReal = "Real ISP IP (bypassing the tunnel)"
    override val ipVerdictOk = "VPN is really on — all traffic goes through the tunnel"
    override val ipVerdictLeak = "Warning — this request did NOT go through the tunnel!"
    override val ipVerdictForced = "The direct path didn't open — the tunnel captures all traffic (no leak)"
    override val ipErr = "The test failed — check the internet connection"
    override val dnsRow = "Encrypted DNS (DoH) through the tunnel"
    override val dnsOk = "DNS answers from inside the tunnel"
    override val dnsFail = "DNS through the tunnel didn't answer"
    override val retest = "Test again"
    override val testing = "Testing…"
    override val backupTitle = "Backup & restore"
    override val backupSub =
        "Your settings, servers and token in one JSON file — restore after a reinstall with one tap. Usage stats and the device ID stay on this phone."
    override val backupExport = "Export"
    override val backupImport = "Restore"
    override val backupOk = "Backup file saved"
    override val backupRestored = "Restored — the app restarts to apply everything"
    override val backupFailed = "Backup failed — check the file and try again"
}

object FaStrings : Strings {
    override val home = "خانه"
    override val servers = "سرورها"
    override val account = "حساب"
    override val settings = "تنظیمات"
    override val notConnected = "وصل نیستی"
    override val connecting = "در حال اتصال…"
    override val connected = "متصل"
    override val tapProtect = "برای امن شدن اتصالت لمس کن"
    override val download = "دانلود"
    override val upload = "آپلود"
    override val tabAll = "همه"
    override val tabFree = "رایگان"
    override val tabPremium = "پرمیوم"
    override val verified = "تایید شده"
    override val trafficOk = "ترافیک واقعی تایید شد"
    override val whatsNewTitle = "تازه‌ها در این نسخه"
    override val whatsNewOk = "عالی، شروع کنیم"
    override val sessionLabel = "زمان نشست"
    override val setPass = "گذرواژهٔ قفل اپ"
    override val passPlaceholder = "گذرواژهٔ جدید قفل اپ (۴+ رقم)"
    override val passSaved = "گذرواژه ذخیره شد"
    override val deleteAcc = "پاک‌کردن اطلاعات اپ"
    override val deleteAccAsk = "اطلاعات اپ پاک بشه؟"
    override val deleteAccWarn = "همهٔ داده‌های میانبر روی این گوشی پاک می‌شه (سرورها، تنظیمات، توکن). پلن روی سرور دست‌نخورده می‌مونه. این کار برگشت‌پذیر نیست."
    override val deleteAccYes = "بله، پاک کن"
    override val deleteAccDone = "داده‌های اپ از این گوشی پاک شد"
    override val svCurrent = "سرور فعلی"
    override val allServices = "نمایش همه سرویس‌ها"
    override val moreOptions = "گزینه‌های بیشتر"
    override val lessOptions = "نمایش کمتر"
    override val vipData = "داده VIP (هدیه)"
    override val usersOnline = "کاربران متصل"
    override val credit = "اعتبار"
    override val days = "روز"
    override val autoReconnect = "اتصال مجدد خودکار"
    override val autoReconnectSub = "بعد از تغییر وای‌فای/دیتا دوباره وصل می‌شه"
    override val cancel = "بی‌خیال"
    override val inboxRowSub = "اطلاع‌رسانی‌ها و اخبار"
    override val selectLocation = "انتخاب سرور"
    override val search = "جستجوی کشور…"
    override val smart = "اتصال هوشمند"
    override val smartSub = "سریع‌ترین سرور برای تو"
    override val locations = "سرور"
    override val noMatch = "سروری پیدا نشد."
    override val livePing = "پینگ زنده"
    override val syncErrorTitle = "آخرین سنک با سرور ناموفق بود"
    override val inbox = "اعلان‌ها"
    override val inboxEmpty = "هنوز اعلانی نداری"
    override val markAllRead = "خواندن همه"
    override val popupOk = "متوجه شدم"
    override val best = "برترین"
    override val premiumLockSub = "سرور پرمیوم · برای باز شدن بزن"
    override val planFree = "پلن رایگان"
    override val planFreeSub = "۵ گیگ در ماه · سرورهای استاندارد"
    override val planPremium = "پرمیوم"
    override val planPremiumSub = "دیتای نامحدود · همه سرورها باز"
    override fun quotaOf(u: String, total: String) = "$u از $total"
    override val dataUsage = "مصرف دیتا"
    override val resetsOn = "ریست ماهانه · حجم رایگان هر ۳۰ روز شارژ می‌شه"
    override val trialUsedTitle = "حجم رایگان این دستگاه تمام شده"
    override val trialUsedSub =
        "۵ گیگ رایگان قفلِ همین دستگاهه — نصب مجدد اپ هم ریستش نمی‌کنه."
    override val unlimited = "نامحدود"
    override val validUntil = "معتبر تا"
    override val killSwitch = "کلید قطع اضطراری"
    override val killSwitchSub = "اگر VPN قطع شه، خودکار دوباره وصل می‌شه"
    override val autoConnect = "اتصال خودکار"
    override val autoConnectSub = "بعد از روشن شدن گوشی"
    override val split = "تونل‌گذاری انتخابی"
    override val splitSubOff = "انتخاب اپ‌هایی که از VPN استفاده می‌کنن"
    override fun splitSubOn(n: Int, mode: String) = "$n اپ · $mode"
    override val modeExcl = "مستثنی"
    override val modeIncl = "فقط از VPN"
    override val support = "پشتیبانی"
    override val supportSub = "تلگرام · @member9"
    override val renewRow = "تمدید اشتراک"
    override val renewWhat = "«تمدید اشتراک» یعنی چی؟"
    override val renewExplain =
        "وقتی پلنت داره تموم می‌شه، همون پلن یا یه پلن دیگه رو می‌خری و مدت جدید مستقیم به حسابت " +
        "اضافه می‌شه — همین دستگاه، همین تنظیمات، بدون قطع شدن سرویس. سرورهای پرمیوم و دیتای نامحدود " +
        "همون‌طوری به کارش ادامه می‌ده."
    override val deviceId = "شناسه دستگاه"
    override val deviceIdSub = "حجم رایگان و اشتراکت به همین گوشی قفله"
    override val copied = "کپی شد!"
    override val upgrade = "خرید پرمیوم"
    override val renewBtn = "تمدید / افزایش پلن"
    override val trialOverUpsell = "حجم رایگان این دستگاه تموم شده — برای ادامه یه پلن انتخاب کن."
    override val plansTitle = "ارتقا به پرمیوم"
    override val currentPlan = "پلن فعلی تو"
    override val freeFeat = "۵ گیگ در ماه · سرورهای استاندارد"
    override val premFeat = "دیتای نامحدود · همه سرورها حتی پرمیوم"
    override val pickPlan = "تعرفه‌ات رو انتخاب کن"
    override val m1 = "۱ ماهه"
    override val m3 = "۳ ماهه"
    override val m6 = "۶ ماهه"
    override val price1 = "۲۰۰ هزار تومان"
    override val price3 = "۴۰۰ هزار تومان"
    override val price6 = "۷۰۰ هزار تومان"
    override val sub1 = "ماهی ۲۰۰ هزار تومان"
    override val sub3 = "ماهی ≈ ۱۳۳ هزار تومان"
    override val sub6 = "ماهی ≈ ۱۱۷ هزار تومان"
    override val popular = "پیشنهاد ما"
    override val bestValue = "به‌صرفه‌ترین"
    override val continuePay = "ادامه و پرداخت"
    override val payTitle = "روش پرداخت"
    override val payGateway = "کارت به کارت"
    override val payGatewaySub = "به شماره کارت واریز کن و رسید رو بفرست"
    override val viaTelegram = "تلگرام · @member9"
    override val viaTelegramSub = "پرداخت نزد ادمین، فعال‌سازی دستی"
    override val payCardLabel = "شماره کارت"
    override val payHolderLabel = "به نام"
    override val payAmountLabel = "مبلغ"
    override val payCardHint =
        "مبلغ دقیق رو واریز کن، شماره سفارش رو در شرح پرداخت بنویس و رسیدش رو در تلگرام بفرست."
    override val payCopiedCard = "شماره کارت کپی شد"
    override val payOrderId = "شماره سفارش"
    override val processing = "در حال اتصال به درگاه…"
    override val paySuccess = "پرداخت موفق"
    override val orderPlaced = "سفارش ثبت شد — منتظر تأیید ادمین"
    override val orderPlacedSub =
        "ادمین سفارشت رو همون لحظه می‌بینه و پلنت رو فعال می‌کنه. پیگیری: @member9"
    override val openTelegram = "باز کردن تلگرام"
    override val done = "باشه"
    override val orderApprovedToast = "پرمیوم فعال شد 🎉"
    override val orderRejectedToast = "سفارش رد شد"
    override val orderPlacedToast = "سفارش برای ادمین ارسال شد"
    override val splitTitle = "تونل‌گذاری انتخابی"
    override val splitSearch = "جستجوی اپ…"
    override val splitModeExcl = "مستثنی کردن از VPN"
    override val splitModeIncl = "فقط این اپ‌ها از VPN استفاده کنن"
    override val splitExclHint =
        "اپ‌های انتخابی از VPN خارج می‌شن و با اینترنت واقعی تو کار می‌کنن."
    override val splitInclHint =
        "فقط اپ‌های انتخابی از VPN رد می‌شن — بقیه با اینترنت واقعی تو کار می‌کنن."
    override fun exclCount(n: Int) = "$n اپ از VPN مستثنی شده"
    override fun inclCount(n: Int) = "$n اپ از داخل VPN رد می‌شه"
    override val exclCount0 = "هیچ اپی مستثنی نیست — همه از VPN رد می‌شن"
    override val inclCount0 = "چیزی انتخاب نشده — همه از VPN رد می‌شن"
    override val resetSplit = "پاک کردن انتخاب‌ها"
    override val splitApplyHint = "تغییرات دفعه بعد که وصل می‌شی اعمال می‌شه."
    override val theme = "تم"
    override val themeSub = "پالت‌های ملایم · لحظه‌ای اعمال می‌شه"
    override val reinstallSim = "شبیه‌سازی نصب مجدد"
    override val reinstallSimSub =
        "دموی ضدچیت: اپ رو مثل نصب تازه ریست می‌کنه — ولی دوره رایگان روی همین دستگاه مصرف‌شده می‌مونه."
    override val reinstallDoneToast = "اپ ریست شد — ولی وضعیت دوره رایگان دستگاه حفظ شد!"
    override val language = "زبان"
    override val livePingSet = "به‌روزرسانی زنده پینگ"
    override val livePingSetDesc = "اندازه‌گیری دوباره پینگ سرورها هر ۳ ثانیه"
    override val blockQuic = "مرور سریع‌تر (بستن QUIC)"
    override val blockQuicSub = "مرورگر را به HTTP/2 روی TCPِ تونل می‌برد — سرعت باز شدن سایت‌ها بالاتر می‌ره. پیشنهاد: روشن."
    override val about = "درباره اپ"
    override fun aboutLine(v: String) = "میانبر VPN · نسخه $v"
    override val noKey = "نه کلید می‌خواد نه ثبت‌نام؛ نصب کن و وصل شو."
    override val noServers = "هنوز سروری منتشر نشده — ادمین بعداً اضافه می‌کنه."
    override val syncRefresh = "به‌روزرسانی"
    override val syncing = "در حال همگام‌سازی…"
    override val syncNever = "هنوز همگام نشده"
    override fun syncOkAgo(mins: String) = "$mins دقیقه پیش همگام شد"
    override val syncFail = "همگام‌سازی ناموفق"
    override val syncRetry = "برای تلاش دوباره ↻ را بزن"
    override val connectingMsgs = listOf(
        "در حال برقراری تونل امن…",
        "کلیدهای رمزنگاری رد و بدل می‌شن…",
        "اتصالت داره ایمن می‌شه…",
        "تقریباً آماده‌ای…",
    )
    override val scanningMsgs = listOf(
        "در حال بررسی مسیرهای امن…",
        "داریم بهترین میان‌برها رو پیدا می‌کنیم…",
        "چند مسیر جایگزین آماده می‌شه…",
        "داریم شبکه رو بهینه می‌کنیم…",
    )
    override val errPermission = "اجازه اتصال VPN داده نشد"
    override val errNoConfig = "هیچ کانفیگ فعالی موجود نیست"
    override val errSetup = "اول تنظیمات سرور میانبر رو وارد کن"
    override val errServer = "سرور میانبر پیدا نشد؛ آدرس رو بررسی کن"
    override val errNetwork = "ارتباط با سرور ممکن نشد؛ اینترنتت رو بررسی کن"
    override val errGeneric = "اتصال برقرار نشد؛ یک بار دیگه امتحان کن"
    override val setupTitle = "راه‌اندازی اولیه"
    override val setupDesc = "آدرس سرور میانبر و توکن کلاینت رو یک بار وارد کن."
    override val saveBtn = "ذخیره"
    override val savedToast = "ذخیره شد"
    override val yourIp = "آی‌پی تو"
    override fun connectFlash(from: String, to: String) = "از $from به $to وصل شدی"
    override val usageDetails = "جزئیات مصرف"
    override val usageThisMonth = "این ماه"
    override val usageByApp = "به تفکیک اپ"
    override val usageAppSub = "اپ‌هایی که از تونل استفاده کردن"
    override val usageByServer = "به تفکیک سرور"
    override val usageSrvSub = "دیتای ردشده از هر سرور"
    override val updateTitle = "نسخهٔ جدید اومده!"
    override fun updateSub(v: String) = "میانبر نسخهٔ $v منتشر شده — سرورها و فیکس‌های تازه."
    override val updateBtn = "همین حالا آپدیت کن"
    override val updateLater = "بعداً"
    override fun pendingOrders(n: Int) = "$n سفارش در انتظار تأیید داری"
    override val serverOldWarn =
        "سرور نسخهٔ قدیمی است — انتشار کانفیگ و سفارش‌ها به سرور نمی‌رسد. لطفاً پروژه را روی Vercel دوباره Deploy کن."

    override val invite = "دعوت دوستان"
    override val inviteSub = "۳ روز بده، ۳ روز بگیر"
    override val giftNote = "روزهای هدیه به‌شکل زمان پرمیوم به حسابت اضافه می‌شن."
    override val yourCode = "کد معرف تو"
    override val copyBtn = "کپی"
    override val copyLink = "کپی لینک دعوت"
    override val friendsJoined = "دوست دعوت‌شده"
    override val giftDaysLabel = "روز هدیه"
    override fun claimGift(days: Int) = "دریافت $days روز هدیه"
    override val noGiftYet = "هنوز روز هدیه‌ای نداری — یه دوست رو دعوت کن!"
    override val friendJoined = "با کد تو اومد"
    override val friendBought = "پرمیوم خرید"
    override fun daysShort(days: Int) = "+$days روز"
    override val inviteHow = "چطور کار می‌کنه؟"
    override val invStep1 = "کدت رو با دوستات به اشتراک بذار"
    override val invStep2 = "اپ میانبر رو نصب می‌کنن و کدت رو وارد می‌کنن"
    override val invStep3 = "هر دو ۳ روز می‌گیرید — اگه پرمیوم بخره ۷ روز دیگه"
    override val enterCodeTitle = "کد دوستت رو داری؟"
    override val enterCodeSub = "کد معرفش رو وارد کن — هر دو ۳ روز هدیه می‌گیرید"
    override val applyCode = "ثبت"
    override val refOk = "کد ثبت شد — هر دو ۳ روز هدیه گرفتید! 🎁"
    override val refAlready = "شما قبلاً با یک کد ثبت شده‌اید"
    override val refBad = "چنین کدی پیدا نشد"
    override val refSelf = "این کد خودته!"
    override val refOffline = "ارتباط با سرور برقرار نشد — اینترنتت رو چک کن"
    override fun claimedOk(days: Int) = "$days روز پرمیوم به حسابت اضافه شد 🎉"

    override val supportOnline = "پشتیبانی آنلاین"
    override val supportSubChat = "چت با دستیار هوشمند"
    override val supportPremiumLock = "پشتیبانی آنلاین — پرمیوم"
    override val supportPremiumLockSub = "برای گفت‌وگو با پشتیبانی، پرمیوم شو"
    override val chatWith = "چت پشتیبانی"
    override val aiOnline = "دستیار هوشمند · آنلاین"
    override val chatWelcome = "سلام 👋 دستیار میانبرم. هر سوالی داری بپرس — اتصال، پلن‌ها یا حسابت."
    override val chatPlaceholder = "پیامت رو بنویس…"
    override val quick1 = "چطور وصل شم؟"
    override val quick2 = "سرعت کند شده"
    override val quick3 = "چطور پرمیوم بشم؟"
    override val quick4 = "سفارشم کی تأیید می‌شه؟"
    override val aiFailed = "ارتباط با دستیار برقرار نشد — دوباره تلاش کن."
    override val chatHuman = "پاسخ انسانی: @member9 در تلگرام"

    override val tabUpdate = "آپدیت"
    override val updCurVer = "نسخهٔ اعلام‌شده"
    override val updCurSub = "اپ‌ها موقع هر sync نسخهٔ خودشون رو با این مقایسه می‌کنن — اگر کد بزرگ‌تر باشد بنر آپدیت نمایش داده می‌شود."
    override val updPubTitle = "اعلام نسخهٔ جدید"
    override val updVerLabel = "نام نسخه — مثل 1.7.0"
    override val updCodeLabel = "versionCode — عددی بزرگ‌تر از قبلی"
    override val updUrlLabel = "لینک APK (گیتهاب ریلیز)"
    override val updPublish = "انتشار اعلام آپدیت"
    override val updOk = "اعلام شد — کاربران بنر آپدیت می‌بینند 🚀"
    override val updFail = "انتشار ناموفق بود — کلید سرور را چک کن"
    override val updNoKey = "اول در تب سرور، کلید سرور را ست کن"
    override val nTypeLabel = "نوع"
    override val nAudience = "مخاطب"
    override val nDelivery = "روش ارسال"
    override val nSend = "ارسال به کاربران"
    override val kInfo = "اطلاع"
    override val kGift = "هدیه"
    override val kWarn = "هشدار"
    override val kUpdate = "آپدیت"
    override val aAll = "همه"
    override val aFree = "کاربران رایگان"
    override val aPremium = "کاربران پرمیوم"
    override val dInbox = "صندوق"
    override val dPopup = "پاپ‌آپ"
    override val dPush = "نوتیف"

    // ── نسخهٔ ۲ ──
    override val connSection = "محافظت اتصال"
    override val failover = "تعویض خودکار سرور"
    override val failoverSub = "اگه سرور فعلی بمیره، خودکار به بهترین سرور می‌ره"
    override val autoReconn = "اتصال مجدد خودکار"
    override val autoReconnSub = "بعد از تغییر وای‌فای/دیتا دوباره وصل می‌شه"
    override val stealth = "حالت ضد-فیلترینگ"
    override val stealthSub = "حالت سخت‌گیر TLS رو تیکه‌تیکه می‌کنه تا از فیلترینگ سنگین رد شه"
    override val stealthNormal = "عادی"
    override val stealthStrict = "سخت‌گیر"
    override val stealthBadge = "استلث"
    override val blockedTitle = "کلید قطع اضطراری فعال شد"
    override val blockedSub = "اینترنت قطعه تا آی‌پی‌ت لو نره — برای بازگشت لمس کن"
    override val dns = "DNS"
    override val dnsSub = "DNS رمزنگاری‌شده داخل تونل"
    override val dnsAuto = "خودکار"
    override val dnsCf = "کلودفلر DoH"
    override val dnsGoogle = "گوگل DoH"
    override val dnsCustom = "IP دلخواه"
    override val dnsCustomHint = "مثلاً 178.22.122.100"
    override val speedTest = "اسپیدتست"
    override val speedResultSub = "اندازه‌گیری از داخل تونل زنده"
    override val speedPing = "تأخیر"
    override val speedDown = "دانلود"
    override val speedUp = "آپلود"
    override val speedTesting = "در حال تست…"
    override val speedDone = "تموم شد"
    override val speedFail = "تست نشد — اول وصل شو و دوباره امتحان کن"
    override val speedNeedConn = "اول وصل شو — تست از داخل تونل انجام می‌شه"
    override val importTitle = "ورود کانفیگ"
    override val importLinkTab = "لینک کانفیگ"
    override val importSubTab = "لینک اشتراک"
    override val importLinkHint = "vless:// · vmess:// · trojan:// · ss://"
    override val importSubHint = "https://آدرس-اشتراک-تو"
    override val importName = "نام (اختیاری)"
    override val importDefaultName = "سرور شخصی"
    override val importAdd = "افزودن سرور"
    override val importInvalid = "لینک معتبر به نظر نمی‌رسه — دوباره چک کن"
    override val importFetch = "دریافت سرورها"
    override val importFetching = "در حال دریافت…"
    override val importAdded = "سرور به لیستت اضافه شد"
    override val importSubOk = "سرورها از اشتراک وارد شدن"
    override val importSubFail = "دریافت لینک اشتراک نشد"
    override val qrScan = "اسکن کد QR"
    override val qrPrompt = "دوربین رو روی کد QR کانفیگ بگیر"
    override val qrNote = "مجوز دوربین فقط برای اسکن می‌خواد — هیچ چیزی ذخیره نمی‌شه"
    override val wallet = "کیف پول"
    override val walletSub = "موجودی، کد هدیه و پرداخت‌ها"
    override val walletBalance = "موجودی"
    override val toman = "تومان"
    override val walletTopupNote = "شارژ با کد هدیه از پشتیبانی، یا از تیم بخواه کیف پولت رو شارژ کنه."
    override val walletRedeem = "ردیم کد هدیه"
    override val walletRedeemPh = "مثلاً MB-XXXXXX"
    override val walletRedeemBtn = "ردیم کن"
    override val walletTxs = "تراکنش‌ها"
    override val txTopup = "شارژ کیف پول"
    override val txPay = "خرید پلن"
    override val walletRedeemOk = " تومان به کیف پولت اضافه شد 🎉"
    override val walletRedeemBad = "کد نامعتبره یا قبلاً استفاده شده"
    override val walletPayOk = "از کیف پول پرداخت شد — پرمیوم فعال شد 🎉"
    override val walletPayLow = "موجودی کافی نیست — اول کد هدیه ردیم کن"
    override val walletOff = "ارتباط با کیف پول برقرار نشد — اینترنتت رو چک کن"
    override val promoPh = "کد تخفیف"
    override val promoApply = "اعمال"
    override val promoBad = "کد تخفیف معتبر نیست"
    override val payWallet = "پرداخت با کیف پول · "
    override val walletPayNote = "فعال‌سازی آنی از موجودی کیف پول"
    override val walletOpenRow = "رفتن به کیف پول ←"
    override val quotaWarnCta = "خرید پلن"
    override val expiryWarnCta = "همین حالا تمدید"
    override val usageChart = "۱۴ روز اخیر"
    override val usageChartSub = "مصرف روزانهٔ تونل (گیگابایت)"
    override val chartToday = "امروز"
    override val privacyRow = "حریم خصوصی و بدون لاگ"
    override val privacyRowSub = "دقیقاً چه چیزی میانبر ذخیره می‌کند — و چه چیزی هرگز"
    override val privacyTitle = "حریم خصوصی و بدون لاگ"
    override val p1t = "چه چیزی ذخیره می‌کنیم"
    override val p1b = "فقط شناسهٔ گمنام دستگاه که خود اپ می‌سازد، وضعیت پلن (رایگان/VIP) و مجموع مصرف داده. نه اسم، نه ایمیل، نه شماره تلفن — اصلاً حساب کاربری‌ای وجود ندارد."
    override val p2t = "چه چیزی هرگز ذخیره نمی‌کنیم"
    override val p2b = "هیچ تاریخچهٔ مرور، هیچ کوئری DNS، هیچ آدرس درخواستی، هیچ محتوای ترافیک، هیچ IP مقصد و هیچ زمانِ اتصالی ثبت نمی‌شود. چیزی که جمع نشود را نمی‌شود فروخت یا لو داد."
    override val p3t = "ترافیک شما چطور محافظت می‌شود"
    override val p3b = "ترافیک سرتاسر رمز می‌شود (VLESS · Reality · TLS · WireGuard) و DNS از داخل تونل resolve می‌شود. اگر تونل قطع شود، Kill Switch همهٔ ترافیک را می‌بندد تا آی‌پی واقعی‌تان هرگز لو نرود."
    override val p4t = "چه چیزی فقط روی گوشی خودت اجرا می‌شود"
    override val p4b = "استخر پروتکل‌های رایگان و پروکسی‌های تلگرام از سورس‌های عمومی گرفته و لوکال روی دستگاه اعمال می‌شوند؛ مسدودسازی گاردین هم داخل خود اپ اجرا می‌شود. تونل‌گذاری انتخابی و DNS دلخواه کاملاً دست خودت است."
    override val p5t = "داده‌ی تو، اختیار تو"
    override val p5b = "همهٔ داده‌هایی که مین‌بور روی این دستگاه نگه داشته — سرورها، تنظیمات، توکن‌ها، تاریخچهٔ مصرف — با یک ضربه از «تنظیمات ← حذف داده» پاک می‌شود. چون حساب کاربری وجود ندارد، هیچ دادهٔ دیگری جایی ذخیره نشده که لازم باشد حذف شود. داده‌ای که وجود ندارد را نمی‌شود فروخت، به‌اشتراک گذاشت یا دست‌به‌دست کرد."
    override val p6t = "شفافیت و تماس"
    override val p6b = "این سند دقیقاً رفتار امروز اپ را توصیف می‌کند؛ اگر روزی تغییر کند، همین صفحه پیش از انتشار نسخهٔ جدید به‌روز می‌شود. سؤال، گزارش مشکل یا درخواست دربارهٔ داده‌ها — کانال رسمی تلگرام: @Mianboor."
    override val codesTab = "کدها"
    override val codesGift = "کد هدیه"
    override val codesPromo = "کد تخفیف"
    override val codesAmount = "مبلغ (تومان)"
    override val codesPercent = "درصد %"
    override val codesCreate = "ساخت کد"
    override val codesDelete = "حذف"
    override val codesUsed = "مصرف‌شده"
    override val codesCreated = "کد ساخته شد: "

    override fun quotaWarn(pct: Int) = "$pct٪ حجم رایگانت مصرف شده — قبل از تموم شدن یه پلن بگیر"
    override fun expiryWarn(days: Int) = "پلنت $days روز دیگه تموم می‌شه — برای تمدید بزن"
    override fun failoverToast(server: String) = "سرور قطع شد — منتقل شدی به $server"
    override fun promoOk(pct: Int) = "$pct٪ تخفیف اعمال شد 🎉"

    // ── نسخهٔ ۲٫۱ ──
    override val stealthNote =
        "با تکه‌تکه کردن دستور TLS، بازرسی و فیلترینگ SNI را دور می‌زند — روی سرورهای TLS/Reality اثر واقعی دارد."
    override val dnsAppliedToast = "DNS جدید اعمال شد — تونل یک لحظه ری‌استارت می‌شود"
    override val tgProxy = "پروکسی تلگرام"
    override val tgFastest = "سریع‌ترین"
    override val tgLoading = "در حال یافتن سریع‌ترین پروکسی…"
    override val tgInAppToast =
        "در حال اتصال داخل اپ — هیچ پروکسی‌ای به تلگرامت اضافه نمی‌شود"
    override val tgNote =
        "پروکسی تلگرام همیشه رایگان است — داخل خود میانبر وصل می‌شود، هرگز در تلگرام شما ذخیره نمی‌شود و با هیچ اشتراکی قطع نمی‌شود. فقط تلگرام از این تونل می‌گذرد؛ برای وب‌گردی کامل و بقیهٔ سرویس‌ها از پروتکل‌های بخش اینترنت رایگان یا کانفیگ‌ها استفاده کنید."

    // ── v2.7 ──
    override val tgEmpty = "فعلاً هیچ پروکسی‌ای در دسترس نیست. از پشتیبانی بخواه پروکسی اضافه کنه — همین‌جا فوراً ظاهر می‌شه."
    override val guardian = "گاردین"
    override val guardianSub = "گاردین موانع ناخواسته مانند تبلیغات و محتوای مضر را مسدود خواهد کرد"
    override val guardianCount = { n: Int -> "$n دسته مسدود است" }
    override val guardianCta = "برای مسدود یا آزادکردن، روی هر دسته بزن"
    override val gBlocked = "مسدود است"
    override val gAllowed = "مجاز است"
    override val gAds = "تبلیغات"
    override val gTrackers = "ترکرها و ردیاب‌ها"
    override val gAdult = "محتوای بزرگسال"
    override val gYt = "تبلیغات یوتیوب"
    override val gGambling = "شرط‌بندی و قمار"
    override val gGov = "سایت‌های دولتی"
    override val gPay = "درگاه‌های پرداخت"
    override val gSocial = "شبکه‌های اجتماعی"
    override val gCrypto = "کریپتو"
    override val gFake = "اخبار جعلی"
    override val advEngine = "موتور اتصال"
    override val proxyMode = "حالت پروکسی"
    override val proxyModeSub = "ترافیک اپ‌ها به‌جای تونل VPN از پروکسی محلی رد می‌شه"
    override val mux = "فعال‌کردن Multiplexer"
    override val muxSub = "چند استریم روی یک اتصال — بار handshake کمتر"
    override val tether = "اشتراک‌گذاری نقطه اتصال"
    override val tetherSub = "VPN با دستگاه‌های هات‌اسپوت به اشتراک گذاشته می‌شه"
    override val tetherTitle = "اشتراک‌گذاری نقطه اتصال VPN"
    override val tetherOn = "فعال‌سازی اشتراک‌گذاری نقطه اتصال"
    override val tetherDesc = "برای اجازه‌دادن به دستگاه‌هایی که به نقطه اتصال شما متصل هستند تا از VPN شما استفاده کنند، به‌سادگی پروکسی را روی دستگاه‌های مذکور با استفاده از تنظیمات زیر پیکربندی کنید."
    override val tetherHost = "هاست"
    override val tetherPort = "پورت"
    override val tetherOnToast = "اشتراک‌گذاری فعال شد — دستگاه‌های پشت هات‌اسپوت از VPN استفاده می‌کنن"
    override val socksPortRow = "پورت SOCKS5 و HTTP"
    override val batteryOff = "غیرفعال‌کردن بهینه‌سازی باتری"
    override val batteryOffSub = "تا تونل در حالت صرفه‌جویی شدید قطع نشه"
    override val batteryOffDone = "بهینه‌سازی غیرفعال شد"
    override val batteryOffIdle = "بهینه‌سازی فعال است"
    override val serverListSec = "لیست سرورها"
    override val groupCountry = "دسته‌بندی سرورها بر اساس کشور"
    override val groupCountrySub = "لیست به بخش‌های کشوری مرتب می‌شه"
    override val sortTip = "مرتب‌سازی"
    override val sortPing = "بر پایه کمترین پینگ"
    override val sortAz = "A-Z بر پایه"
    override val versionRow = "نسخه"
    override val verUpToDate = "عالی! میانبر شما به‌روز است"
    override val verReady = "آمادهٔ اتصال سریع و پایدار هستید!"
    override val verChecking = "در حال بررسی نسخهٔ جدید…"
    override val verNewAvailable = { v: String -> "نسخهٔ جدید v$v آماده‌ست" }
    override val verNewSub = "دانلود و نصب کاملاً داخل خود اپ انجام می‌شه"
    override val verDownloadBtn = "دانلود آپدیت"
    override val verDownloading = { p: Int -> if (p in 0..100) "در حال دانلود… $p٪" else "در حال دانلود…" }
    override val verReadyInstall = "دانلود کامل شد — برای نصب بزن"
    override val verInstallBtn = "نصب کن"
    override val verPermNeeded = "فقط یک بار اجازهٔ نصب بده — بعدش به‌روزرسانی کاملاً داخل خود اپ انجام می‌شه"
    override val verCheckFail = "بررسی نسخه انجام نشد — دوباره تلاش کن"
    override val verStaleRe = "فایل دانلودشده قدیمی بود — نسخهٔ جدید دوباره دانلود می‌شود…"
    override val verInAppNote = "بررسی، دانلود و نصب آپدیت همه داخل خود میانبر انجام می‌شه — بدون مرورگر و بدون گیت‌هاب."
    override val favSection = "اضافه‌شده"
    override val blockIr = "سایت‌های ایران، مستقیم"
    override val blockIrSub = "دامنه‌ها و IPهای ایرانی از تونل خارج می‌مونن — سریع‌تر و بدون مصرف حجم"
    override val applyNextConn = "در اتصال بعدی اعمال می‌شود"
    // ── v2.9.7 ──
    override val fragment = "شکستن TLS (fragment)"
    override val fragmentSub = "تیکه‌تیکه‌کردن ClientHello برای رد شدن از فیلترینگ سنگین"
    override val bioLock = "قفل اپ (اثر انگشت)"
    override val bioLockSub = "موقع باز شدن اپ، اثر انگشت یا گذرواژهٔ قفل خواسته می‌شه"
    override val bioPromptTitle = "باز کردن میانبر"
    override val bioPromptSub = "تایید هویت"
    override val bioNeedPass = "اثر انگشت روی این گوشی ثبت نشده — اول گذرواژهٔ قفل رو تعیین کن"
    override val bioWrongPass = "گذرواژه اشتباهه"
    override val passClear = "حذف گذرواژه"
    override val unlockBtn = "باز کردن قفل"
    override val usePassBtn = "استفاده از گذرواژه"
    override val subAuto = "آپدیت خودکار اشتراک"
    override val subAutoSub = "هر ۶ ساعت، وقتی اپ بازه، کانفیگ‌های اشتراک تازه می‌شن"
    override fun subStatusLine(count: Int) = "اشتراک فعال · $count کانفیگ"
    override fun subUpdatedAgo(mins: String) = "آخرین آپدیت: $mins دقیقه پیش"
    override val subRefreshNow = "به‌روزرسانی همین حالا"
    override val subRemove = "حذف اشتراک"
    override val subRemoved = "اشتراک حذف شد"

    // ── TgTunnel — وبگردی کامل (v2.2) ──
    override val ttTitle = "وبگردی کامل"
    override val ttSub = "صفحهٔ مقصد از پُل رمزی خود میانبر می‌آید — بدون VPS و بدون مرورگر."
    override val ttHint = "https://example.com"
    override val ttChipExample = "example.com"
    override val ttChipWiki = "ویکی‌پدیا"
    override val ttVideoTitle = "کلیپ نمایشی"
    override val ttVideoSub = "از همان فریم‌های رمزی پخش می‌شود"
    override val ttVideo360 = "۳۶۰p"
    override val ttVideo480 = "۴۸۰p"
    override val ttVideoLoading = "در حال بارگذاری ویدیو…"
    override val ttVideoFail = "پخش ویدیو شکست خورد"
    override val ttVideoNote = "ویدیو فریم‌به‌فریم از دل تونل می‌آید — کندتر از پخش مستقیم است."
    override val ttGo = "برو"
    override val ttPhaseHs = "هندشیک"
    override val ttPhaseUp = "ارسال درخواست"
    override val ttPhaseEgress = "خروج از پُل"
    override val ttPhaseDown = "دریافت"
    override val ttPhaseRender = "نمایش"
    override val ttSecured = "صفحه با موفقیت از دل تونل آمد"
    override val ttFailed = "بارگذاری شکست خورد"
    override val ttOffline = "محتوا در دسترس نیست — پُل یا مقصد پایین است."
    override val ttStatTime = "زمان"
    override val ttStatSize = "حجم"
    override val ttStatFrames = "فریم‌ها"
    override val ttNote = "فقط چیزی که باز می‌کنی از این پُل می‌رود؛ بقیهٔ اینترنت دست‌نخورده است."

    // ── اینترنت رایگان (v2.9.9) ──
    override val freeTitle = "اینترنت رایگان"
    override val freeSub = "بدون سرور شخصی — پروتکل رو انتخاب کن و پاور رو بزن"
    override val freeProtoTitle = "پروتکل های رایگان"
    // v2.20
    override val freeBeta = "آزمایشی"
    override val setTabConn = "اتصال"
    override val setTabNet = "شبکه و سرعت"
    override val setTabTools = "ابزارها"
    override val setTabAbout = "درباره"
    override val freeBrand = "میانبر آزاد"
    override val freeNav = "رایگان"
    override val freeReady = "یک پروتکل رو انتخاب کن، بعد دکمهٔ پاور رو بزن"
    override val freeConnecting = "در حال اتصال…"
    override val freeConnected = "وصل شد"
    override val freeDisconnecting = "در حال قطع…"
    override val freeErrFetch =
        "دریافت کانفیگ‌ها شکست خورد — یا اینترنت قطع است یا سورس‌ها الان در دسترس نیستن."
    override val freeErrNone = "الان هیچ گرهٔ سالمی پیدا نشد — بعداً دوباره امتحان کن."
    override val freeStepPool = "در حال گرفتن تازه‌ترین استخر سرورها…"
    override fun freeStepWave(n: String) = "تست واقعی کانفیگ‌ها — موج $n…"
    override val freeStepEngine = "در حال راه‌اندازی موتور واقعی…"
    override val freePingEngine = "موتور واقعی"
    override val freePingAlive = "زنده"
    override val freeSecMain = "شبکه‌های اصلی"
    override val freeSecProto = "پروتکل‌های ضدسانسور"
    override val freeStatTime = "زمان"
    override val freeStatUp = "ارسال"
    override val freeStatDown = "دریافت"

    // ── v2.17 ──
    override val liveSpeed = "سرعت زنده"
    override val profileNormal = "عادی"
    override val profileGaming = "گیمینگ"
    override val profileStreaming = "استریم"
    override val profileDownload = "دانلود"
    override val profileApplied = "حالت اعمال شد — اتصال دوباره برقرار می‌شود"
    // v2.25 — توضیح واقعی هر حالت (همان تنظیماتی که واقعاً به هسته می‌رود)
    override val modeHintNormal = "تنظیمات پیش‌فرض هسته — همان تعادل همیشگی سرعت و پایداری"
    override val modeHintGaming = "Fragment و mux خاموش — کم‌ترین تأخیر برای بازی آنلاین؛ کم‌پینگ‌ترین سرور واقعی خودکار انتخاب می‌شود"
    override val modeHintStreaming = "Fragment روشن برای رد شدن از فیلترینگ — ویدیو بدون پرش و قطعی"
    override val modeHintDownload = "Mux چند-اتصاله روشن — سرعت بالاتر در دانلودهای سنگین"
    override val freeDisabled = "این بخش فعلاً غیرفعال است"
    override val timerTitle = "تایمر اتصال"
    override val timerCut = "قطع خودکار بعد از"
    override val timerOff = "خاموش"
    override fun timerMin(m: String) = "$m دقیقه"
    override val timerAt = "اتصال خودکار هر روز ساعت (HH:MM) — خالی یعنی خاموش"
    override val timerAtHint = "23:30"
    override val ipCheckRow = "بررسی IP و نشتی"
    override val ipCheckRowSub = "ترافیک واقعاً از تونل می‌گذرد؟"
    override val ipCheckTitle = "بررسی IP و نشتی"
    override val ipCheckSub =
        "دو درخواست واقعی: یکی از داخل تونل، یکی چسبیده به شبکهٔ واقعی — مقایسه‌شان حکم است."
    override val ipTunnel = "IP تونل (چیزی که وقتی وصل هستی دیده می‌شود)"
    override val ipReal = "IP واقعی اینترنت (بدون تونل)"
    override val ipVerdictOk = "VPN واقعاً روشن است — همهٔ ترافیک از تونل می‌گذرد"
    override val ipVerdictLeak = "هشدار — این ترافیک از تونل نگذشت!"
    override val ipVerdictForced = "مسیر مستقیم باز نشد — تونل همهٔ ترافیک را می‌گیرد (بدون نشتی)"
    override val ipErr = "تست شکست خورد — اتصال اینترنت را چک کن"
    override val dnsRow = "DNS رمز‌شده (DoH) از داخل تونل"
    override val dnsOk = "DNS از داخل تونل جواب می‌دهد"
    override val dnsFail = "DNS از داخل تونل جواب نداد"
    override val retest = "تست دوباره"
    override val testing = "در حال تست…"
    override val backupTitle = "پشتیبان‌گیری و بازگردانی"
    override val backupSub =
        "تنظیمات، سرورها و توکنت در یک فایل JSON — بعد از نصب دوباره با یک لمس همه‌چیز برمی‌گردد. آمار مصرف و شناسهٔ دستگاه در همین گوشی می‌ماند."
    override val backupExport = "خروجی"
    override val backupImport = "بازگردانی"
    override val backupOk = "فایل پشتیبان ذخیره شد"
    override val backupRestored = "بازگردانی شد — اپ برای اعمال همه‌چیز دوباره باز می‌شود"
    override val backupFailed = "پشتیبان‌گیری انجام نشد — فایل را چک کن و دوباره تلاش کن"
}

fun stringsOf(lang: Lang): Strings = if (lang == Lang.FA) FaStrings else EnStrings
