package com.example.antigravity.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ControlCenterPresentation {
    SHEET,
    SUBPAGE
}

data class ClientUiState(
    val isDark: Boolean = true,
    val isControlCenterVisible: Boolean = false,
    val controlCenterPresentation: ControlCenterPresentation = ControlCenterPresentation.SHEET,
    val isFirstLaunch: Boolean = false,
    val initialExpandAdvanced: Boolean = false,
    val savedUrl: String = "https://antigravity.google.com",
    val defaultUrl: String = "https://antigravity.google.com",
    val versionLabel: String = "v1.3.0",
    val keepAliveEnabled: Boolean = true,
    val smartNotifyEnabled: Boolean = true,
    val touchComfortEnabled: Boolean = true,
    val isPageLoading: Boolean = false,
    val loadProgress: Float = 0f,
    val errorMessage: String? = null,
    val errorDetail: String? = null
)

interface ClientOverlayCallbacks {
    fun onDismissControlCenter()
    fun onReloadPage()
    fun onSwitchAccount()
    fun onToggleTouchComfort(enabled: Boolean)
    fun onToggleKeepAlive(enabled: Boolean)
    fun onToggleSmartNotify(enabled: Boolean)
    fun onConnectUrl(url: String)
    fun onTestNotification()
    fun onOpenFloatingNotifySettings()
    fun onOpenBatterySettings()
    fun onClearSessionAndRelogin()
    fun onRetryFromError()
    fun onOpenSettingsFromError()
}

private data class SheetPalette(
    val pageBg: Color,
    val sheetBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val tonalChipBg: Color,
    val iconBadgeBg: Color,
    val iconTint: Color,
    val accent: Color,
    val onAccent: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val divider: Color,
    val dragHandle: Color,
    val statusDot: Color,
    val danger: Color,
    val dangerBg: Color,
    val switchCheckedTrack: Color,
    val switchCheckedThumb: Color,
    val switchUncheckedTrack: Color,
    val switchUncheckedThumb: Color,
    val switchUncheckedBorder: Color
)

private fun paletteFor(isDark: Boolean): SheetPalette = if (isDark) {
    SheetPalette(
        pageBg = Color(0xFF0B0B0D),
        sheetBg = Color(0xFF141519),
        cardBg = Color(0xFF1D1F25),
        cardBorder = Color(0xFF282B33),
        tonalChipBg = Color(0xFF252831),
        iconBadgeBg = Color(0xFF262D3D),
        iconTint = Color(0xFFA8C7FA),
        accent = Color(0xFF8AB4F8),
        onAccent = Color(0xFF062E6F),
        primaryText = Color(0xFFF1F3F5),
        secondaryText = Color(0xFF9AA0A6),
        divider = Color(0xFF2A2D36),
        dragHandle = Color(0xFF4B4F5B),
        statusDot = Color(0xFF81C995),
        danger = Color(0xFFF28B82),
        dangerBg = Color(0x1FF28B82),
        switchCheckedTrack = Color(0xFF8AB4F8),
        switchCheckedThumb = Color(0xFF062E6F),
        switchUncheckedTrack = Color(0xFF2B2E38),
        switchUncheckedThumb = Color(0xFF9AA0A6),
        switchUncheckedBorder = Color(0xFF454957)
    )
} else {
    SheetPalette(
        pageBg = Color(0xFFFFFFFF),
        sheetBg = Color(0xFFF5F7FB),
        cardBg = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE7ECF3),
        tonalChipBg = Color(0xFFEEF3FC),
        iconBadgeBg = Color(0xFFE8F0FE),
        iconTint = Color(0xFF1A73E8),
        accent = Color(0xFF1A73E8),
        onAccent = Color(0xFFFFFFFF),
        primaryText = Color(0xFF1F1F1F),
        secondaryText = Color(0xFF5F6368),
        divider = Color(0xFFECEFF4),
        dragHandle = Color(0xFFC4C9D4),
        statusDot = Color(0xFF1E8E3E),
        danger = Color(0xFFD93025),
        dangerBg = Color(0x14D93025),
        switchCheckedTrack = Color(0xFF1A73E8),
        switchCheckedThumb = Color(0xFFFFFFFF),
        switchUncheckedTrack = Color(0xFFE3E7EE),
        switchUncheckedThumb = Color(0xFF74777F),
        switchUncheckedBorder = Color(0xFFC4C9D4)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientOverlayRoot(
    state: ClientUiState,
    callbacks: ClientOverlayCallbacks
) {
    val palette = remember(state.isDark) { paletteFor(state.isDark) }
    val colorScheme = remember(state.isDark) {
        if (state.isDark) {
            darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                surface = palette.sheetBg,
                onSurface = palette.primaryText,
                surfaceVariant = palette.cardBg,
                onSurfaceVariant = palette.secondaryText,
                outline = palette.cardBorder,
                error = palette.danger
            )
        } else {
            lightColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                surface = palette.sheetBg,
                onSurface = palette.primaryText,
                surfaceVariant = palette.cardBg,
                onSurfaceVariant = palette.secondaryText,
                outline = palette.cardBorder,
                error = palette.danger
            )
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. Native Offline / Load Error Overlay (replaces ugly Chrome default error page)
            AnimatedVisibility(
                visible = state.errorMessage != null,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
                modifier = Modifier.fillMaxSize()
            ) {
                OfflineErrorScreen(
                    palette = palette,
                    message = state.errorMessage.orEmpty(),
                    detail = state.errorDetail,
                    onRetry = callbacks::onRetryFromError,
                    onOpenSettings = callbacks::onOpenSettingsFromError
                )
            }

            // 2. Top 2dp Ultra-Thin Smooth Loading Progress Bar
            TopThinLoadingBar(
                visible = state.isPageLoading,
                progress = state.loadProgress,
                accentColor = palette.accent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            )

            // 3. Refined Material 3 Control Center — Bottom Sheet (3-finger tap / first launch)
            if (state.isControlCenterVisible &&
                state.controlCenterPresentation == ControlCenterPresentation.SHEET
            ) {
                ControlCenterBottomSheet(
                    state = state,
                    palette = palette,
                    callbacks = callbacks
                )
            }

            // 4. Seamless Drill-Down Sub-Page (Settings -> Client Settings >) — zero-flash horizontal push
            AnimatedVisibility(
                visible = state.isControlCenterVisible &&
                    state.controlCenterPresentation == ControlCenterPresentation.SUBPAGE,
                enter = slideInHorizontally(
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> fullWidth }
                ) + fadeIn(tween(150)),
                exit = slideOutHorizontally(
                    animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> fullWidth }
                ) + fadeOut(tween(130)),
                modifier = Modifier.fillMaxSize()
            ) {
                ControlCenterSubPage(
                    state = state,
                    palette = palette,
                    callbacks = callbacks
                )
            }
        }
    }
}

@Composable
private fun TopThinLoadingBar(
    visible: Boolean,
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "loadProgress"
    )
    val animatedAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "loadAlpha"
    )

    if (animatedAlpha > 0.01f) {
        Box(
            modifier = modifier
                .height(2.dp)
                .alpha(animatedAlpha)
                .background(accentColor.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.06f))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.72f),
                                accentColor
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun OfflineErrorScreen(
    palette: SheetPalette,
    message: String,
    detail: String?,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBg)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(palette.iconBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ClientIcons.CloudOff,
                    contentDescription = null,
                    tint = palette.iconTint,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "网络连接中断",
                color = palette.primaryText,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = message.ifBlank { "无法连接到 Antigravity 服务，请检查网络或代理设置后重试。" },
                color = palette.secondaryText,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            if (!detail.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.cardBg,
                    border = BorderStroke(0.5.dp, palette.cardBorder)
                ) {
                    Text(
                        text = detail,
                        color = palette.secondaryText,
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRetry()
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 13.dp),
                modifier = Modifier.fillMaxWidth(0.72f)
            ) {
                Icon(
                    imageVector = ClientIcons.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "重新加载",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenSettings()
                },
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "打开控制中心 / 检查网址",
                    color = palette.secondaryText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlCenterBottomSheet(
    state: ClientUiState,
    palette: SheetPalette,
    callbacks: ClientOverlayCallbacks
) {
    val latestIsFirstLaunch by rememberUpdatedState(state.isFirstLaunch)
    val confirmSheetValueChange = remember {
        { target: SheetValue ->
            !(latestIsFirstLaunch && target == SheetValue.Hidden)
        }
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = confirmSheetValueChange
    )

    val maxSheetBodyHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = {
            if (!state.isFirstLaunch) {
                callbacks.onDismissControlCenter()
            }
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.sheetBg,
        contentColor = palette.primaryText,
        scrimColor = Color.Black.copy(alpha = if (state.isDark) 0.56f else 0.36f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.dragHandle)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetBodyHeight)
                .verticalScroll(
                    state = scrollState,
                    enabled = scrollState.maxValue > 0
                )
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 18.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Antigravity 控制中心",
                        color = palette.primaryText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "三指轻点或从网页设置随时唤出",
                        color = palette.secondaryText,
                        fontSize = 12.sp
                    )
                }

                VersionStatusPill(
                    versionLabel = state.versionLabel,
                    isHealthy = state.errorMessage == null,
                    palette = palette
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            ControlCenterBodyContent(
                state = state,
                palette = palette,
                callbacks = callbacks
            )
        }
    }
}

@Composable
private fun ControlCenterSubPage(
    state: ClientUiState,
    palette: SheetPalette,
    callbacks: ClientOverlayCallbacks
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.sheetBg)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        // Top "< Back" navigation bar matching Antigravity Settings sub-pages (e.g. Give Feedback)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        callbacks.onDismissControlCenter()
                    }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = ClientIcons.ChevronLeft,
                    contentDescription = "Back",
                    tint = palette.secondaryText,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Back",
                    color = palette.secondaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            VersionStatusPill(
                versionLabel = state.versionLabel,
                isHealthy = state.errorMessage == null,
                palette = palette
            )
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = palette.divider
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(top = 18.dp, bottom = 24.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Client Settings",
                    color = palette.primaryText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Antigravity 客户端控制与排障（任意界面也可三指轻点快捷唤出）",
                    color = palette.secondaryText,
                    fontSize = 12.5.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            ControlCenterBodyContent(
                state = state,
                palette = palette,
                callbacks = callbacks
            )
        }
    }
}

@Composable
private fun VersionStatusPill(
    versionLabel: String,
    isHealthy: Boolean,
    palette: SheetPalette
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = palette.cardBg,
        border = BorderStroke(0.5.dp, palette.cardBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isHealthy) palette.statusDot else palette.danger)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = versionLabel,
                color = palette.secondaryText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ControlCenterBodyContent(
    state: ClientUiState,
    palette: SheetPalette,
    callbacks: ClientOverlayCallbacks
) {
    val haptic = LocalHapticFeedback.current
    var advancedExpanded by remember(state.isFirstLaunch, state.initialExpandAdvanced) {
        mutableStateOf(state.isFirstLaunch || state.initialExpandAdvanced)
    }
    var urlInput by remember(state.savedUrl) {
        mutableStateOf(state.savedUrl)
    }
    LaunchedEffect(state.savedUrl) {
        if (urlInput.isBlank() && state.savedUrl.isNotBlank()) {
            urlInput = state.savedUrl
        }
    }

    // Quick Actions Row (2 equal tonal pills)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
                QuickActionPill(
                    icon = ClientIcons.Refresh,
                    label = "刷新页面",
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        callbacks.onReloadPage()
                    }
                )
                QuickActionPill(
                    icon = ClientIcons.SwitchAccount,
                    label = "切换账号",
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        callbacks.onSwitchAccount()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Unified Core Settings Card (20dp grouped surface with hairline dividers)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardBg,
                border = BorderStroke(0.5.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingToggleRow(
                        icon = ClientIcons.Touch,
                        title = "移动端易触控优化",
                        subtitle = "均衡放大高频图标与热区，免刷新生效",
                        checked = state.touchComfortEnabled,
                        palette = palette,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            callbacks.onToggleTouchComfort(it)
                        }
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = palette.divider,
                        modifier = Modifier.padding(start = 62.dp, end = 16.dp)
                    )
                    SettingToggleRow(
                        icon = ClientIcons.Bell,
                        title = "后台保活与系统推送",
                        subtitle = "切后台保持连接，接收任务与审批通知",
                        checked = state.keepAliveEnabled,
                        palette = palette,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            callbacks.onToggleKeepAlive(it)
                        }
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = palette.divider,
                        modifier = Modifier.padding(start = 62.dp, end = 16.dp)
                    )
                    SettingToggleRow(
                        icon = ClientIcons.SparkleShield,
                        title = "智能审批兜底提醒",
                        subtitle = "后台检测到待确认操作或新回复时提醒",
                        checked = state.smartNotifyEnabled,
                        palette = palette,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            callbacks.onToggleSmartNotify(it)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Expandable Advanced & Diagnostics Card
            val chevronRotation by animateFloatAsState(
                targetValue = if (advancedExpanded) 180f else 0f,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "chevronRotation"
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.cardBg,
                border = BorderStroke(0.5.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                advancedExpanded = !advancedExpanded
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.iconBadgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ClientIcons.Tune,
                                contentDescription = null,
                                tint = palette.iconTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "高级设置与排障",
                                color = palette.primaryText,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "网址配置、悬浮通知测试、电池策略与清缓存",
                                color = palette.secondaryText,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = ClientIcons.ChevronDown,
                            contentDescription = null,
                            tint = palette.secondaryText,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(chevronRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = advancedExpanded,
                        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 14.dp)
                        ) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = palette.divider,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            // Session URL section
                            Text(
                                text = "实例网址（Session URL）",
                                color = palette.secondaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                            )

                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                placeholder = {
                                    Text(
                                        text = state.defaultUrl,
                                        color = palette.secondaryText.copy(alpha = 0.65f),
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.cardBorder,
                                    focusedContainerColor = palette.sheetBg,
                                    unfocusedContainerColor = palette.sheetBg,
                                    focusedTextColor = palette.primaryText,
                                    unfocusedTextColor = palette.primaryText,
                                    cursorColor = palette.accent
                                ),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        urlInput = state.defaultUrl
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(0.8.dp, palette.cardBorder),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "填入默认地址",
                                        color = palette.primaryText,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        callbacks.onConnectUrl(urlInput)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accent,
                                        contentColor = palette.onAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "保存并加载",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Diagnostic Tools Row (3 compact tonal buttons)
                            Text(
                                text = "通知与后台排障",
                                color = palette.secondaryText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DiagnosticTile(
                                    icon = ClientIcons.TestBell,
                                    label = "测试通知",
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        callbacks.onTestNotification()
                                    }
                                )
                                DiagnosticTile(
                                    icon = ClientIcons.NotificationSettings,
                                    label = "悬浮设置",
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        callbacks.onOpenFloatingNotifySettings()
                                    }
                                )
                                DiagnosticTile(
                                    icon = ClientIcons.Battery,
                                    label = "电池优化",
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        callbacks.onOpenBatterySettings()
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Restrained danger action: Clear session & re-login
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.dangerBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        callbacks.onClearSessionAndRelogin()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = ClientIcons.Logout,
                                        contentDescription = null,
                                        tint = palette.danger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "清除登录凭证并重新登录",
                                        color = palette.danger,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    palette: SheetPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(palette.iconBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                color = palette.primaryText,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: SheetPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.iconBadgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.primaryText,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = palette.secondaryText,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.switchCheckedThumb,
                checkedTrackColor = palette.switchCheckedTrack,
                uncheckedThumbColor = palette.switchUncheckedThumb,
                uncheckedTrackColor = palette.switchUncheckedTrack,
                uncheckedBorderColor = palette.switchUncheckedBorder
            )
        )
    }
}

@Composable
private fun DiagnosticTile(
    icon: ImageVector,
    label: String,
    palette: SheetPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.tonalChipBg,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.iconTint,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                color = palette.primaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Hand-crafted crisp 24x24 outline Material-style icons (zero extra library bloat).
 */
private object ClientIcons {

    private fun outlineIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private fun ImageVector.Builder.strokePath(pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathBuilder
        )
    }

    val Refresh: ImageVector by lazy {
        outlineIcon("Refresh") {
            strokePath {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.6f, 6.3f)
                moveTo(20f, 4f)
                verticalLineTo(9f)
                horizontalLineTo(15f)
            }
        }
    }

    val SwitchAccount: ImageVector by lazy {
        outlineIcon("SwitchAccount") {
            strokePath {
                // Head
                moveTo(12f, 11f)
                arcTo(3.5f, 3.5f, 0f, true, true, 12f, 4f)
                arcTo(3.5f, 3.5f, 0f, true, true, 12f, 11f)
                // Shoulders
                moveTo(5.5f, 19.5f)
                curveTo(6.2f, 16.3f, 8.8f, 14.5f, 12f, 14.5f)
                curveTo(15.2f, 14.5f, 17.8f, 16.3f, 18.5f, 19.5f)
            }
        }
    }

    val Touch: ImageVector by lazy {
        outlineIcon("Touch") {
            strokePath {
                // Outer tap ripple arc
                moveTo(8f, 7.5f)
                arcTo(4.5f, 4.5f, 0f, false, true, 16f, 7.5f)
                // Finger pointer
                moveTo(12f, 14f)
                verticalLineTo(8f)
                arcTo(1.5f, 1.5f, 0f, false, true, 15f, 8f)
                verticalLineTo(13f)
                lineTo(17.5f, 13.8f)
                curveTo(18.5f, 14.1f, 19f, 15f, 18.8f, 16f)
                lineTo(18f, 19.5f)
                curveTo(17.8f, 20.4f, 17f, 21f, 16f, 21f)
                horizontalLineTo(10.5f)
                curveTo(9.5f, 21f, 8.7f, 20.4f, 8.3f, 19.5f)
                lineTo(6.5f, 15.5f)
                curveTo(6.1f, 14.6f, 6.7f, 13.7f, 7.6f, 13.7f)
                curveTo(8.2f, 13.7f, 8.7f, 14f, 9f, 14.5f)
                lineTo(10f, 16f)
                verticalLineTo(8f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        outlineIcon("Bell") {
            strokePath {
                moveTo(18f, 16f)
                verticalLineTo(10.5f)
                arcTo(6f, 6f, 0f, false, false, 6f, 10.5f)
                verticalLineTo(16f)
                lineTo(4.5f, 18f)
                horizontalLineTo(19.5f)
                close()
                moveTo(10f, 20f)
                arcTo(2f, 2f, 0f, false, false, 14f, 20f)
            }
        }
    }

    val SparkleShield: ImageVector by lazy {
        outlineIcon("SparkleShield") {
            strokePath {
                moveTo(12f, 3f)
                lineTo(19f, 6f)
                verticalLineTo(11.5f)
                curveTo(19f, 16.2f, 16f, 19.8f, 12f, 21f)
                curveTo(8f, 19.8f, 5f, 16.2f, 5f, 11.5f)
                verticalLineTo(6f)
                close()
                moveTo(9.3f, 12.2f)
                lineTo(11.2f, 14.1f)
                lineTo(15f, 10.3f)
            }
        }
    }

    val Tune: ImageVector by lazy {
        outlineIcon("Tune") {
            strokePath {
                moveTo(4f, 7f)
                horizontalLineTo(10f)
                moveTo(14f, 7f)
                horizontalLineTo(20f)
                moveTo(12f, 9f)
                arcTo(2f, 2f, 0f, true, true, 12f, 5f)
                arcTo(2f, 2f, 0f, true, true, 12f, 9f)

                moveTo(4f, 17f)
                horizontalLineTo(14f)
                moveTo(18f, 17f)
                horizontalLineTo(20f)
                moveTo(16f, 19f)
                arcTo(2f, 2f, 0f, true, true, 16f, 15f)
                arcTo(2f, 2f, 0f, true, true, 16f, 19f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        outlineIcon("ChevronDown") {
            strokePath {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        outlineIcon("ChevronLeft") {
            strokePath {
                moveTo(15f, 6f)
                lineTo(9f, 12f)
                lineTo(15f, 18f)
            }
        }
    }

    val TestBell: ImageVector by lazy {
        outlineIcon("TestBell") {
            strokePath {
                moveTo(17f, 15.5f)
                verticalLineTo(10.5f)
                arcTo(5f, 5f, 0f, false, false, 7f, 10.5f)
                verticalLineTo(15.5f)
                lineTo(5.5f, 17.5f)
                horizontalLineTo(18.5f)
                close()
                moveTo(10.2f, 19.5f)
                arcTo(1.8f, 1.8f, 0f, false, false, 13.8f, 19.5f)
                moveTo(19.5f, 5.5f)
                lineTo(20.5f, 7.5f)
                moveTo(4.5f, 5.5f)
                lineTo(3.5f, 7.5f)
            }
        }
    }

    val NotificationSettings: ImageVector by lazy {
        outlineIcon("NotificationSettings") {
            strokePath {
                moveTo(4f, 6.5f)
                curveTo(4f, 5.4f, 4.9f, 4.5f, 6f, 4.5f)
                horizontalLineTo(18f)
                curveTo(19.1f, 4.5f, 20f, 5.4f, 20f, 6.5f)
                verticalLineTo(12.5f)
                curveTo(20f, 13.6f, 19.1f, 14.5f, 18f, 14.5f)
                horizontalLineTo(6f)
                curveTo(4.9f, 14.5f, 4f, 13.6f, 4f, 12.5f)
                close()
                moveTo(8f, 9.5f)
                horizontalLineTo(16f)
                moveTo(8f, 18.5f)
                horizontalLineTo(16f)
            }
        }
    }

    val Battery: ImageVector by lazy {
        outlineIcon("Battery") {
            strokePath {
                moveTo(13f, 3f)
                lineTo(6.5f, 13f)
                horizontalLineTo(12f)
                lineTo(11f, 21f)
                lineTo(17.5f, 11f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Logout: ImageVector by lazy {
        outlineIcon("Logout") {
            strokePath {
                moveTo(10f, 4f)
                horizontalLineTo(6f)
                curveTo(4.9f, 4f, 4f, 4.9f, 4f, 6f)
                verticalLineTo(18f)
                curveTo(4f, 19.1f, 4.9f, 20f, 6f, 20f)
                horizontalLineTo(10f)
                moveTo(15.5f, 8f)
                lineTo(20f, 12f)
                lineTo(15.5f, 16f)
                moveTo(20f, 12f)
                horizontalLineTo(9f)
            }
        }
    }

    val CloudOff: ImageVector by lazy {
        outlineIcon("CloudOff") {
            strokePath {
                moveTo(4f, 4f)
                lineTo(20f, 20f)
                moveTo(9.4f, 6.2f)
                arcTo(5.5f, 5.5f, 0f, false, true, 17.4f, 10.5f)
                horizontalLineTo(18f)
                arcTo(3.5f, 3.5f, 0f, false, true, 20.4f, 16.5f)
                moveTo(16.2f, 17.5f)
                horizontalLineTo(7f)
                arcTo(4f, 4f, 0f, false, true, 6.5f, 9.6f)
            }
        }
    }
}
