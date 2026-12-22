package com.qingyu.weather.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** 背景/主视觉装饰纹理类型；全部由 Compose Canvas 原创绘制，不使用任何第三方素材。 */
enum class SkinPattern {
    None, Grid, Orbs, Dots, Runes, Bubbles, Ink
}

private data class SkinPalette(
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val onSecondary: Long,
    val background: Long,
    val onBackground: Long,
    val surface: Long,
    val onSurface: Long,
    val surfaceVariant: Long,
    val onSurfaceVariant: Long,
    val outline: Long,
    val error: Long = 0xFFD64545,
    val onError: Long = 0xFFFFFFFF
)

private fun buildScheme(p: SkinPalette, dark: Boolean): ColorScheme {
    val primary = Color(p.primary)
    val background = Color(p.background)
    val surface = Color(p.surface)
    val surfaceVariant = Color(p.surfaceVariant)
    val outline = Color(p.outline)
    val error = Color(p.error)
    val onError = Color(p.onError)
    val secondary = Color(p.secondary)
    val builders = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color(p.onPrimary),
            primaryContainer = Color(p.primaryContainer),
            onPrimaryContainer = Color(p.onPrimaryContainer),
            secondary = secondary,
            onSecondary = Color(p.onSecondary),
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = Color(p.onSurface),
            background = background,
            onBackground = Color(p.onBackground),
            surface = surface,
            onSurface = Color(p.onSurface),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = Color(p.onSurfaceVariant),
            outline = outline,
            outlineVariant = outline.copy(alpha = 0.65f),
            error = error,
            onError = onError,
            surfaceContainer = surface,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surfaceVariant,
            surfaceContainerHighest = surfaceVariant,
            surfaceContainerLowest = background,
            surfaceBright = surfaceVariant,
            surfaceDim = background
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color(p.onPrimary),
            primaryContainer = Color(p.primaryContainer),
            onPrimaryContainer = Color(p.onPrimaryContainer),
            secondary = secondary,
            onSecondary = Color(p.onSecondary),
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = Color(p.onSurface),
            background = background,
            onBackground = Color(p.onBackground),
            surface = surface,
            onSurface = Color(p.onSurface),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = Color(p.onSurfaceVariant),
            outline = outline,
            outlineVariant = outline.copy(alpha = 0.55f),
            error = error,
            onError = onError,
            surfaceContainer = surface,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surfaceVariant,
            surfaceContainerHighest = surfaceVariant,
            surfaceContainerLowest = background,
            surfaceBright = surfaceVariant,
            surfaceDim = background
        )
    }
    return builders
}

/**
 * Android App 内皮肤。11 套主题与桌面端同名、同视觉方向（配色与抽象纹理均为原创，
 * 不使用「塞尔达 / 宝可梦 / 魔兽世界」等 IP 名称、标志或素材），另保留「跟随系统」。
 */
enum class AppSkin(
    val id: String,
    val label: String,
    val description: String,
    val isDark: Boolean,
    val pattern: SkinPattern,
    val patternColor: Color,
    val bgTop: Color,
    val bgBottom: Color,
    private val heroTop: Color,
    private val heroMid: Color,
    private val heroBottom: Color,
    private val palette: SkinPalette
) {
    SYSTEM(
        id = "system",
        label = "跟随系统",
        description = "跟随系统深浅色，自动切换深色玻璃 / 浅色卡片",
        isDark = false,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFFF2F6FB),
        bgBottom = Color(0xFFE6F0FA),
        heroTop = Color(0xFF2A64B4),
        heroMid = Color(0xFF4E97D4),
        heroBottom = Color(0xFF79BCEB),
        palette = SkinPalette(
            0xFF1E6FD9, 0xFFFFFFFF, 0xFFD9E9FF, 0xFF0B3B7A, 0xFF2E9E8F, 0xFFFFFFFF,
            0xFFF2F6FB, 0xFF10233F, 0xFFFFFFFF, 0xFF10233F, 0xFFEDF3FA, 0xFF66768C, 0xFFD6E0EC
        )
    ),
    DARK_GLASS(
        id = "dark_glass",
        label = "深色玻璃",
        description = "深蓝黑玻璃质感，原版夜间风格",
        isDark = true,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFF0A1424),
        bgBottom = Color(0xFF13243B),
        heroTop = Color(0xFF0A1B33),
        heroMid = Color(0xFF1B4A78),
        heroBottom = Color(0xFF3A7CB8),
        palette = SkinPalette(
            0xFF6DB7FF, 0xFF06264A, 0xFF1B3A66, 0xFFD9E9FF, 0xFF6FD1C1, 0xFF05322C,
            0xFF0D1626, 0xFFF2F6FB, 0xFF162235, 0xFFF2F6FB, 0xFF213149, 0xFFA7B6CA, 0xFF344760,
            0xFFFF8A8A, 0xFF3A0A0A
        )
    ),
    LIGHT_CARD(
        id = "light_card",
        label = "浅色卡片",
        description = "明亮清爽浅色卡片，原版日间风格",
        isDark = false,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFFF2F6FB),
        bgBottom = Color(0xFFE6F0FA),
        heroTop = Color(0xFF2A64B4),
        heroMid = Color(0xFF4E97D4),
        heroBottom = Color(0xFF79BCEB),
        palette = SkinPalette(
            0xFF1E6FD9, 0xFFFFFFFF, 0xFFD9E9FF, 0xFF0B3B7A, 0xFF2E9E8F, 0xFFFFFFFF,
            0xFFF2F6FB, 0xFF10233F, 0xFFFFFFFF, 0xFF10233F, 0xFFEDF3FA, 0xFF66768C, 0xFFD6E0EC
        )
    ),
    WARM_SUN(
        id = "warm_sun",
        label = "暖阳橘",
        description = "奶油米色与暖阳橘，温柔明亮",
        isDark = false,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFFFFF8EC),
        bgBottom = Color(0xFFFCE4C4),
        heroTop = Color(0xFFB34A12),
        heroMid = Color(0xFFD06A28),
        heroBottom = Color(0xFFE0863C),
        palette = SkinPalette(
            0xFFD96B1F, 0xFFFFFFFF, 0xFFFFE0BD, 0xFF6B2E08, 0xFFC48B3C, 0xFFFFFFFF,
            0xFFFFF7EA, 0xFF4A2412, 0xFFFFFDF8, 0xFF4A2412, 0xFFFCEBD5, 0xFF8A5A36, 0xFFEBD4B8, 0xFFC0392B
        )
    ),
    DEEP_SEA(
        id = "deep_sea",
        label = "深海蓝",
        description = "静谧深海蓝绿，沉稳清爽",
        isDark = true,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFF061923),
        bgBottom = Color(0xFF0E3343),
        heroTop = Color(0xFF07202E),
        heroMid = Color(0xFF0E4055),
        heroBottom = Color(0xFF1B6A7F),
        palette = SkinPalette(
            0xFF58D4E8, 0xFF03303A, 0xFF13475B, 0xFFD4F6FF, 0xFF3EC7B5, 0xFF00332E,
            0xFF071B27, 0xFFEFFBFF, 0xFF0F2B3A, 0xFFEFFBFF, 0xFF173C4E, 0xFFA8CAD6, 0xFF285267,
            0xFFFF8A8A, 0xFF3A0A0A
        )
    ),
    MINIMAL_GRAY(
        id = "minimal_gray",
        label = "极简灰",
        description = "中性灰白，极简耐看",
        isDark = false,
        pattern = SkinPattern.None,
        patternColor = Color.Transparent,
        bgTop = Color(0xFFF4F5F7),
        bgBottom = Color(0xFFE6E9ED),
        heroTop = Color(0xFF2C323B),
        heroMid = Color(0xFF4A5260),
        heroBottom = Color(0xFF6E7785),
        palette = SkinPalette(
            0xFF374151, 0xFFFFFFFF, 0xFFE5E7EB, 0xFF111827, 0xFF6B7280, 0xFFFFFFFF,
            0xFFF3F4F6, 0xFF111827, 0xFFFFFFFF, 0xFF111827, 0xFFECEFF2, 0xFF6B7280, 0xFFD7DBE0, 0xFFC0392B
        )
    ),
    CYBER_NEON(
        id = "cyber_neon",
        label = "赛博霓虹",
        description = "紫黑霓虹网格，原创赛博风",
        isDark = true,
        pattern = SkinPattern.Grid,
        patternColor = Color(0xFF49F2FF).copy(alpha = 0.22f),
        bgTop = Color(0xFF080416),
        bgBottom = Color(0xFF1B0B33),
        heroTop = Color(0xFF160A36),
        heroMid = Color(0xFF5B157A),
        heroBottom = Color(0xFFA82792),
        palette = SkinPalette(
            0xFF49F2FF, 0xFF051A1F, 0xFF3A1454, 0xFFFFD6FA, 0xFFFF5CE1, 0xFF330A2B,
            0xFF0B071C, 0xFFF7F4FF, 0xFF16102E, 0xFFF7F4FF, 0xFF24183F, 0xFFBBAEE0, 0xFF3B2B63,
            0xFFFF6B8A, 0xFF3A0A12
        )
    ),
    FOREST_ADVENTURE(
        id = "forest_adventure",
        label = "林境冒险",
        description = "深夜森林绿与金色光斑，原创冒险风",
        isDark = true,
        pattern = SkinPattern.Orbs,
        patternColor = Color(0xFFF4CA60).copy(alpha = 0.17f),
        bgTop = Color(0xFF061A13),
        bgBottom = Color(0xFF102E21),
        heroTop = Color(0xFF0A2A1E),
        heroMid = Color(0xFF1B4A32),
        heroBottom = Color(0xFF356B47),
        palette = SkinPalette(
            0xFFF4CA60, 0xFF2A1B00, 0xFF1E4B32, 0xFFF8E7B4, 0xFF78D6A8, 0xFF052E1E,
            0xFF071D16, 0xFFF4FAF1, 0xFF0F2C22, 0xFFF4FAF1, 0xFF173B2D, 0xFFAAC7B4, 0xFF2A5641,
            0xFFFF8A8A, 0xFF3A0A0A
        )
    ),
    SPRITE_PARK(
        id = "sprite_park",
        label = "精灵乐园",
        description = "晴空蓝与奶油黄，原创乐园风",
        isDark = false,
        pattern = SkinPattern.Dots,
        patternColor = Color.White.copy(alpha = 0.55f),
        bgTop = Color(0xFFEAF8FF),
        bgBottom = Color(0xFFFFF4D8),
        heroTop = Color(0xFF2C6FB8),
        heroMid = Color(0xFF4F9AD9),
        heroBottom = Color(0xFF75BCE8),
        palette = SkinPalette(
            0xFFE8485C, 0xFFFFFFFF, 0xFFFFE0E4, 0xFF6B1020, 0xFF2E9BD6, 0xFFFFFFFF,
            0xFFEAF8FF, 0xFF1A365E, 0xFFFFFFFF, 0xFF1A365E, 0xFFDDEFFB, 0xFF5E7696, 0xFFCCE2F4
        )
    ),
    EPIC_RUNE(
        id = "epic_rune",
        label = "史诗符文",
        description = "暗铜棕与金色符文，原创史诗风",
        isDark = true,
        pattern = SkinPattern.Runes,
        patternColor = Color(0xFFFFB048).copy(alpha = 0.20f),
        bgTop = Color(0xFF120D09),
        bgBottom = Color(0xFF2B1B10),
        heroTop = Color(0xFF1B120C),
        heroMid = Color(0xFF3D2412),
        heroBottom = Color(0xFF6B3E1C),
        palette = SkinPalette(
            0xFFFFB048, 0xFF2B1700, 0xFF4A3118, 0xFFFFE2B8, 0xFFD6A654, 0xFF2E1C00,
            0xFF140F0B, 0xFFFCF0DE, 0xFF211812, 0xFFFCF0DE, 0xFF2E2218, 0xFFD0B694, 0xFF4E3A26,
            0xFFFF8A8A, 0xFF3A0A0A
        )
    ),
    PASTEL_GIRL(
        id = "pastel_girl",
        label = "粉彩少女",
        description = "粉紫渐变与柔光气泡，原创少女风",
        isDark = false,
        pattern = SkinPattern.Bubbles,
        patternColor = Color(0xFFFF7EC0).copy(alpha = 0.30f),
        bgTop = Color(0xFFFFF1F8),
        bgBottom = Color(0xFFF2E9FF),
        heroTop = Color(0xFF8E3F80),
        heroMid = Color(0xFFB65A9D),
        heroBottom = Color(0xFFD27DB7),
        palette = SkinPalette(
            0xFFE85BA8, 0xFFFFFFFF, 0xFFFFD9EC, 0xFF641B45, 0xFF9A7BE0, 0xFFFFFFFF,
            0xFFFFF1F7, 0xFF5C345E, 0xFFFFFFFF, 0xFF5C345E, 0xFFFCE4F3, 0xFF956B9A, 0xFFF2D2E5
        )
    ),
    CELADON(
        id = "celadon",
        label = "国风青瓷",
        description = "宣纸米白与青瓷水墨，原创国风",
        isDark = false,
        pattern = SkinPattern.Ink,
        patternColor = Color(0xFF3C806C).copy(alpha = 0.20f),
        bgTop = Color(0xFFF6F1E4),
        bgBottom = Color(0xFFE5EFE4),
        heroTop = Color(0xFF2F6658),
        heroMid = Color(0xFF4F8A77),
        heroBottom = Color(0xFF78A995),
        palette = SkinPalette(
            0xFF3C806C, 0xFFFFFFFF, 0xFFD2E6DC, 0xFF17392E, 0xFF8C9C78, 0xFFFFFFFF,
            0xFFF6F1E4, 0xFF2A2E28, 0xFFFFFDF6, 0xFF2A2E28, 0xFFE4EEE2, 0xFF6C7464, 0xFFD6E0D0, 0xFFB7473A
        )
    );

    val scheme: ColorScheme = buildScheme(palette, isDark)
    val heroColors: List<Color> = listOf(heroTop, heroMid, heroBottom)

    /** 首页主视觉渐变：按皮肤区分；夜间略压暗，保持白色文字与图标可读。 */
    fun heroGradient(isNight: Boolean): List<Color> {
        if (!isNight) return heroColors
        return heroColors.map { Color(it.red * 0.78f, it.green * 0.78f, it.blue * 0.78f, 1f) }
    }

    companion object {
        fun fromId(id: String?): AppSkin = entries.firstOrNull { it.id == id } ?: SYSTEM

        /** 把「跟随系统」解析为具体的深色玻璃 / 浅色卡片，其余皮肤保持不变。 */
        fun resolve(id: String?, systemDark: Boolean): AppSkin {
            val selected = fromId(id)
            return if (selected == SYSTEM) {
                if (systemDark) DARK_GLASS else LIGHT_CARD
            } else {
                selected
            }
        }

        /** 皮肤对应的旧版深浅模式，写入旧 key 以兼容降级。 */
        fun legacyThemeMode(id: String?): String {
            val skin = fromId(id)
            return when {
                skin == SYSTEM -> "system"
                skin.isDark -> "dark"
                else -> "light"
            }
        }
    }
}