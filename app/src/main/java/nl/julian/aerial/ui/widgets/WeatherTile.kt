package nl.julian.aerial.ui.widgets

import androidx.compose.ui.graphics.Color
import nl.julian.aerial.data.Sky
import nl.julian.aerial.data.Weather
import nl.julian.aerial.theme.Symbols

internal fun skyIcon(w: Weather) = when (w.sky) {
    Sky.Clear -> if (w.isDay) Symbols.Sun else Symbols.Moon
    Sky.PartlyCloudy -> if (w.isDay) Symbols.PartlyCloudy else Symbols.Cloud
    Sky.Cloudy -> Symbols.Cloud
    Sky.Fog -> Symbols.Fog
    Sky.Rain -> Symbols.Rain
    Sky.Snow -> Symbols.Snow
    Sky.Storm -> Symbols.Storm
}

/** A colour per sky, like a weather app: amber sun, pale moon, blue rain, white clouds. */
internal fun skyTint(w: Weather): Color = when (w.sky) {
    Sky.Clear -> if (w.isDay) Color(0xFFFFC94D) else Color(0xFFE6E3FF)
    Sky.PartlyCloudy -> if (w.isDay) Color(0xFFFFD873) else Color(0xFFE8ECF5)
    Sky.Rain, Sky.Storm -> Color(0xFF9CCBFF)
    Sky.Snow -> Color(0xFFE3F1FF)
    Sky.Cloudy, Sky.Fog -> Color(0xFFE8ECF5)
}
