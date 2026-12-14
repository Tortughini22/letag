package fr.motorsim.ui.cluster

import android.content.res.AssetManager
import android.graphics.Typeface

/**
 * Polices libres (SIL Open Font License, voir assets/fonts/OFL.txt) choisies pour approcher
 * les familles typographiques des combinés réels — ce ne sont PAS les polices propriétaires des constructeurs :
 *  - DIN (VW, BMW, Audi, Mercedes, Porsche) → Barlow / Barlow Condensed
 *  - Eurostile (Ferrari, Lancia années 1980-90) → Michroma
 *  - Futura (Fiat 500, smart) → Jost
 *  - grotesques étroites américaines (Viper, Mustang) → Oswald / Teko
 *  - lettrages japonais carrés (Honda, Nissan, Mazda) → Rajdhani / Chakra Petch / Saira
 *  - italiques sportives → Exo 2 Italic ; Alfa Romeo → Titillium ; Citroën → Archivo Narrow
 * Repli sur les polices système si les fichiers ne sont pas chargés (tests sans contexte).
 */
object Fonts {
    var din: Typeface = Kit.medium; private set
    var dinCond: Typeface = Kit.condensed; private set
    var dinCondBold: Typeface = Kit.condensedBold; private set
    var dinLight: Typeface = Kit.light; private set
    var euro: Typeface = Kit.medium; private set
    var futura: Typeface = Kit.medium; private set
    var oswald: Typeface = Kit.condensedBold; private set
    var teko: Typeface = Kit.condensed; private set
    var rajdhani: Typeface = Kit.medium; private set
    var chakra: Typeface = Kit.medium; private set
    var saira: Typeface = Kit.condensed; private set
    var exoItalic: Typeface = Typeface.create(Kit.medium, Typeface.ITALIC); private set
    var titillium: Typeface = Kit.medium; private set
    var archivo: Typeface = Kit.condensed; private set
    var lcd: Typeface = Kit.mono; private set
    var loaded = false; private set

    fun init(am: AssetManager) {
        if (loaded) return
        fun f(n: String, fb: Typeface) = try { Typeface.createFromAsset(am, "fonts/$n.ttf") } catch (e: Exception) { fb }
        din = f("Barlow-Medium", din)
        dinCond = f("BarlowCondensed-Medium", dinCond)
        dinCondBold = f("BarlowCondensed-SemiBold", dinCondBold)
        dinLight = f("BarlowCondensed-Light", dinLight)
        euro = f("Michroma-Regular", euro)
        futura = f("Jost", futura)
        oswald = f("Oswald", oswald)
        teko = f("Teko", teko)
        rajdhani = f("Rajdhani-SemiBold", rajdhani)
        chakra = f("ChakraPetch-Medium", chakra)
        saira = f("SairaCondensed-Medium", saira)
        exoItalic = f("Exo2-Italic", exoItalic)
        titillium = f("TitilliumWeb-SemiBold", titillium)
        archivo = f("ArchivoNarrow", archivo)
        lcd = f("ShareTechMono-Regular", lcd)
        loaded = true
    }
}
