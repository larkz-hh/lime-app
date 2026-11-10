package xyz.larkzhh.lime.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import xyz.larkzhh.lime.data.local.TokenStorage
import xyz.larkzhh.lime.data.local.AccountSession
import xyz.larkzhh.lime.ui.profile.state.AuthorProfileStore
import xyz.larkzhh.lime.ui.profile.state.ProfileLayoutStore
import xyz.larkzhh.lime.navigation.state.PendingChatStore
import xyz.larkzhh.lime.navigation.state.PendingNoteEdit
import xyz.larkzhh.lime.data.notification.NotificationCenter
import xyz.larkzhh.lime.data.notification.NotificationService
import javax.inject.Inject
import xyz.larkzhh.lime.navigation.graph.AppNavGraph
import xyz.larkzhh.lime.navigation.action.ShortcutActions
import xyz.larkzhh.lime.core.theme.AppLimeTheme
import xyz.larkzhh.lime.ui.video.player.VideoPlayerManager
import xyz.larkzhh.lime.ui.widget.WidgetHotCache
import xyz.larkzhh.lime.ui.widget.WidgetHotRefresher
import xyz.larkzhh.lime.util.text.AppLanguage
import xyz.larkzhh.lime.util.system.NetworkMonitor
import xyz.larkzhh.lime.util.showToast
import kotlin.time.Duration.Companion.milliseconds

@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playerManager: VideoPlayerManager

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    @Inject
    lateinit var notificationCenter: NotificationCenter

    @Inject
    lateinit var tokenStorage: TokenStorage

    /// 上次账号 id
    private var lastSeenSession: AccountSession? = null
    private var resetAccountState = false

    /// 快捷入口
    private val shortcutAction = mutableStateOf<String?>(null)
    /// 快捷入口携带关键词
    private val shortcutKeyword = mutableStateOf<String?>(null)
    /// IM 快捷入口
    private val shortcutConversationId = mutableStateOf<String?>(null)

    /// 应用语言
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        resolveShortcut(intent)
        // 启动系统通知中心
        notificationCenter.ensureStarted()
        // 账号切换后重建界面，启动消息保活前台服务
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var startJob: Job? = null
                tokenStorage.sessions.changes.collect { session ->
                    if (lastSeenSession != null && lastSeenSession != session) {
                        // recreate 默认保留 ViewModelStore，必须先释放旧账号页面及其任务
                        viewModelStore.clear()
                        AuthorProfileStore.clear()
                        ProfileLayoutStore.clear()
                        PendingChatStore.askAiNote = null
                        PendingChatStore.askAiText = null
                        PendingNoteEdit.noteId = null
                        PendingNoteEdit.isVideo = false
                        resetAccountState = true
                        recreate()
                    }
                    lastSeenSession = session
                    startJob?.cancel()// 避免重复排队
                    if (session.userId != null) {
                        startJob = launch {
                            delay(1000L.milliseconds)
                            if (tokenStorage.isLoggedIn()) {
                                NotificationService.start(applicationContext)
                            }
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var offlineToastJob: Job? = null
                networkMonitor.isOnline.collect { online ->
                    if (online) {
                        offlineToastJob?.cancel()
                        offlineToastJob = null
                    } else if (offlineToastJob == null) {
                        "网络开小差了，请检查网络连接".showToast(applicationContext)
                        offlineToastJob = launch {
                            var waitMs = 30_000L
                            while (true) {
                                delay(waitMs.milliseconds)
                                "网络开小差了，请检查网络连接".showToast(applicationContext)
                                waitMs = (waitMs * 2).coerceAtMost(4 * 60_000L)
                            }
                        }
                    }
                }
            }
        }
        // 进入 App 刷新桌面小组件热搜
        lifecycleScope.launch {
            if (WidgetHotCache.shouldRefresh()) {
                WidgetHotRefresher.refresh(this@MainActivity)
            }
        }
        enableEdgeToEdge()
        setContent {
            AppLimeTheme {
                RequestNotificationPermission()
                AppNavGraph(
                    playerManager = playerManager,
                    shortcutAction = shortcutAction.value,
                    shortcutKeyword = shortcutKeyword.value,
                    shortcutConversationId = shortcutConversationId.value,
                    // 处理完快捷方式后，清空状态
                    onShortcutHandled = {
                        shortcutAction.value = null
                        shortcutKeyword.value = null
                        shortcutConversationId.value = null
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolveShortcut(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // 账号切换重建时不恢复上一个账号的导航栈、输入内容和页面状态
        if (resetAccountState) outState.clear()
    }

    private fun resolveShortcut(intent: Intent?) {
        val action = intent?.action
        when {
            action == ShortcutActions.SEARCH_KEYWORD -> {
                shortcutAction.value = action
                shortcutKeyword.value = intent.getStringExtra(ShortcutActions.EXTRA_KEYWORD)
                shortcutConversationId.value = null
            }

            action == ShortcutActions.OPEN_IM_CHAT -> {
                shortcutAction.value = action
                shortcutConversationId.value = intent.getStringExtra(ShortcutActions.EXTRA_CONVERSATION_ID)
                shortcutKeyword.value = null
            }

            ShortcutActions.isShortcut(action) -> {
                shortcutAction.value = action
                shortcutKeyword.value = null
                shortcutConversationId.value = null
            }

            else -> {
                shortcutAction.value = null
                shortcutKeyword.value = null
                shortcutConversationId.value = null
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val state = rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    LaunchedEffect(Unit) {
        if (!state.status.isGranted) state.launchPermissionRequest()
    }
}
