package org.jyutping.jyutping.app.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jyutping.jyutping.BuildConfig
import org.jyutping.jyutping.R
import org.jyutping.jyutping.app.AppMaster
import org.jyutping.jyutping.app.common.EnhancedHorizontalDivider
import org.jyutping.jyutping.app.common.WebLinkLabel
import org.jyutping.jyutping.presets.PresetColor

/**
 * 关于页（2026-12-07 重排）。
 *
 * 与旧版的区别：
 * 1. 顶部是一整行的身份卡：图标 + 应用名 + 版本 + 署名，不再把版本塞在一个小胶囊里；
 * 2. 更新说明与项目说明改成**可折叠**卡片，默认收起，点标题展开——页面不再一屏塞满长文；
 * 3. 去掉原作者社交聚合、问卷、邮件入口，只留官网 / 源码 / 隐私 / FAQ；
 * 4. 预留小红书位置；底部一行致谢。
 */
@Composable
fun AboutScreen() {
        LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                item { IdentityCard() }
                item {
                        FoldCard(
                                title = stringResource(id = R.string.about_update_heading),
                                subtitle = stringResource(id = R.string.about_update_subtitle),
                                accent = PresetColor.blue,
                                defaultExpanded = true
                        ) {
                                BulletBody(text = stringResource(id = R.string.about_update_body))
                        }
                }
                item {
                        FoldCard(
                                title = stringResource(id = R.string.about_app_heading),
                                subtitle = stringResource(id = R.string.about_app_subtitle),
                                accent = PresetColor.green,
                                defaultExpanded = false
                        ) {
                                Text(
                                        text = stringResource(id = R.string.about_app_body),
                                        color = colorScheme.onBackground.copy(alpha = 0.82f),
                                        fontSize = 13.sp,
                                        lineHeight = 21.sp
                                )
                        }
                }
                item {
                        SectionCard(title = stringResource(id = R.string.about_links_heading)) {
                                Column {
                                        WebLinkLabel(
                                                icon = Icons.Outlined.Public,
                                                text = stringResource(id = R.string.about_label_website),
                                                uri = AppMaster.websiteAddress
                                        )
                                        EnhancedHorizontalDivider()
                                        WebLinkLabel(
                                                icon = Icons.Outlined.Code,
                                                text = stringResource(id = R.string.about_label_source_code),
                                                uri = AppMaster.sourceCodeAddress
                                        )
                                        EnhancedHorizontalDivider()
                                        WebLinkLabel(
                                                icon = Icons.Outlined.Lock,
                                                text = stringResource(id = R.string.about_label_privacy_policy),
                                                uri = AppMaster.privacyPolicyAddress
                                        )
                                        EnhancedHorizontalDivider()
                                        WebLinkLabel(
                                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                                text = stringResource(id = R.string.about_label_faq),
                                                uri = AppMaster.faqAddress
                                        )
                                }
                        }
                }
                item {
                        SectionCard(title = stringResource(id = R.string.about_rednote_heading)) {
                                Text(
                                        text = stringResource(id = R.string.about_rednote_body),
                                        color = colorScheme.onBackground.copy(alpha = 0.55f),
                                        fontSize = 13.sp
                                )
                        }
                }
                item { FooterCredit() }
        }
}

/** 顶部身份卡：图标、名称、版本、署名。 */
@Composable
private fun IdentityCard() {
        Row(
                modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(color = cardBackground())
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
        ) {
                Box(
                        modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF141414)),
                        contentAlignment = Alignment.Center
                ) {
                        Text(text = "M", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                                text = stringResource(id = R.string.app_name),
                                color = colorScheme.onBackground,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                        )
                        SelectionContainer {
                                Text(
                                        text = "v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                                        color = colorScheme.onBackground.copy(alpha = 0.55f),
                                        fontSize = 12.sp
                                )
                        }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                        text = stringResource(id = R.string.about_modified_by),
                        color = PresetColor.blue,
                        fontSize = 11.sp,
                        modifier = Modifier
                                .clip(CircleShape)
                                .background(PresetColor.blue.copy(alpha = 0.10f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                )
        }
}

/** 可折叠卡片：标题行点一下展开 / 收起。 */
@Composable
private fun FoldCard(
        title: String,
        subtitle: String,
        accent: Color,
        defaultExpanded: Boolean,
        content: @Composable () -> Unit
) {
        var isExpanded: Boolean by remember { mutableStateOf(defaultExpanded) }
        val arrowRotation: Float by animateFloatAsState(targetValue = if (isExpanded) 180f else 0f, label = "arrow")
        Column(
                modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(color = cardBackground())
        ) {
                Row(
                        modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isExpanded = isExpanded.negative() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                        text = title,
                                        color = accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                        text = subtitle,
                                        color = colorScheme.onBackground.copy(alpha = 0.45f),
                                        fontSize = 11.sp
                                )
                        }
                        Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier
                                        .size(20.dp)
                                        .rotate(arrowRotation)
                                        .alpha(0.5f),
                                tint = colorScheme.onBackground
                        )
                }
                AnimatedVisibility(visible = isExpanded) {
                        Column(
                                modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                                HorizontalDivider(
                                        modifier = Modifier.padding(bottom = 2.dp),
                                        thickness = 1.dp,
                                        color = colorScheme.onBackground.copy(alpha = 0.08f)
                                )
                                content()
                        }
                }
        }
}

/** 普通小标题卡片（用于链接、小红书占位）。 */
@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
        Column(
                modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(color = cardBackground())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                Text(
                        text = title,
                        color = colorScheme.onBackground.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                )
                content()
        }
}

/** 逐条项目符号：正文按换行拆行，每行前加一个小圆点。 */
@Composable
private fun BulletBody(text: String) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                text.split("\n").filter { it.isNotBlank() }.forEach { line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                        modifier = Modifier
                                                .padding(top = 7.dp)
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(PresetColor.blue.copy(alpha = 0.55f))
                                )
                                Text(
                                        text = line.trim(),
                                        color = colorScheme.onBackground.copy(alpha = 0.82f),
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                )
                        }
                }
        }
}

/** 底部致谢与协议声明。 */
@Composable
private fun FooterCredit() {
        Text(
                text = stringResource(id = R.string.about_footer),
                color = colorScheme.onBackground.copy(alpha = 0.38f),
                fontSize = 11.sp,
                modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
        )
}

private fun Boolean.negative(): Boolean = this.not()

/** 卡片底色：在浅色主题下是极淡的灰，在深色主题下是极淡的白，两端都不会和页面底色糊在一起。 */
@Composable
private fun cardBackground(): Color = colorScheme.onBackground.copy(alpha = 0.045f)
