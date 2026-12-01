package com.example.cghesap.engine.prob

import java.util.Random

enum class SimExperiment(val titleTr: String) {
    COIN("Yazı-Tura"),
    DICE("Zar Atma (1–6)"),
    TWO_DICE("İki Zar Toplamı"),
    CARD("İskambil Kartı"),
    SPINNER("Çark (1–8)")
}

data class SimOutcome(
    val experiment: SimExperiment,
    val trials: Int,
    val frequencies: Map<String, Int>,
    val history: List<String>
)

object ProbSimEngine {
    fun run(experiment: SimExperiment, trials: Int, seed: Long? = null): SimOutcome {
        val rng = if (seed != null) Random(seed) else Random()
        val n = trials.coerceIn(1, 50_000)
        val freq = linkedMapOf<String, Int>()
        val hist = mutableListOf<String>()
        val suits = listOf("♠", "♥", "♦", "♣")
        val ranks = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")

        repeat(n) { idx ->
            val label = when (experiment) {
                SimExperiment.COIN -> if (rng.nextBoolean()) "Yazı" else "Tura"
                SimExperiment.DICE -> (rng.nextInt(6) + 1).toString()
                SimExperiment.TWO_DICE -> ((rng.nextInt(6) + 1) + (rng.nextInt(6) + 1)).toString()
                SimExperiment.CARD -> suits[rng.nextInt(4)] + ranks[rng.nextInt(13)]
                SimExperiment.SPINNER -> (rng.nextInt(8) + 1).toString()
            }
            freq[label] = (freq[label] ?: 0) + 1
            if (idx < 100) hist.add(label)
        }
        return SimOutcome(experiment, n, freq, hist)
    }
}
