package party.maigo.music.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import party.maigo.music.core.designsystem.R

private fun variable(resId: Int, weight: FontWeight) = Font(
    resId = resId,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

/** Sora (titles) and Outfit (everything else), bundled as variable fonts. */
object MaigoFonts {
    val Sora: FontFamily = FontFamily(
        variable(R.font.sora, FontWeight.SemiBold),
        variable(R.font.sora, FontWeight.Bold)
    )
    val Outfit: FontFamily = FontFamily(
        variable(R.font.outfit, FontWeight.Normal),
        variable(R.font.outfit, FontWeight.Medium),
        variable(R.font.outfit, FontWeight.Bold)
    )
}

/**
 * Every role centers its glyphs in a fixed line box without font padding: a fallback font (M PLUS Rounded 1c for
 * Japanese) has other ascent and descent metrics than Outfit and Sora, and would otherwise sit lower in the line.
 */
@Suppress("DEPRECATION")
private fun maigoTextStyle(
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    letterSpacing: TextUnit = TextUnit.Unspecified
) = TextStyle(
    fontFamily = fontFamily,
    fontWeight = fontWeight,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = letterSpacing,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
)

private val TitleLetterSpacing: TextUnit = (-0.2).sp

/**
 * Text roles of the « Design Rules » table. Styles carry no color: components apply the token
 * listed in the table.
 */
@Immutable
data class MaigoTypography(
    val soraFamily: FontFamily = MaigoFonts.Sora,
    val outfitFamily: FontFamily = MaigoFonts.Outfit,
    val displaySmall: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val headlineSmall: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val titleLarge: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = TitleLetterSpacing
    ),
    /** Section header and empty-state title. */
    val titleMedium: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val button: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    val dialogButton: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyLarge: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyMedium: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    val bodySmall: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    /** Filter chip label (selected: weight 500). */
    val chip: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    /** Quick-access tile title. */
    val tileTitle: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    /** Quick-access tile second line (the artists of a track). */
    val tileSubtitle: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    /** Album card title. */
    val cardTitle: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    /** Connectivity banner. */
    val banner: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    /** Tab label. */
    val labelLarge: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    /** Title of a list row and of a menu header. */
    val listTitle: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    /** Count bubble of an active toolbar pill. */
    val toolBadge: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        lineHeight = 14.sp
    ),
    /** Decade tile title. */
    val decadeTitle: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = TitleLetterSpacing
    ),
    /** Settings group header label. */
    val groupLabel: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    /** Account name of the settings header. */
    val accountName: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = TitleLetterSpacing
    ),
    /** Field label inside a row. */
    val labelSmall: TextStyle = maigoTextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)
