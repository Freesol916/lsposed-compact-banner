package io.github.freesol916.bannerlite.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.freesol916.bannerlite.Config
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.layout.Scaffold
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.navigation.NavigationBar
import com.itos.coui.slider.Slider
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme

/**
 * COUI-Kit（itoseo/COUI-Kit）重构版设置界面。
 * 结构参考 ColorOS 设置：COUI 大标题 + 分组卡片（Item/Divider）+ 底部 NavigationBar。
 */
class ComposeSettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // 沉浸式：内容延伸到状态栏与导航栏下方，由 COUI Scaffold 的 windowInsets 负责安全区
        // 默认即为透明栏 + 图标按深浅色自动反色
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Config.bind(getSharedPreferences(Config.GROUP, MODE_PRIVATE))
        setContent {
            CouiTheme {
                AppScaffold()
            }
        }
    }
}

private val TABS = listOf(
    CouiNavigationItem("内容", Icons.Filled.Home),
    CouiNavigationItem("外观", Icons.Filled.Settings),
    CouiNavigationItem("关于", Icons.Filled.Info),
)

@Composable
private fun AppScaffold() {
    val colors = CouiPageDefaults.themeColors()
    // 三页横向 Pager：左右滑动跟手切换，底栏高亮跟随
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
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { index ->
            // 每页自己持有滚动容器；scaffold 的 padding 放在 verticalScroll 之后，
            // 这样底部留白属于可滚动内容，滚到底时最后一项不会被浮动底栏压住。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(bottom = 12.dp),
            ) {
                when (index) {
                    0 -> ContentTab(colors)
                    1 -> LookTab(colors)
                    else -> AboutTab(colors)
                }
            }
        }
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String, colors: com.itos.coui.layout.CouiPageColors) {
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
private fun ContentTab(colors: com.itos.coui.layout.CouiPageColors) {
    PageHeader("内容排版", "文字、尺寸与行为", colors)
    Group(title = "文字", colors = colors) {
        SwitchItem("群名与消息合并一行", "拼成「群名 · 消息」", Config.K_MERGE, Config.D_MERGE)
        Divider()
        SwitchItem("隐藏横幅头部", "去应用名、时间、箭头", Config.K_HIDE_HEADER, Config.D_HIDE_HEADER)
        Divider()
        SwitchItem("点击横幅无反应", "仅下拉拉起小窗", Config.K_BLOCK_CLICK, Config.D_BLOCK_CLICK)
        Divider()
        SwitchItem("去除「浮窗回复」按钮", "隐藏并拦截浮窗入口", Config.K_HIDE_REPLY, Config.D_HIDE_REPLY)
    }
    Group(title = "尺寸与行为", colors = colors) {
        SliderItem("留白压缩", Config.K_PAD_SCALE, 40, 100, Config.D_PAD_SCALE, "%")
        Divider()
        SliderItem("横幅停留时长", Config.K_DWELL, 0, 30, Config.D_DWELL, " 秒", "跟随系统")
    }
}

@Composable
private fun LookTab(colors: com.itos.coui.layout.CouiPageColors) {
    PageHeader("外观材质", "模糊、玻璃与尺寸", colors)
    Group(title = "材质", colors = colors) {
        SwitchItem("背景模糊", "材质模糊", Config.K_BLUR, Config.D_BLUR)
        Divider()
        SliderItem("背景不透明度", Config.K_BG_ALPHA, 10, 100, Config.D_BG_ALPHA, "%")
    }
    Group(title = "形状", colors = colors) {
        SliderItem("横幅圆角", Config.K_RADIUS, 0, 40, Config.D_RADIUS, "dp", "不改")
        Divider()
        SliderItem("左右边距", Config.K_MARGIN, 0, 40, Config.D_MARGIN, "dp")
    }
}

@Composable
private fun AboutTab(colors: com.itos.coui.layout.CouiPageColors) {
    var showGuide by remember { mutableStateOf(false) }
    BackHandler(enabled = showGuide) { showGuide = false }

    // 说明页与关于页互斥渲染即可：放在 verticalScroll 里做过渡动画会让两套页面
    // 同时参与测量，滚动范围与高度都会算错，表现为卡片叠在一起。
    if (showGuide) {
        GuideContent(colors) { showGuide = false }
    } else {
        AboutContent(colors) { showGuide = true }
    }
}

@Composable
private fun AboutContent(colors: com.itos.coui.layout.CouiPageColors, onOpenGuide: () -> Unit) {
    val context = LocalContext.current
    PageHeader("关于", "COUI 横幅精简", colors)
    Group(title = "链接", colors = colors) {
        NavRow("GitHub", "github.com/Freesol916", colors) {
            openUrl(context, "https://github.com/Freesol916")
        }
        Divider()
        NavRow("酷安", "丁丁兄弟", colors) {
            openUrl(context, "https://www.coolapk.com/u/3408570")
        }
    }
    Group(title = "更多", colors = colors) {
        NavRow("使用说明", "首次使用与参数说明", colors, onClick = onOpenGuide)
        Divider()
        NavRow("重启系统界面", "重新加载 hooks", colors) {
            restartSystemUi(context)
        }
        Divider()
        InfoRow("版本", "4.10 · COUI-Kit 17.0.0", colors)
        Divider()
        InfoRow("作用进程", "com.android.systemui", colors)
    }
    // 说明文字放在卡片外面自己占一行：Group 的 footer 会叠在内容上，导致文字糊在一起
    Text(
        text = "界面基于 COUI-Kit（io.github.itoseo:coui）与 Jetpack Compose 构建",
        kind = CouiTextKind.GroupFooter,
        color = colors.summary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
private fun GuideContent(colors: com.itos.coui.layout.CouiPageColors, onBack: () -> Unit) {
    // 轻量返回：一行小字，不占整块卡片；返回手势同样可用
    Text(
        text = "\u2039 返回",
        kind = CouiTextKind.ItemSummary,
        color = colors.accent,
        modifier = Modifier
            .padding(start = 20.dp, top = 12.dp)
            .clickable(onClick = onBack),
    )
    PageHeader("使用说明", "首次使用与参数含义", colors)
    Group(title = "首次使用", colors = colors) {
        InfoRow("1. 启用模块", "在 LSPosed 中打开本模块", colors)
        Divider()
        InfoRow("2. 勾选作用域", "作用域选择「系统界面」(com.android.systemui)", colors)
        Divider()
        InfoRow("3. 重启 SystemUI", "改动 hooks 后点「关于 → 重启系统界面」即可", colors)
        Divider()
        InfoRow("4. 调整参数", "之后所有参数改动即时生效，无需再次重启", colors)
    }
    Group(title = "参数含义", colors = colors) {
        InfoRow("群名与消息合并一行", "拼成「群名 · 消息」", colors)
        Divider()
        InfoRow("隐藏横幅头部", "去应用名、时间、箭头", colors)
        Divider()
        InfoRow("点击横幅无反应", "点击不触发小窗回复，只有下拉手势才拉出", colors)
        Divider()
        InfoRow("横幅停留时长", "0 表示跟随系统，1-30 秒可自由设置", colors)
        Divider()
        InfoRow("背景模糊", "控制 ColorOS 横幅材质模糊的开关", colors)
    }
}

private fun openUrl(context: android.content.Context, url: String) {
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
 * 重启 SystemUI，让 LSPosed 重新加载本模块的 hooks。
 * 改动 hooks 之后必须重启 SystemUI 才生效；参数改动是即时生效的，不需要走这里。
 * 先验证 root：本模块自身不带 su，需要在 KernelSU / Magisk 里授予本应用 root 权限，
 * 拿不到 root 时用 Toast 明确提示用户去授权，而不是静默失败。
 */
private fun restartSystemUi(context: android.content.Context) {
    Thread {
        val hasRoot = try {
            val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "id -u"))
            val out = proc.inputStream.bufferedReader().use { it.readText() }.trim()
            val code = proc.waitFor()
            code == 0 && out == "0"
        } catch (t: Throwable) {
            false
        }

        val message = when {
            !hasRoot -> "未获得 root 权限：请在 KernelSU / Magisk 中允许本模块"
            else -> try {
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                if (proc.waitFor() == 0) "已重启系统界面" else "重启失败，请检查 root 授权"
            } catch (t: Throwable) {
                "重启失败：${t.javaClass.simpleName}"
            }
        }

        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val toast = android.widget.Toast.makeText(
                context,
                message,
                if (hasRoot) android.widget.Toast.LENGTH_SHORT else android.widget.Toast.LENGTH_LONG,
            )
            toast.show()
            // 拿不到 root 时顺手把 KernelSU / Magisk 管理器打开，方便用户当场授权
            if (!hasRoot) openRootManager(context)
        }
    }.start()
}

/** 尝试打开已安装的 root 管理器，让用户能立刻给本应用授权。 */
private fun openRootManager(context: android.content.Context) {
    val candidates = listOf(
        "com.dergoogler.mmrl" to null,
        "me.weishu.kernelsu" to null,
        "com.topjohnwu.magisk" to null,
    )
    for ((pkg, _) in candidates) {
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: continue
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        } catch (t: Throwable) {
            // 换下一个候选
        }
    }
}

@Composable
private fun NavRow(
    title: String,
    summary: String,
    colors: com.itos.coui.layout.CouiPageColors,
    back: Boolean = false,
    onClick: () -> Unit,
) {
    Item(
        summary = { Text(text = summary, kind = CouiTextKind.ItemSummary, color = colors.summary) },
        trailing = {
            Text(
                text = if (back) "\u2039" else "\u203a",
                kind = CouiTextKind.ItemValue,
                color = colors.summary,
            )
        },
        onClick = onClick,
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}

@Composable
private fun InfoRow(title: String, summary: String, colors: com.itos.coui.layout.CouiPageColors) {
    Item(
        summary = { Text(text = summary, kind = CouiTextKind.ItemSummary, color = colors.summary) },
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}

@Composable
private fun SwitchItem(title: String, summary: String, key: String, def: Boolean) {
    val colors = CouiPageDefaults.themeColors()
    var checked by remember { mutableStateOf(Config.getBool(key, def)) }
    Item(
        summary = { Text(text = summary, kind = CouiTextKind.ItemSummary, color = colors.summary) },
        trailing = { Switch(checked = checked, onCheckedChange = null) },
        onClick = {
            checked = !checked
            Config.putBool(key, checked)
        },
    ) {
        Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
    }
}

@Composable
private fun SliderItem(
    title: String,
    key: String,
    min: Int,
    max: Int,
    def: Int,
    unit: String,
    zeroLabel: String? = null,
) {
    val colors = CouiPageDefaults.themeColors()
    var value by remember { mutableStateOf(Config.getInt(key, def)) }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = title, kind = CouiTextKind.ItemTitle, color = colors.title)
            Text(
                text = if (zeroLabel != null && value == 0) zeroLabel else "$value$unit",
                kind = CouiTextKind.ItemValue,
                color = colors.accent,
            )
        }
        Slider(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            value = value.toFloat(),
            onValueChange = {
                value = it.toInt()
                Config.putInt(key, value)
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = if (max - min > 1) max - min - 1 else 0,
        )
    }
}
