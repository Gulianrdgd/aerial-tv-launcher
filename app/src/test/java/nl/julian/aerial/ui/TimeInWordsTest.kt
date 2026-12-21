package nl.julian.aerial.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeInWordsTest {
    @Test
    fun german() {
        assertEquals("ein Uhr", timeInGerman(13, 0))
        assertEquals("fünf nach eins", timeInGerman(1, 5))
        assertEquals("zwanzig nach sieben", timeInGerman(7, 20))
        assertEquals("halb acht", timeInGerman(19, 30))
        assertEquals("fünf vor zwölf", timeInGerman(23, 55))
        assertEquals("zwölf Uhr", timeInGerman(23, 58))
    }

    @Test
    fun french() {
        assertEquals("sept heures et demie", timeInFrench(7, 30))
        assertEquals("midi et demi", timeInFrench(12, 30))
        assertEquals("minuit moins le quart", timeInFrench(23, 45))
        assertEquals("une heure", timeInFrench(12, 59))
    }

    @Test
    fun spanish() {
        assertEquals("la una y cuarto", timeInSpanish(13, 15))
        assertEquals("la una menos veinte", timeInSpanish(12, 40))
        assertEquals("las doce en punto", timeInSpanish(23, 58))
    }

    @Test
    fun italian() {
        assertEquals("l'una e mezza", timeInItalian(13, 30))
        assertEquals("le sette e trentacinque", timeInItalian(7, 35))
        assertEquals("le otto meno un quarto", timeInItalian(7, 45))
    }

    @Test
    fun portuguese() {
        assertEquals("uma hora", timeInPortuguese(13, 0))
        assertEquals("sete e meia", timeInPortuguese(7, 30))
        assertEquals("dez para a uma", timeInPortuguese(12, 50))
        assertEquals("quinze para as oito", timeInPortuguese(19, 45))
    }
}
