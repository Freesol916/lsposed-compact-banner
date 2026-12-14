package io.github.freesol916.compactbanner.ui

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.freesol916.compactbanner.BuildConfig
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.launch

/**
 * 模块设置页：设置 / 关于 两个页签，「静音时长」是独占一屏的二级页。
 *
 * 二级页刻意放在 Pager **外面** —— 放进 Pager 里的话左右滑动会顺带切到别的页签，
 * 而二级页在用户心里是一个"进去-出来"的层级，不该被页签手势带走。
 *
 * 配置写在 "config" 组，模块在 SystemUI 进程里通过 getRemotePreferences("config") 读取，
 * 每次判定都重新读，改完即时生效，不需要重启系统界面。
 */
class ComposeSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CouiTheme {
                RootScreen()
            }
        }
    }
}

private const val GROUP = "config"
private const val K_MUTE_ENABLED = "mute_enabled"
private const val K_MUTE_MINUTES = "mute_minutes"
private const val K_BLOCK_REPLY = "block_reply_click"

private const val GITHUB_URL = "https://github.com/Freesol916"
private const val COOLAPK_URL = "https://www.coolapk.com/u/3408570"
private const val REPO_URL = "https://github.com/Freesol916/lsposed-compact-banner"
private const val RELEASE_API =
    "https://api.github.com/repos/Xposed-Modules-Repo/io.github.freesol916.compactbanner/releases/latest"
private const val RELEASE_PAGE = REPO_URL + "/releases"

/** 静音时长预设：5 分钟到 24 小时，排成一行。 */
private val PRESETS = listOf(5, 30, 60, 360, 1440)

private val TABS = listOf(
    CouiNavigationItem("设置", Icons.Filled.Settings),
    CouiNavigationItem("关于", Icons.Filled.Info),
)

@Composable
private fun RootScreen() {
    val colors = CouiPageDefaults.themeColors()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(GROUP, Context.MODE_PRIVATE) }

    var muteEnabled by remember { mutableStateOf(prefs.getBoolean(K_MUTE_ENABLED, true)) }
    var blockReply by remember { mutableStateOf(prefs.getBoolean(K_BLOCK_REPLY, true)) }
    var minutes by remember { mutableStateOf(prefs.getInt(K_MUTE_MINUTES, 5)) }
    var showPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = showPicker) { showPicker = false }

    AnimatedContent(
        targetState = showPicker,
        // 容器自身必须有不透明底色：过渡时两页都在淡入淡出，
        // 没底色就会透出 window 的黑色背景，看起来就是闪一下黑。
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            // 层级导航用 Material Motion 的 SharedAxis X：
            // 新页从右侧 8% 屏宽滑入并淡入，旧页反向滑出并淡出，位移小、方向一致，
            // 比整屏平移更像"进入下一层"，也不会因为两页高度不同而跳动。
            val slideSpec = tween<IntOffset>(durationMillis = 300, easing = FastOutSlowInEasing)
            val fadeSpec = tween<Float>(durationMillis = 300, easing = FastOutSlowInEasing)
            val shift = { full: Int -> (full * 0.08f).toInt() }
            if (targetState) {
                (slideInHorizontally(slideSpec) { shift(it) } + fadeIn(fadeSpec))
                    .togetherWith(slideOutHorizontally(slideSpec) { -shift(it) } + fadeOut(fadeSpec))
            } else {
                (slideInHorizontally(slideSpec) { -shift(it) } + fadeIn(fadeSpec))
                    .togetherWith(slideOutHorizontally(slideSpec) { shift(it) } + fadeOut(fadeSpec))
            }.using(SizeTransform(clip = false))
        },
        label = "duration",
    ) { picker ->
        if (picker) {
            // 独占一屏，没有 Pager、没有底部页签
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp),
            ) {
                DurationPicker(
                    colors = colors,
                    current = minutes,
                    onBack = { showPicker = false },
                    onPick = { v ->
                        minutes = v
                        prefs.edit().putInt(K_MUTE_MINUTES, v).apply()
                        showPicker = false
                    },
                )
            }
        } else {
            MainTabs(
                colors = colors,
                context = context,
                prefs = prefs,
                muteEnabled = muteEnabled,
                onMuteEnabled = {
                    muteEnabled = it
                    prefs.edit().putBoolean(K_MUTE_ENABLED, it).apply()
                },
                blockReply = blockReply,
                onBlockReply = {
                    blockReply = it
                    prefs.edit().putBoolean(K_BLOCK_REPLY, it).apply()
                },
                minutes = minutes,
                onOpenPicker = { showPicker = true },
            )
        }
    }
}

@Composable
private fun MainTabs(
    colors: CouiPageColors,
    context: Context,
    prefs: android.content.SharedPreferences,
    muteEnabled: Boolean,
    onMuteEnabled: (Boolean) -> Unit,
    blockReply: Boolean,
    onBlockReply: (Boolean) -> Unit,
    minutes: Int,
    onOpenPicker: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { TABS.size })
    val scope = rememberCoroutineScope()

    Scaffold(
        bottomBar = {
            NavigationBar(
                items = TABS,
                selectedIndex = pagerState.currentPage,
                onSelection = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
            )
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().background(colors.background),
            beyondViewportPageCount = 1,
        ) { index ->
            when (index) {
                0 -> SettingsTab(
                    colors = colors,
                    padding = padding,
                    context = context,
                    muteEnabled = muteEnabled,
                    onMuteEnabled = onMuteEnabled,
                    blockReply = blockReply,
                    onBlockReply = onBlockReply,
                    minutes = minutes,
                    onOpenPicker = onOpenPicker,
                )
                else -> AboutTab(colors, padding, context)
            }
        }
    }
}

// ------------------------------------------------------------------ 设置页

@Composable
private fun SettingsTab(
    colors: CouiPageColors,
    padding: PaddingValues,
    context: Context,
    muteEnabled: Boolean,
    onMuteEnabled: (Boolean) -> Unit,
    blockReply: Boolean,
    onBlockReply: (Boolean) -> Unit,
    minutes: Int,
    onOpenPicker: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(bottom = 96.dp),
    ) {
        PageHeader("全局简洁横幅", "任何界面都用简洁横幅显示通知", colors)

        Group(title = "上滑静音", colors = colors) {
            SwitchItem(
                title = "启用",
                summary = "把横幅滑走后，该应用暂时不弹横幅",
                checked = muteEnabled,
                colors = colors,
                onChange = onMuteEnabled,
            )
        }

        Group(title = "行为", colors = colors) {
            NavRow(
                title = "静音时长",
                summary = if (muteEnabled) label(minutes) else "上滑静音已关闭",
                colors = colors,
                enabled = muteEnabled,
                onClick = onOpenPicker,
            )
            Divider()
            NavRow(
                title = "重启系统界面",
                summary = "重新加载本模块",
                colors = colors,
                onClick = { restartSystemUi(context) },
            )
        }

        Group(title = "点击横幅", colors = colors) {
            SwitchItem(
                title = "不拉起小窗回复",
                summary = "点击横幅只收起，不弹快捷回复小窗",
                checked = blockReply,
                colors = colors,
                onChange = onBlockReply,
            )
        }

        Text(
            text = "改完即时生效，不需要重启系统界面。静音期间通知仍会进通知栏，只是不弹横幅。",
            kind = CouiTextKind.GroupFooter,
            color = colors.summary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

/** 静音时长二级页：一行预设 + 自定义输入。 */
@Composable
private fun DurationPicker(
    colors: CouiPageColors,
    current: Int,
    onBack: () -> Unit,
    onPick: (Int) -> Unit,
) {
    var custom by remember { mutableStateOf("") }

    Text(
        text = "\u2039 返回",
        kind = CouiTextKind.ItemSummary,
        color = colors.accent,
        modifier = Modifier
            .padding(start = 20.dp, top = 16.dp)
            .clickable(onClick = onBack),
    )
    PageHeader("静音时长", "上滑收起横幅后，该应用静音多久", colors)

    Group(title = "预设", colors = colors) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PRESETS.forEach { preset ->
                val selected = current == preset
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) colors.accent else colors.divider)
                        .clickable { onPick(preset) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(preset),
                        kind = CouiTextKind.ItemValue,
                        color = if (selected) colors.card else colors.title,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    Group(title = "自定义", colors = colors) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicTextField(
                value = custom,
                onValueChange = { input -> custom = input.filter { it.isDigit() }.take(4) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = colors.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (custom.isEmpty()) {
                        Text(
                            text = "1 - 1440 分钟",
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                    }
                    inner()
                },
            )
            Text(
                text = "应用",
                kind = CouiTextKind.ItemValue,
                color = if (custom.isEmpty()) colors.summary else colors.accent,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .then(
                        if (custom.isEmpty()) Modifier else Modifier.clickable {
                            val v = custom.toIntOrNull()
                            if (v != null && v in 1..1440) {
                                onPick(v)
                            }
                        }
                    ),
            )
        }
    }
}

// ------------------------------------------------------------------ 关于页

@Composable
private fun AboutTab(colors: CouiPageColors, padding: PaddingValues, context: Context) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(bottom = 96.dp),
    ) {
        PageHeader("关于", "全局简洁横幅", colors)

        Group(title = "链接", colors = colors) {
            NavRow("模块仓库", "github.com/Freesol916/lsposed-compact-banner", colors) {
                openUrl(context, REPO_URL)
            }
            Divider()
            NavRow("GitHub", "@Freesol916", colors) { openUrl(context, GITHUB_URL) }
            Divider()
            NavRow("酷安", "丁丁兄弟", colors) { openUrl(context, COOLAPK_URL) }
        }

        Group(title = "更新", colors = colors) {
            NavRow("检查更新", "当前版本 " + BuildConfig.VERSION_NAME, colors) {
                checkUpdate(context)
            }
        }

        Text(
            text = "把 ColorOS 的「全屏时显示简洁横幅」开到任何界面。不修改通知的布局与材质，只接管显示判定。",
            kind = CouiTextKind.GroupFooter,
            color = colors.summary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

/**
 * 检查更新：查 LSPosed 仓库最新 release 的 tag（形如 6-2.3），
 * 取后半段和本地 versionName 比对。失败只报错，不假装是最新版。
 */
private fun checkUpdate(context: Context) {
    val current = BuildConfig.VERSION_NAME
    android.widget.Toast.makeText(context, "正在检查更新…", android.widget.Toast.LENGTH_SHORT).show()
    Thread {
        var message: String
        var latest: String? = null
        try {
            val conn = (java.net.URL(RELEASE_API).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "compactbanner")
            }
            val body = try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val tag = Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1).orEmpty()
            latest = tag.substringAfterLast('-').ifEmpty { tag }
            message = when {
                latest.isEmpty() -> "没取到版本号，稍后再试"
                latest == current -> "已是最新版本 $current"
                else -> "有新版本 $latest（当前 $current），点这里去下载"
            }
        } catch (t: Throwable) {
            message = "检查失败：${t.javaClass.simpleName}"
        }
        val hasNew = latest != null && latest.isNotEmpty() && latest != current
        Handler(Looper.getMainLooper()).post {
            if (hasNew) {
                android.app.AlertDialog.Builder(context)
                    .setTitle("发现新版本 $latest")
                    .setMessage("当前 $current")
                    .setPositiveButton("去下载") { _, _ -> openUrl(context, RELEASE_PAGE) }
                    .setNegativeButton("以后再说", null)
                    .show()
            } else {
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }.start()
}

// ------------------------------------------------------------------ 组件

@Composable
private fun PageHeader(title: String, subtitle: String, colors: CouiPageColors) {
    Spacer(Modifier.height(16.dp))
    Text(
        text = title,
        kind = CouiTextKind.HomeTitle,
        color = colors.title,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp),
    )
    Text(
        text = subtitle,
        kind = CouiTextKind.GroupFooter,
        color = colors.summary,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SwitchItem(
    title: String,
    summary: String,
    checked: Boolean,
    colors: CouiPageColors,
    onChange: (Boolean) -> Unit,
) {
    Item(
        summary = { Text(text = summary, kind = CouiTextKind.ItemSummary, color = colors.summary) },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        onClick = { onChange(!checked) },
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}

@Composable
private fun InfoRow(title: String, summary: String, colors: CouiPageColors) {
    Item(
        summary = { Text(text = summary, kind = CouiTextKind.ItemSummary, color = colors.summary) },
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}

@Composable
private fun NavRow(
    title: String,
    summary: String,
    colors: CouiPageColors,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Item(
        summary = {
            Text(
                text = summary,
                kind = CouiTextKind.ItemSummary,
                color = if (enabled) colors.summary else colors.disabled,
            )
        },
        trailing = {
            Text(
                text = "\u203a",
                kind = CouiTextKind.ItemValue,
                color = if (enabled) colors.summary else colors.disabled,
            )
        },
        onClick = { if (enabled) onClick() },
    ) {
        Text(
            text = title,
            kind = CouiTextKind.ItemTitle,
            color = if (enabled) colors.title else colors.disabled,
        )
    }
}

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (t: Throwable) {
        android.widget.Toast.makeText(context, "打不开链接：$url", android.widget.Toast.LENGTH_SHORT).show()
    }
}

/**
 * 重启 SystemUI，让 LSPosed 重新加载本模块。
 * 先验证 root：本模块不带 su，需要在 KernelSU / Magisk 里授予本应用 root 权限，
 * 拿不到就明确提示，而不是静默失败。
 */
private fun restartSystemUi(context: Context) {
    android.widget.Toast.makeText(context, "正在检查 root…", android.widget.Toast.LENGTH_SHORT).show()
    Thread {
        var ok = false
        val message = try {
            val probe = Runtime.getRuntime().exec(arrayOf("su", "-c", "id -u"))
            val out = probe.inputStream.bufferedReader().use { it.readText() }.trim()
            val probeCode = probe.waitFor()
            if (probeCode == 0 && out == "0") {
                val kill = Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                val code = kill.waitFor()
                ok = code == 0
                if (ok) "已重启系统界面" else "重启失败（退出码 $code）"
            } else {
                "未获得 root 权限：请在 KernelSU / Magisk 中允许本模块"
            }
        } catch (t: Throwable) {
            "需要 root 权限：${t.javaClass.simpleName}"
        }
        Handler(Looper.getMainLooper()).post {
            android.widget.Toast.makeText(
                context,
                message,
                if (ok) android.widget.Toast.LENGTH_SHORT else android.widget.Toast.LENGTH_LONG,
            ).show()
        }
    }.start()
}

private fun label(minutes: Int): String = when {
    minutes < 60 -> "$minutes 分钟"
    minutes % 60 == 0 -> "${minutes / 60} 小时"
    else -> "$minutes 分钟"
}
