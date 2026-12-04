package com.wifimapper.analysis

import com.wifimapper.data.Spot
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class Answer { NEED_MORE_DATA, NO, MAYBE, YES }

data class Verdict(
    val answer: Answer,
    val headline: String,
    val points: List<String>,
    /** Suggested position (0..1 map fractions) for a mesh node / second access point, if one is recommended. */
    val placement: Pair<Float, Float>? = null,
    val placementNote: String? = null,
)

object VerdictEngine {

    private const val WEAK_SIGNAL_DBM = -70
    private const val SLOW_INTERNET_MBPS = 25.0

    fun analyze(spots: List<Spot>): Verdict {
        val measured = spots.filter { it.measurement != null }
        if (measured.size < 3) {
            return Verdict(
                Answer.NEED_MORE_DATA,
                "Measure at least 3 spots first",
                listOf(
                    "Start next to the router and mark it as the router spot. That reading is the best your WiFi can do.",
                    "Then measure the rooms where you actually use the internet: bedroom, desk, sofa, kitchen.",
                    "${measured.size} of 3 done so far.",
                ),
            )
        }

        val scores = Scoring.scores(spots)
        val points = mutableListOf<String>()
        val routerSpot = measured.firstOrNull { it.isRouter }
        val reference = routerSpot ?: measured.maxBy { scores[it.id] ?: 0 }
        val refM = reference.measurement!!

        if (routerSpot == null) {
            points += "No spot is marked as the router, so ${reference.name} (your best spot) is used as the reference. " +
                "Measure right next to the router for a more accurate verdict."
        }

        val refDl = refM.downloadMbps
        if (refDl != null && refDl < SLOW_INTERNET_MBPS) {
            points += "Even at ${reference.name} you only get ${refDl.fmt()} Mbps. The bottleneck is your internet plan or the " +
                "router itself, and a second router cannot go faster than the line feeding it. Check your plan speed or call your ISP."
        }

        val weak = measured.filter { (scores[it.id] ?: 5) <= 2 }
        val fair = measured.filter { scores[it.id] == 3 }

        if (weak.isEmpty()) {
            if (fair.isNotEmpty()) {
                points += "${fair.names()} scored 3/5: usable but slower than near the router. If that bothers you, " +
                    "try raising the router off the floor or moving it toward the middle of the house before buying anything."
            }
            points += "Average score across ${measured.size} spots: ${scores.values.average().fmt()}/5."
            return Verdict(Answer.NO, "No, your WiFi covers the house fine", points)
        }

        val coverageProblem = weak.filter { it.measurement!!.rssiAvg < WEAK_SIGNAL_DBM }
        val otherProblem = weak - coverageProblem.toSet()

        if (coverageProblem.size >= otherProblem.size) {
            points += "${weak.size} of ${measured.size} spots score 2/5 or lower. ${coverageProblem.names()} " +
                (if (coverageProblem.size == 1) "has" else "have") +
                " weak signal (below $WEAK_SIGNAL_DBM dBm), so the router's signal is simply not reaching far enough."
            if (coverageProblem.any { it.measurement!!.frequencyMhz in 1..3000 }) {
                points += "Some weak spots were on 2.4 GHz: the phone dropped off 5 GHz because the signal was too faint for it."
            }
            points += "Best fix: a mesh system or a second access point. If you can run an Ethernet cable to it " +
                "(or use powerline adapters), put it in the weak room itself. A wireless mesh node or extender has to sit " +
                "where the signal is still decent, roughly -60 to -67 dBm, about halfway between router and the weak area."
            if (weak.size == 1 && measured.size >= 4) {
                points += "Only one spot is weak. If you can move the router closer to ${weak.first().name}, try that first."
            }
            val (placement, note) = suggestPlacement(reference, coverageProblem, measured)
            return Verdict(
                Answer.YES,
                "Yes, a second router (mesh node) would help",
                points,
                placement,
                note,
            )
        }

        points += "${otherProblem.names()} " + (if (otherProblem.size == 1) "is" else "are") +
            " slow even though the signal there is fine (${otherProblem.joinToString { "${it.measurement!!.rssiAvg} dBm" }}). " +
            "Distance is not the problem, so another router will likely not fix it."
        if (otherProblem.any { it.measurement!!.frequencyMhz in 1..3000 }) {
            points += "Those spots were on 2.4 GHz, which is crowded by neighbours, Bluetooth and microwaves. " +
                "Give the 5 GHz network its own name and connect to it there."
        }
        points += "Other likely causes: interference from a microwave or cordless phone, a busy WiFi channel " +
            "(change it in the router settings), or other devices downloading during the test. Re-measure at a quiet time to compare."
        if (coverageProblem.isNotEmpty()) {
            points += "${coverageProblem.names()} do have weak signal, so a mesh node could still help there."
        }
        return Verdict(Answer.MAYBE, "Probably not: the slow spots have good signal", points)
    }

    /**
     * A wireless node should sit between the router and the dead zone, where signal is still decent.
     * Prefer a measured spot in the -58..-67 dBm range closest to the weak area; otherwise the midpoint.
     */
    private fun suggestPlacement(router: Spot, weak: List<Spot>, measured: List<Spot>): Pair<Pair<Float, Float>, String> {
        val cx = weak.map { it.x }.average().toFloat()
        val cy = weak.map { it.y }.average().toFloat()
        val candidate = measured
            .filter { it.measurement!!.rssiAvg in -67..-58 && it.id != router.id }
            .minByOrNull { hypot((it.x - cx).toDouble(), (it.y - cy).toDouble()) }
        return if (candidate != null) {
            (candidate.x to candidate.y) to
                "Around ${candidate.name} (${candidate.measurement!!.rssiAvg} dBm): good enough signal to relay, close to the weak area."
        } else {
            ((router.x + cx) / 2 to (router.y + cy) / 2) to
                "Halfway between ${router.name} and ${weak.names()}. Measure there to check it gets at least -67 dBm."
        }
    }

    private fun List<Spot>.names(): String = when (size) {
        0 -> ""
        1 -> first().name
        else -> dropLast(1).joinToString { it.name } + " and " + last().name
    }

    private fun Double.fmt(): String = if (this >= 10) roundToInt().toString() else "%.1f".format(this)
}
