package fr.motorsim.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import fr.motorsim.model.VehicleLoader
import fr.motorsim.model.VehicleSpec

/** Catalogue : chaque sous-dossier de assets/vehicles/ contenant un vehicle.json est un véhicule. */
object VehicleRepository {
    private var cache: List<VehicleSpec>? = null
    private val order = listOf("atmo", "turbo", "quotidien")

    fun all(ctx: Context): List<VehicleSpec> {
        cache?.let { return it }
        val am = ctx.assets
        val ids = (am.list("vehicles") ?: emptyArray()).map { it.substringBefore('/') }.distinct()
        val list = ids.mapNotNull { id ->
            try {
                val txt = am.open("vehicles/$id/vehicle.json").bufferedReader().use { it.readText() }
                VehicleLoader.parse(id, txt)
            } catch (e: Exception) { android.util.Log.e("MotorSim", "Véhicule $id invalide", e); null }
        }.sortedWith(compareBy({ order.indexOf(it.category).let { i -> if (i < 0) 9 else i } }, { it.brand }, { it.model }))
        cache = list
        return list
    }

    fun byId(ctx: Context, id: String) = all(ctx).first { it.id == id }

    fun photo(ctx: Context, v: VehicleSpec, maxW: Int): Bitmap? {
        if (v.photo.isEmpty()) return null
        return try {
            ctx.assets.open("vehicles/${v.id}/${v.photo}").use { s ->
                val o = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                val b = BitmapFactory.decodeStream(s, null, o) ?: return null
                if (b.width > maxW) Bitmap.createScaledBitmap(b, maxW, b.height * maxW / b.width, true) else b
            }
        } catch (e: Exception) { null }
    }

    fun samplesManifest(ctx: Context, v: VehicleSpec): String? = try {
        ctx.assets.open("vehicles/${v.id}/audio/samples.json").bufferedReader().use { it.readText() }
    } catch (e: Exception) { null }
}
