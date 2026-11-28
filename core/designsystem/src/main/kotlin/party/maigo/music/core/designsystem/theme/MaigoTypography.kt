package party.maigo.music.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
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

private val TitleLetterSpacing: TextUnit = (-0.2).sp

/**
 * Text roles of the « Design Rules » table. Styles carry no color: components apply the token
 * listed in the table.
 */
@Immutable
data class MaigoTypography(
    val soraFamily: FontFamily = MaigoFonts.Sora,
    val outfitFamily: FontFamily = MaigoFonts.Outfit,
    val displaySmall: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val headlineSmall: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val titleLarge: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Sora,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = TitleLetterSpacing
    ),
    val button: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    val dialogButton: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyLarge: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    val bodySmall: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    /** Tab label. */
    val labelLarge: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    /** Field label inside a row. */
    val labelSmall: TextStyle = TextStyle(
        fontFamily = MaigoFonts.Outfit,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)
