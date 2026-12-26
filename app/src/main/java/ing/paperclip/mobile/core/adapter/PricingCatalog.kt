package ing.paperclip.mobile.core.adapter

/**
 * Estimates run cost in USD cents using conservative per-million token rate cards.
 * Returns null if the model is explicitly free/local.
 */
object PricingCatalog {
    data class RateCard(
        val inputCentsPerMillion: Double,
        val cachedInputCentsPerMillion: Double,
        val outputCentsPerMillion: Double,
    )

    private val defaultRate = RateCard(
        inputCentsPerMillion = 100.0,       // $1.00 / 1M input
        cachedInputCentsPerMillion = 25.0,  // $0.25 / 1M cached
        outputCentsPerMillion = 400.0,      // $4.00 / 1M output
    )

    private val exactOrPrefixRates: List<Pair<String, RateCard>> = listOf(
        "offline-deterministic" to RateCard(0.0, 0.0, 0.0),
        "gpt-4o-mini" to RateCard(15.0, 7.5, 60.0),
        "gpt-4o" to RateCard(250.0, 125.0, 1000.0),
        "gpt-4.1-mini" to RateCard(40.0, 10.0, 160.0),
        "gpt-4.1" to RateCard(200.0, 50.0, 800.0),
        "o3-mini" to RateCard(110.0, 55.0, 440.0),
        "claude-sonnet-4" to RateCard(300.0, 30.0, 1500.0),
        "claude-opus-4" to RateCard(1500.0, 150.0, 7500.0),
        "claude-3-5-haiku" to RateCard(80.0, 8.0, 400.0),
        "claude-haiku-4" to RateCard(100.0, 10.0, 500.0),
        "gemini-2.5-flash" to RateCard(15.0, 3.75, 60.0),
        "gemini-2.5-pro" to RateCard(125.0, 31.25, 1000.0),
        "gemini-2.0-flash" to RateCard(10.0, 2.5, 40.0),
        "deepseek-chat" to RateCard(27.0, 7.0, 110.0),
        "llama" to RateCard(0.0, 0.0, 0.0),
        "qwen" to RateCard(0.0, 0.0, 0.0),
        "mistral" to RateCard(0.0, 0.0, 0.0),
    )

    fun rateFor(model: String, endpointUrl: String = ""): RateCard {
        val m = model.trim().lowercase()
        val url = endpointUrl.trim().lowercase()
        if (url.contains("localhost") || url.contains("127.0.0.1") || url.contains("192.168.") || url.contains("10.0.")) {
            if (!m.contains("gpt") && !m.contains("claude") && !m.contains("gemini")) {
                return RateCard(0.0, 0.0, 0.0)
            }
        }
        return exactOrPrefixRates.firstOrNull { m.contains(it.first) }?.second ?: defaultRate
    }

    fun estimateCents(
        model: String,
        inputTokens: Int,
        cachedInputTokens: Int,
        outputTokens: Int,
        endpointUrl: String = "",
    ): Double {
        val card = rateFor(model, endpointUrl)
        val uncachedInput = (inputTokens - cachedInputTokens).coerceAtLeast(0)
        val inputCost = (uncachedInput / 1_000_000.0) * card.inputCentsPerMillion
        val cachedCost = (cachedInputTokens.coerceAtLeast(0) / 1_000_000.0) * card.cachedInputCentsPerMillion
        val outputCost = (outputTokens.coerceAtLeast(0) / 1_000_000.0) * card.outputCentsPerMillion
        return (inputCost + cachedCost + outputCost).coerceAtLeast(0.0)
    }
}
