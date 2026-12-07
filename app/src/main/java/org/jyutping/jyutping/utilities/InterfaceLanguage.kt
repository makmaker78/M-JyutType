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
import java.util.Locale

/**
 * App 自身界面文字的字形（固定简体）。
 *
 * v87 起界面文字统一为简体，不再提供切换入口：设置页里那一项已删除，
 * 简/繁只在候选栏的【简/繁】键上切换，只影响上屏汉字，不影响软件外壳。
 *
 * 这里仍然保留「按语言造一份指定脚本的 Resources」的能力：
 * 系统语言是繁体中文时，系统会自动挑 values-b+zh+Hant，
 * 用 zh-Hans 覆盖一次就能保证外壳始终是简体。
 */
object InterfaceLanguage {

        private val _isTraditional: MutableStateFlow<Boolean> = MutableStateFlow(false)
        val isTraditional: StateFlow<Boolean> = _isTraditional.asStateFlow()

        /** 界面字形固定为简体，无需读取任何偏好。 */
        fun initialize(context: Context) {
                _isTraditional.value = false
        }

        /**
         * 系统当前是否中文环境（普通话或粤语）。
         *
         * 英文等其它语言系统保持原有界面语言，不被强行改成中文。
         */
        fun isChineseSystem(context: Context): Boolean {
                val language: String = context.resources.configuration.locales[0]?.language?.lowercase(Locale.ROOT) ?: "zh"
                return language == "zh" || language == "yue"
        }

        /**
         * 按字形造一份 Resources。
         *
         * 保留系统原本的语言（zh / yue），只覆盖脚本：简体 → Hans，繁体 → Hant。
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
