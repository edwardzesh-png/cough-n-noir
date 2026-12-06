package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

data class ChromePalette(
    val id: String,
    val title: String,
    val topHalfColor: Color,
    val bottomLeftColor: Color,
    val bottomRightColor: Color,
    val lightColorScheme: ColorScheme,
    val darkColorScheme: ColorScheme
)

object ChromePalettes {
    private fun splitScheme(
        lp: Long, ls: Long, lt: Long, lbg: Long, lc: Long, lo: Long,
        dp: Long, ds: Long, dt: Long, dbg: Long, dsf: Long, dv: Long = 0xFF35373BL
    ): Pair<ColorScheme, ColorScheme> {
        val light = lightColorScheme(
            primary = Color(lp),
            onPrimary = Color.White,
            primaryContainer = Color(lc),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = Color(ls),
            onSecondary = Color.White,
            secondaryContainer = Color(lc),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = Color(lt),
            background = Color(lbg),
            onBackground = Color(0xFF1E2024),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1E2024),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(lc),
            surfaceContainerHighest = Color(lc),
            surfaceVariant = Color(lc),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(lo),
            outlineVariant = Color(lo).copy(alpha = 0.45f)
        )
        val dark = darkColorScheme(
            primary = Color(dp),
            onPrimary = Color(0xFF1E2024),
            primaryContainer = Color(dv),
            onPrimaryContainer = Color(0xFFE8EAED),
            secondary = Color(ds),
            onSecondary = Color(0xFF1E2024),
            secondaryContainer = Color(dv),
            onSecondaryContainer = Color(0xFFE8EAED),
            tertiary = Color(dt),
            background = Color(dbg),
            onBackground = Color(0xFFE8EAED),
            surface = Color(dsf),
            onSurface = Color(0xFFE8EAED),
            surfaceContainer = Color(dsf),
            surfaceContainerHigh = Color(dv),
            surfaceContainerHighest = Color(dv),
            surfaceVariant = Color(dv),
            onSurfaceVariant = Color(0xFF9AA0A6),
            outline = Color(dp),
            outlineVariant = Color(dp).copy(alpha = 0.45f)
        )
        return light to dark
    }

    val all: List<ChromePalette> = listOf(
        make("classic_blue", "Классический синий", 0xFFD2E3FC, 0xFF1A73E8, 0xFF8AB4F8,
            0xFF1A73E8, 0xFF185ABC, 0xFF8AB4F8, 0xFFF8FAFD, 0xFFE8F0FE, 0xFF1A73E8,
            0xFF8AB4F8, 0xFFAECBFA, 0xFF669DF6, 0xFF202226, 0xFF282B30),
        make("royal_cerulean", "Королевский лазурный", 0xFFD3E3FD, 0xFF0B57D0, 0xFF7CA0F2,
            0xFF0B57D0, 0xFF0842A0, 0xFF7CA0F2, 0xFFF7F9FE, 0xFFE3EDFD, 0xFF0B57D0,
            0xFFA8C7FA, 0xFF7CA0F2, 0xFF4C8DF6, 0xFF1F2228, 0xFF272B33),
        make("deep_cobalt", "Глубокий кобальт", 0xFFD3E2FD, 0xFF174EA6, 0xFFAECBFA,
            0xFF174EA6, 0xFF1A73E8, 0xFFAECBFA, 0xFFF6F8FD, 0xFFE1EBFD, 0xFF174EA6,
            0xFFAECBFA, 0xFF8AB4F8, 0xFF5A95F5, 0xFF20232A, 0xFF282C35),
        make("navy_denim", "Морской деним", 0xFFD2E3FC, 0xFF283593, 0xFF9FA8DA,
            0xFF283593, 0xFF3949AB, 0xFF9FA8DA, 0xFFF6F7FC, 0xFFE8EAF6, 0xFF283593,
            0xFF9FA8DA, 0xFFC5CAE9, 0xFF7986CB, 0xFF212229, 0xFF2A2B34),
        make("cool_steel", "Холодная сталь", 0xFFE1E7EE, 0xFF455A64, 0xFF90A4AE,
            0xFF455A64, 0xFF607D8B, 0xFF90A4AE, 0xFFF7F9FA, 0xFFECEFF1, 0xFF455A64,
            0xFFB0BEC5, 0xFF90A4AE, 0xFF78909C, 0xFF222426, 0xFF2B2E31),
        make("pale_mint", "Бледная мята", 0xFFD1F2EB, 0xFF0D7A68, 0xFF76D7C4,
            0xFF0D7A68, 0xFF10B981, 0xFF34D399, 0xFFF4FAF6, 0xFFE7F7EE, 0xFF10B981,
            0xFF6EE7B7, 0xFF34D399, 0xFFA7F3D0, 0xFF1E2422, 0xFF272F2C, 0xFF323D39),
        make("fresh_lime", "Весенний лайм", 0xFFE8F8D5, 0xFF2E7D32, 0xFFA5D6A7,
            0xFF2E7D32, 0xFF43A047, 0xFFA5D6A7, 0xFFF6FAF2, 0xFFE8F5E9, 0xFF2E7D32,
            0xFFA5D6A7, 0xFF81C784, 0xFF66BB6A, 0xFF202420, 0xFF282E28),
        make("sage_olive", "Шалфей и олива", 0xFFE9EFE6, 0xFF556B2F, 0xFFC5D5C5,
            0xFF556B2F, 0xFF6B8E23, 0xFFC5D5C5, 0xFFF7FAF6, 0xFFEBF0E8, 0xFF556B2F,
            0xFFC5D5C5, 0xFFA9BFA9, 0xFF8FA98F, 0xFF222421, 0xFF2B2E2A),
        make("warm_ochre", "Золотистая охра", 0xFFFEF7D6, 0xFFB26A00, 0xFFFDD663,
            0xFFB26A00, 0xFFE37400, 0xFFFDD663, 0xFFFCFAF4, 0xFFFEF7D6, 0xFFB26A00,
            0xFFFDD663, 0xFFFEE180, 0xFFFBC02D, 0xFF25231F, 0xFF2E2B25),
        make("terracotta_peach", "Терракота и персик", 0xFFFCECE0, 0xFFA85324, 0xFFF8B68E,
            0xFFA85324, 0xFFD97706, 0xFFF8B68E, 0xFFFAF6F2, 0xFFFCECE0, 0xFFA85324,
            0xFFF8B68E, 0xFFFDBA74, 0xFFFB923C, 0xFF252220, 0xFF2F2A27),
        make("sand_taupe", "Тёплый песок", 0xFFF5ECE5, 0xFF6D4C41, 0xFFD7CCC8,
            0xFF6D4C41, 0xFF8D6E63, 0xFFD7CCC8, 0xFFFAF7F5, 0xFFEFEBE9, 0xFF6D4C41,
            0xFFD7CCC8, 0xFFBCAAA4, 0xFFA1887F, 0xFF242221, 0xFF2D2B29),
        make("blush_rose", "Нежная роза", 0xFFFCE8E6, 0xFFC2185B, 0xFFF8BBD0,
            0xFFC2185B, 0xFFE91E63, 0xFFF8BBD0, 0xFFFAF5F6, 0xFFFCE4EC, 0xFFC2185B,
            0xFFF8BBD0, 0xFFF48FB1, 0xFFEC407A, 0xFF252123, 0xFF2E282B),
        make("dusty_mauve", "Пыльный мокко", 0xFFF3E5F5, 0xFF5C5470, 0xFFDBD8E3,
            0xFF5C5470, 0xFF352F44, 0xFFDBD8E3, 0xFFF9F7FA, 0xFFF2EFF5, 0xFF5C5470,
            0xFFDBD8E3, 0xFFB9B4C7, 0xFF8F8A9E, 0xFF232226, 0xFF2B2A2F),
        make("plum_lilac", "Слива и сирень", 0xFFF3E8FD, 0xFF7B1FA2, 0xFFCE93D8,
            0xFF7B1FA2, 0xFF8E24AA, 0xFFCE93D8, 0xFFF9F5FC, 0xFFF3E5F5, 0xFF7B1FA2,
            0xFFCE93D8, 0xFFBA68C8, 0xFFAB47BC, 0xFF242126, 0xFF2D2930),
        make("royal_violet", "Королевский фиолетовый", 0xFFEDE7F6, 0xFF512DA8, 0xFFB39DDB,
            0xFF512DA8, 0xFF5E35B1, 0xFFB39DDB, 0xFFF8F6FB, 0xFFEDE7F6, 0xFF512DA8,
            0xFFB39DDB, 0xFF9575CD, 0xFF7E57C2, 0xFF232127, 0xFF2B2931),
        make("custom_accent", "Студийный авторский", 0xFFD0E7DF, 0xFF10B981, 0xFFFDBA74,
            0xFF059669, 0xFFF97316, 0xFF34D399, 0xFFF4FAF6, 0xFFE7F7EE, 0xFF10B981,
            0xFF34D399, 0xFFFDBA74, 0xFF6EE7B7, 0xFF1E2422, 0xFF272F2C, 0xFF323D39)
    )

    private fun make(
        id: String, title: String, top: Long, bl: Long, br: Long,
        lp: Long, ls: Long, lt: Long, lbg: Long, lc: Long, lo: Long,
        dp: Long, ds: Long, dt: Long, dbg: Long, dsf: Long, dv: Long = 0xFF35373BL
    ): ChromePalette {
        val (light, dark) = splitScheme(lp, ls, lt, lbg, lc, lo, dp, ds, dt, dbg, dsf, dv)
        return ChromePalette(id, title, Color(top), Color(bl), Color(br), light, dark)
    }

    fun byId(id: String?): ChromePalette? = if (id.isNullOrBlank()) null else all.firstOrNull { it.id == id }
}
