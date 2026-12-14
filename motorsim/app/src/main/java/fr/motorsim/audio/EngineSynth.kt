package fr.motorsim.audio

import fr.motorsim.model.SoundSpec
import fr.motorsim.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Paramètres moteur transmis au synthétiseur à chaque bloc audio. */
class SynthParams {
    var rpm = 0f
    var load = 0f
    var running = false
    var fuelCut = false
    var cranking = false
    var boost = 0f
    var throttle = 0f
    var speed = 0f          // m/s
    var gearRatio = 0f      // rapport total engagé (0 = point mort / débrayé)
    var locked = false
    var warm = 1f
    fun copyFrom(o: SynthParams) {
        rpm = o.rpm; load = o.load; running = o.running; fuelCut = o.fuelCut; cranking = o.cranking; boost = o.boost
        throttle = o.throttle; speed = o.speed; gearRatio = o.gearRatio; locked = o.locked; warm = o.warm
    }
}

/**
 * Synthèse physique du son moteur — ce n'est PAS un échantillon accéléré.
 *
 * Chaque combustion déclenche une impulsion de pression d'échappement, au moment exact donné par
 * l'ordre d'allumage et les angles du vilebrequin du vrai moteur, envoyée dans la ligne d'échappement
 * de son banc (gauche/droite) avec les retards des collecteurs (longueurs inégales du boxer Subaru,
 * V8 à vilebrequin croisé, etc.). Les lignes sont modélisées par des guides d'onde (filtres en peigne),
 * puis par les résonances fixes du silencieux et de la caisse : le timbre évolue donc naturellement
 * avec le régime au lieu d'être simplement transposé. S'y ajoutent l'admission, la distribution,
 * le cliquetis diesel, le turbo (sifflement, soupape de décharge), les pétarades, le démarreur,
 * le sifflement de boîte et les bruits de roulement.
 */
class EngineSynth(private val v: VehicleSpec, private val sr: Int) {
    private val s: SoundSpec = v.sound
    private val e = v.engine
    private val nEv = s.firingAngles.size
    private val order: IntArray = (0 until nEv).sortedBy { s.firingAngles[it] }.toIntArray()
    private val angles = FloatArray(nEv) { s.firingAngles[order[it]] }
    private val noise = Noise(v.id.hashCode() or 1)
    private val noise2 = Noise(0x2F6E2B1)

    var interior = false
    /** Mis à 0 quand des enregistrements réels remplacent la synthèse de l'échappement. */
    var exhaustGain = 1f
    /** Valve d'échappement pilotée par le mode (0 fermée … 1 ouverte, -1 = sans valve pilotée). */
    var valve = -1f
    private var valveGain = 1f

    // ---- impulsions ----
    private val maxP = 40
    private val pT = FloatArray(maxP); private val pLen = FloatArray(maxP); private val pAmp = FloatArray(maxP)
    private val pDelay = FloatArray(maxP); private val pBank = IntArray(maxP); private val pNoise = FloatArray(maxP)
    private val pOn = BooleanArray(maxP)
    private val shape = FloatArray(513)

    // ---- angle ----
    private var absAngle = 0.0
    private var base = 0.0
    private var nextIdx = 0

    // ---- échappement ----
    private val delL = Delay(4096); private val delR = Delay(4096)
    private val dL = (s.pipeLenL * 2f / 343f * sr).coerceIn(20f, 4000f)
    private val dR = (s.pipeLenR * 2f / 343f * sr).coerceIn(20f, 4000f)
    private val loopLpL = OnePole().setCutoff(sr, 2200f); private val loopLpR = OnePole().setCutoff(sr, 2200f)
    private val formL = s.formants.take(3).map { Biquad().peaking(sr, it[0], it[1], it[2]) }.toTypedArray()
    private val formR = s.formants.take(3).map { Biquad().peaking(sr, it[0] * 1.03f, it[1], it[2]) }.toTypedArray()
    private val shelfL = Biquad().lowshelf(sr, 160f, (s.bass - 0.5f) * 14f)
    private val shelfR = Biquad().lowshelf(sr, 160f, (s.bass - 0.5f) * 14f)
    private val lpL = Biquad(); private val lpR = Biquad()
    private val lp2L = Biquad(); private val lp2R = Biquad()
    private val dcL = Biquad().highpass(sr, 28f); private val dcR = Biquad().highpass(sr, 28f)
    private val boomL = Biquad(); private val boomR = Biquad()

    // ---- couches ----
    private val intakeBp = Biquad(); private val intakeHonk = Biquad().bandpass(sr, 170f, 3f)
    private val intakeEnv = OnePole().setCutoff(sr, 60f)
    private val mechHp = Biquad().highpass(sr, 4500f)
    private var tickEnv = 0f
    private val knock1 = Biquad().bandpass(sr, 1850f, 9f); private val knock2 = Biquad().bandpass(sr, 3300f, 11f)
    private val knock3 = Biquad().bandpass(sr, 950f, 6f)
    private var knockImp = 0f
    private var turboPh = 0.0; private var turboSpeed = 0f
    private val hissBp = Biquad()
    private var bovEnv = 0f; private var bovKind = 0
    private val bovBp = Biquad(); private var flutterPh = 0f
    private var thrHist = 0f; private var thrPeak = 0f; private var thrPeakAge = 0f
    private var popArm = 0f
    private val bangEnv = FloatArray(4); private val bangAmp = FloatArray(4); private val bangDecay = FloatArray(4)
    private val bangLp = Biquad().lowpass(sr, 2600f, 0.9f); private var bangThumpPh = 0f
    private var starterPh = 0.0; private val starterLp = Biquad().lowpass(sr, 1400f, 1.2f)
    private var whinePh = 0.0; private var gearPh = 0.0
    private val windLp = Biquad().lowpass(sr, 380f); private val roadBp = Biquad().bandpass(sr, 700f, 1.2f)
    private var rotaryBuzz = Biquad().bandpass(sr, 2400f, 2f)

    private val sLoad = OnePole().setCutoff(sr, 25f)
    private val sThr = OnePole().setCutoff(sr, 30f)
    private val sCrank = OnePole().setCutoff(sr, 12f)
    private val sSpeed = OnePole().setCutoff(sr, 5f)

    /** Pétarades déclenchées sur ordre (coupure d'allumage aux passages de rapports). */
    /** Multiplicateur des pétarades et claquements selon le mode (valves, cartographie d'allumage). */
    var crackle = 1f
    fun crack(intensity: Float) { if (s.shiftCrack > 0f && crackle > 0f) bang(s.shiftCrack * crackle.coerceAtMost(1.5f) * intensity * (0.8f + 0.4f * noise.next())) }

    private val cylNorm = 1f / sqrt(max(1f, nEv / 4f))

    init {
        // impulsion de pression : front raide, décroissance, puis dépression (intégrale nulle)
        val a = 0.16
        var sum = 0.0; var sumNeg = 0.0
        val tmp = DoubleArray(513)
        for (i in 0..512) {
            val x = i / 512.0
            val g = (x / a) * exp(1 - x / a)
            val w = 0.5 * (1 + kotlin.math.cos(PI * x))
            tmp[i] = g * w
            sum += tmp[i]
            sumNeg += sin(PI * x).pow(2)
        }
        val c = sum / sumNeg * 0.8
        for (i in 0..512) shape[i] = (tmp[i] - c * sin(PI * i / 512.0).pow(2)).toFloat()
        nextIdx = 0
        boomL.peaking(sr, s.cabinBoomHz, 1.6f, 7f); boomR.peaking(sr, s.cabinBoomHz, 1.6f, 7f)
    }

    private fun spawn(amp: Float, lenSamples: Float, delay: Float, bank: Int, noiseAmt: Float) {
        for (i in 0 until maxP) if (!pOn[i]) {
            pOn[i] = true; pT[i] = 0f; pLen[i] = lenSamples; pAmp[i] = amp; pDelay[i] = delay; pBank[i] = bank; pNoise[i] = noiseAmt
            return
        }
    }

    private fun bang(a: Float) {
        var k = 0
        for (i in 1 until 4) if (bangEnv[i] < bangEnv[k]) k = i
        bangEnv[k] = 1f; bangAmp[k] = a; bangDecay[k] = exp(-1f / (sr * (0.025f + 0.05f * abs(noise.next()))))
    }

    private fun onEvent(k: Int, p: SynthParams, load: Float) {
        val idx = order[k]
        val rpm = max(p.rpm, 30f)
        val fire = p.running && !p.fuelCut
        val cold = 1f - p.warm
        var amp: Float
        var nAmt: Float
        if (fire) {
            amp = 0.28f + 0.72f * load.pow(0.65f)
            val rough = s.roughness * (1f + cold * 1.5f) * (if (rpm < e.idleRpm * 1.3f) 1.6f else 1f)
            amp *= (1f + rough * noise.next()).coerceAtLeast(0.2f)
            nAmt = 0.18f + 0.55f * load * (0.4f + s.brightness)
            if (s.diesel > 0f) {
                knockImp += s.diesel * (0.5f + 0.9f * cold) * (1.05f - 0.6f * load) * (0.75f + 0.5f * abs(noise.next()))
            }
            popArm = max(0f, popArm - 0.02f)
        } else {
            // pompage / compression sans combustion (frein moteur, démarreur, coupure d'injection)
            amp = if (p.cranking) 0.22f else 0.09f + 0.05f * (rpm / e.limiterRpm)
            nAmt = 0.35f
            if (p.running && s.pops > 0f && rpm > 2200f && popArm > 0f) {
                val prob = s.pops * 0.16f * (rpm / e.limiterRpm) * popArm * crackle
                if (abs(noise2.next()) < prob) bang(s.pops * (0.5f + 0.7f * abs(noise2.next())))
            }
        }
        amp *= s.cylGains[idx]
        if (s.rotary) { nAmt += 0.3f }
        val widthDeg = s.pulseWidthDeg * (if (s.rotary) 0.75f else 1f)
        val len = (widthDeg / (rpm * 6f) * sr).coerceIn(sr * 0.0011f, sr * 0.045f)
        val delay = s.delaysMs[idx] * sr / 1000f
        spawn(amp, len, delay, if (s.banks[idx] == 'R') 1 else 0, nAmt)
        tickEnv = 1f
    }

    private var vtecMix = 0f

    /**
     * Calcule [frames] échantillons stéréo entrelacés dans [out] (additionnés),
     * en interpolant le régime de [p0] à [p1].
     */
    fun render(out: FloatArray, frames: Int, p0: SynthParams, p1: SynthParams) {
        // coefficients dépendant de l'état (mis à jour par bloc)
        val loadB = p1.load
        val vtec = if (s.vtecRpm > 0f && p1.rpm > s.vtecRpm && p1.throttle > 0.5f) 1f else 0f
        vtecMix += (vtec - vtecMix) * 0.25f
        val bright = (650f + s.brightness * (1f + 0.5f * vtecMix) * 5200f) * (0.62f + 0.65f * loadB) * (if (e.turbo) 0.82f else 1f) * (if (interior) 0.42f else 1f) *
                (0.8f + 0.4f * min(1f, p1.rpm / e.limiterRpm))
        // valve ouverte : silencieux court-circuité, échappement plus fort et plus riche en aigus
        valveGain = if (valve < 0f) 1f else if (interior) 0.86f + 0.24f * valve else 0.7f + 0.48f * valve
        val vb = if (valve < 0f) 1f else 0.85f + 0.3f * valve
        lpL.lowpass(sr, bright * vb, 0.75f); lpR.lowpass(sr, bright * vb * 1.05f, 0.75f)
        val c2 = if (interior) 4200f else 11000f
        lp2L.lowpass(sr, c2); lp2R.lowpass(sr, c2)
        intakeBp.bandpass(sr, 250f + p1.rpm * 0.32f, 0.9f)
        hissBp.bandpass(sr, (s.turboFreqLo + (s.turboFreqHi - s.turboFreqLo) * turboSpeed) * 0.55f, 1.6f)

        // soupape de décharge : levée brutale de l'accélérateur sous pression
        if (e.turbo) {
            if (p1.throttle > thrPeak) { thrPeak = p1.throttle; thrPeakAge = 0f }
            thrPeakAge += frames / sr.toFloat()
            if (thrPeakAge > 0.25f) thrPeak = p1.throttle
            if (thrPeak > 0.45f && p1.throttle < 0.12f && p1.boost > 0.3f && bovEnv < 0.05f) {
                bovKind = when (s.bov) { "atmo" -> 2; "recirc" -> 1; else -> 0 }
                bovEnv = min(1f, p1.boost * 1.4f)
                bovBp.bandpass(sr, if (bovKind == 2) 2300f else 1100f, if (bovKind == 2) 1.1f else 1.6f)
                thrPeak = 0f
            }
        }
        // armement des pétarades au lâcher d'accélérateur
        if (thrHist > 0.4f && p1.throttle < 0.08f && p1.rpm > 2500f) popArm = 1f
        if (p1.throttle > 0.3f) popArm = 0f
        thrHist = thrHist + (p1.throttle - thrHist) * 0.3f

        val inv = 1f / frames
        val cycle = s.cycleDeg.toDouble()
        val intakeLvl = s.intake * (if (interior) 1.7f else 0.8f) * (1f + 1.2f * vtecMix)
        val mechLvl = s.mech * (if (interior) 1.4f else 0.6f)
        val stereo = if (interior) 0.25f else 0.55f
        val starterRatio = 11f

        for (n in 0 until frames) {
            val f = n * inv
            val rpm = p0.rpm + (p1.rpm - p0.rpm) * f
            val load = sLoad.process(p1.load)
            val thr = sThr.process(p1.throttle)
            val crank = sCrank.process(if (p1.cranking) 1f else 0f)
            val spd = sSpeed.process(abs(p1.speed))

            // ---- avance du vilebrequin et évènements de combustion ----
            absAngle += rpm * 6.0 / sr
            if (nEv > 0) {
                var guard = 0
                while (absAngle >= base + angles[nextIdx] && guard < 8) {
                    onEvent(nextIdx, p1, load)
                    nextIdx++
                    if (nextIdx >= nEv) { nextIdx = 0; base += cycle }
                    guard++
                }
                if (base > 1e6) { base -= 1e6 - (1e6 % cycle); absAngle -= 1e6 - (1e6 % cycle) }
            }

            // ---- impulsions → excitations par banc ----
            var exL = 0f; var exR = 0f
            for (i in 0 until maxP) {
                if (!pOn[i]) continue
                val t = pT[i]
                pT[i] = t + 1f
                if (t < pDelay[i]) continue
                val x = (t - pDelay[i]) / pLen[i]
                if (x >= 1f) { pOn[i] = false; continue }
                val sh = shape[(x * 512f).toInt()]
                val vv = pAmp[i] * (sh + pNoise[i] * noise.next() * abs(sh))
                if (pBank[i] == 0) exL += vv else exR += vv
            }

            // ---- lignes d'échappement (guides d'onde) ----
            val fbk = s.pipeFeedback
            val yL = exL + fbk * loopLpL.process(delL.read(dL))
            delL.write(yL)
            val yR = exR + fbk * loopLpR.process(delR.read(dR))
            delR.write(yR)
            var l = yL * (1f - stereo * 0.5f) + yR * stereo * 0.5f
            var r = yR * (1f - stereo * 0.5f) + yL * stereo * 0.5f
            l *= cylNorm * exhaustGain * valveGain; r *= cylNorm * exhaustGain * valveGain

            // ---- bangs (pétarades) ----
            var bangSum = 0f
            for (k in 0 until 4) if (bangEnv[k] > 0.001f) {
                bangSum += bangAmp[k] * bangEnv[k] * (noise2.next() * 0.9f + sin(bangThumpPh) * 0.8f)
                bangEnv[k] *= bangDecay[k]
            }
            bangThumpPh += (2 * PI * 85 / sr).toFloat(); if (bangThumpPh > 6.2831855f) bangThumpPh -= 6.2831855f
            if (bangSum != 0f) { val bb = bangLp.process(bangSum) * (if (interior) 0.5f else 1.2f); l += bb; r += bb * 0.9f }

            // ---- silencieux / résonances ----
            // tableaux parcourus par indice : aucun itérateur alloué par échantillon (fil temps réel)
            for (i in formL.indices) l = formL[i].process(l)
            for (i in formR.indices) r = formR[i].process(r)
            l = shelfL.process(l); r = shelfR.process(r)
            l = lpL.process(l); r = lpR.process(r)
            if (interior) { l = boomL.process(l); r = boomR.process(r) }

            var add = 0f
            // ---- admission ----
            val env = intakeEnv.process(abs(exL + exR))
            if (intakeLvl > 0f) {
                val ia = intakeLvl * (0.15f + thr.pow(1.4f)) * (0.25f + 0.75f * min(1f, rpm / e.limiterRpm))
                add += intakeBp.process(noise.next()) * ia * (0.4f + 1.2f * env) * 0.5f
                add += intakeHonk.process(exL + exR) * ia * 0.35f
            }
            // ---- distribution / mécanique ----
            if (mechLvl > 0f && rpm > 50f) {
                tickEnv *= 0.9965f
                val mrpm = min(1f, rpm / e.limiterRpm)
                add += mechHp.process(noise2.next()) * tickEnv * mechLvl * (0.12f + 0.25f * mrpm)
                whinePh += 2 * PI * rpm / 60.0 * 17.0 / sr
                if (whinePh > 2 * PI) whinePh -= 2 * PI
                add += sin(whinePh).toFloat() * mechLvl * 0.012f * mrpm
            }
            // ---- cliquetis diesel (combustion par compression) ----
            if (s.diesel > 0f) {
                val imp = knockImp; knockImp = 0f
                val k = knock1.process(imp * 6f) + knock2.process(imp * 5f) * 0.8f + knock3.process(imp * 3f) * 0.6f
                add += k * (if (interior) 0.55f else 0.75f)
            }
            // ---- rotatif : bourdonnement caractéristique ----
            if (s.rotary) add += rotaryBuzz.process(exL + exR) * 0.25f

            // ---- turbo ----
            if (e.turbo) {
                val tgt = p1.boost * (0.35f + 0.65f * min(1f, rpm / e.limiterRpm))
                turboSpeed += (tgt - turboSpeed) * (if (tgt > turboSpeed) 0.00012f else 0.00005f)
                val fq = s.turboFreqLo + (s.turboFreqHi - s.turboFreqLo) * turboSpeed
                turboPh += 2 * PI * fq / sr
                if (turboPh > 2 * PI) turboPh -= 2 * PI
                val ta = s.turboWhistle * turboSpeed.pow(1.5f) * (0.35f + 0.65f * thr) * (if (interior) 0.9f else 0.45f)
                add += (sin(turboPh).toFloat() + 0.3f * sin(turboPh * 2.0).toFloat()) * ta * 0.09f
                add += hissBp.process(noise.next()) * ta * 0.25f
                if (bovEnv > 0.001f) {
                    val nz = bovBp.process(noise2.next())
                    when (bovKind) {
                        2 -> add += nz * bovEnv * 0.55f
                        1 -> add += nz * bovEnv * 0.22f
                        else -> {
                            flutterPh += 2 * PI.toFloat() * 19f / sr
                            add += nz * bovEnv * 0.2f * (0.5f + 0.5f * sin(flutterPh))
                        }
                    }
                    bovEnv *= if (bovKind == 2) 0.99988f else 0.99984f
                }
            }
            // ---- démarreur ----
            if (crank > 0.002f) {
                val sf = max(18f, rpm / 60f * starterRatio)
                starterPh += sf / sr
                if (starterPh > 1.0) starterPh -= 1.0
                val saw = (starterPh * 2.0 - 1.0).toFloat()
                val comm = noise2.next() * (0.5f + 0.5f * sin(starterPh * 2 * PI * 9).toFloat())
                add += starterLp.process(saw * 0.6f + comm * 0.35f) * crank * 0.32f * (if (interior) 1.1f else 0.8f)
            }
            // ---- sifflement de boîte, roulement, vent ----
            if (p1.gearRatio != 0f && spd > 0.5f) {
                val shaft = spd / v.chassis.tyreRadius / (2 * PI.toFloat()) * abs(p1.gearRatio)
                gearPh += 2 * PI * shaft * 29.0 / sr
                if (gearPh > 2 * PI) gearPh -= 2 * PI
                add += sin(gearPh).toFloat() * s.gearWhine * 0.02f * (0.3f + load) * min(1f, spd / 15f) * (if (interior) 1f else 0.4f)
            }
            if (spd > 0.5f) {
                val sp = min(1.5f, spd / 45f)
                add += windLp.process(noise.next()) * sp * sp * (if (interior) 0.16f else 0.08f)
                add += roadBp.process(noise2.next()) * sp * (if (interior) 0.035f else 0.02f)
            }

            l += add; r += add
            l = dcL.process(lp2L.process(l)); r = dcR.process(lp2R.process(r))
            out[2 * n] += l * s.volume
            out[2 * n + 1] += r * s.volume
        }
    }
}
