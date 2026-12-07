package org.jyutping.jyutping.utilities

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jyutping.jyutping.UserSettingsKey
import java.util.Locale

/**
 * App 自身界面文字的简/繁偏好。
 *
 * 只管「软件外壳」：设置页、关于页、按钮、提示。
 * 打出来的候选字仍由候选栏的【简/繁】键控制（见 [org.jyutping.jyutping.CharacterStandard]），
 * 两者互不影响 —— 切界面语言不会改变上屏汉字，也不会改变粤拼读音匹配。
 *
 * 偏好放在全局单例里，是因为它要同时喂给两个进程内组件：
 * 输入法服务（键盘内嵌的设置页）和 MainActivity（关于页等）。
 */
object InterfaceLanguage {

        private val _isTraditional: MutableStateFlow<Boolean> = MutableStateFlow(false)
        val isTraditional: StateFlow<Boolean> = _isTraditional.asStateFlow()

        @Volatile
        private var isLoaded: Boolean = false

        /** 首次读取偏好。两个入口（服务、Activity）都可以调用，重复调用无副作用。 */
        fun initialize(context: Context) {
                if (isLoaded) return
                val preferences = context.getSharedPreferences(UserSettingsKey.PreferencesFileName, Context.MODE_PRIVATE)
                _isTraditional.value = preferences.getBoolean(UserSettingsKey.InterfaceTraditional, false)
                isLoaded = true
        }

        fun update(context: Context, isTraditional: Boolean) {
                _isTraditional.value = isTraditional
                isLoaded = true
                context.getSharedPreferences(UserSettingsKey.PreferencesFileName, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(UserSettingsKey.InterfaceTraditional, isTraditional)
                        .apply()
        }

        /**
         * 系统当前是否中文环境（普通话或粤语）。
         *
         * 英文等其它语言系统保持原有界面语言，不被这个开关强行改成中文。
         */
        fun isChineseSystem(context: Context): Boolean {
                val language: String = context.resources.configuration.locales[0]?.language?.lowercase(Locale.ROOT) ?: "zh"
                return language == "zh" || language == "yue"
        }

        /**
         * 按偏好造一份「指定字形」的 Resources。
         *
         * 保留系统原本的语言（zh / yue），只覆盖脚本：简体 → Hans，繁体 → Hant。
         * 这样粤语系统仍显示粤语界面，只是字形跟着开关走。
         */
        fun resourcesFor(context: Context, isTraditional: Boolean): Resources {
                val base: Configuration = context.resources.configuration
                val language: String = base.locales[0]?.language?.lowercase(Locale.ROOT) ?: "zh"
                val languageTag: String = if (language == "yue") "yue" else "zh"
                val script: String = if (isTraditional) "Hant" else "Hans"
                val configuration = Configuration(base)
                configuration.setLocale(Locale.forLanguageTag("$languageTag-$script"))
                return context.createConfigurationContext(configuration).resources
        }
}

/**
 * 把 Compose 树里的字符串资源换成指定简/繁字形。
 *
 * 只替换 [LocalResources]，不替换 LocalContext：
 * 键盘里的代码大量 `LocalContext.current as JyutpingInputMethodService`，
 * 换成 createConfigurationContext 包出来的 Context 会让这些转换直接崩掉。
 * stringResource 读的正是 LocalResources，所以只换它已经足够。
 */
@Composable
fun ProvideInterfaceLanguage(content: @Composable () -> Unit) {
        val context = LocalContext.current
        val isTraditional by InterfaceLanguage.isTraditional.collectAsState()
        if (!InterfaceLanguage.isChineseSystem(context)) {
                content()
                return
        }
        val resources = remember(context, isTraditional) {
                InterfaceLanguage.resourcesFor(context, isTraditional)
        }
        CompositionLocalProvider(LocalResources provides resources) {
                content()
        }
}
