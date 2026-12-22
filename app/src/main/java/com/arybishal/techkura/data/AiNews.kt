package com.arybishal.techkura.data

import java.util.Calendar

/**
 * AI section logic (pure Kotlin, unit-testable): which stories belong in the
 * AI menu, their A-to-Z category, model-launch detection, and the
 * "Today in AI" digest built only from fetched headlines (no invented text).
 */
object AiClassify {
    const val LAUNCHES = "Model Launches"
    const val RESEARCH = "Research"
    const val TOOLS = "Tools & Apps"
    const val COMPANY = "Company"
    const val POLICY = "Policy & Safety"
    val categories = listOf("All", LAUNCHES, RESEARCH, TOOLS, COMPANY, POLICY)

    private val aiWords = listOf(
        "artificial intelligence", " ai ", "chatgpt", "openai", "anthropic", "claude",
        "gemini", "deepmind", "llm", "large language model", "machine learning",
        "neural network", "generative ai", "gen ai", "gpt-", "gpt ", "llama",
        "mistral", "hugging face", "chatbot", "ai model", "ai agent", "agentic",
        "copilot", "grok", "deepseek", "qwen", "stable diffusion", "midjourney",
        "sora", "veo ", "imagen", "transformer model", "foundation model",
        "reasoning model", "multimodal", "ai chip", "ai assistant", "ai search",
        "ai video", "ai image", "text-to-", "inference", "fine-tun", "benchmark",
    )

    /** Dedicated AI sources always count; general sources need AI keywords. */
    fun isAi(item: NewsItem): Boolean {
        if (Sources.aiNames.contains(item.sourceName)) return true
        if (item.category == "AI") return true
        val hay = " ${item.title.lowercase()} ${item.summary.lowercase()} "
        return aiWords.any { it in hay }
    }

    private val launchVerbs = listOf(
        "launch", "launches", "launched", "release", "releases", "released",
        "unveil", "introduc", "debut", "rolls out", "roll out", "now available",
        "announces", "announced", "ships", "open-sources", "open sources",
        "open-source release", "preview", "goes live", "available today",
    )
    private val modelNames = listOf(
        "gpt-", "gpt ", "claude", "gemini", "llama", "mistral", "deepseek",
        "qwen", "grok", "sora", "veo", "imagen", "dall", "whisper", "o1", "o3",
        "o4", "phi-", "gemma", "command", "nova", "titan", "stable diffusion",
        "flux", "midjourney", "runway", "model",
    )

    /** A story is a model launch when a launch verb meets a model name,
     *  or the headline clearly says a new model/version arrived. */
    fun isLaunch(item: NewsItem): Boolean {
        val t = " ${item.title.lowercase()} "
        val verb = launchVerbs.any { it in t }
        val model = modelNames.any { it in t }
        if (verb && model) return true
        if ("new model" in t || "new ai model" in t || "next-generation model" in t) return true
        // Versioned model names alone (GPT-5, Claude 4, Gemini 3...) + arrival words in summary
        val versioned = Regex("""(gpt|claude|gemini|llama|grok|deepseek|qwen|mistral|gemma|veo|sora)[ -]?\d""")
            .containsMatchIn(t)
        if (versioned && (verb || "new" in t || "latest" in t)) return true
        return false
    }

    fun category(item: NewsItem): String {
        if (isLaunch(item)) return LAUNCHES
        val hay = " ${item.title.lowercase()} ${item.summary.lowercase()} "
        return when {
            listOf("regulation", "regulator", "policy", "safety", "lawsuit", "court",
                "copyright", "ban ", "banned", "government", "eu ai", "lawmakers",
                "privacy", "deepfake", "misinformation", "ethics", "alignment",
                "guardrail", "risk", "probe", "investigation", "antitrust")
                .any { it in hay } -> POLICY
            listOf("research", "paper", "study", "scientists", "breakthrough",
                "benchmark", "arxiv", "experiment", "discover", "lab ", "training run",
                "dataset", "evaluation", "findings")
                .any { it in hay } -> RESEARCH
            listOf("app", "tool", "feature", "assistant", "copilot", "chatbot",
                "plugin", "integration", "workflow", "productivity", "browser",
                "search", "video generator", "image generator", "coding", "developer")
                .any { it in hay } -> TOOLS
            else -> COMPANY
        }
    }

    data class TodayDigest(
        val totalToday: Int,
        val launchesToday: List<NewsItem>,
        val byCategory: Map<String, Int>,
        val topStories: List<NewsItem>,
        val sourcesToday: List<String>,
    )

    /** "Today in AI" from fetched items only: counts + actual top headlines. */
    fun todayDigest(items: List<NewsItem>, nowMs: Long = System.currentTimeMillis()): TodayDigest {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val dayStart = cal.timeInMillis
        val ai = items.filter { isAi(it) }.sortedByDescending { it.publishedAt }
        val today = ai.filter { it.publishedAt >= dayStart }
        // If nothing landed today yet, digest falls back to the latest 24h so
        // the section is never empty; totalToday still reports the true count.
        val pool = if (today.isNotEmpty()) today else ai.filter { it.publishedAt >= nowMs - 24L * 3600 * 1000 }
        return TodayDigest(
            totalToday = today.size,
            launchesToday = pool.filter { isLaunch(it) }.take(5),
            byCategory = pool.groupingBy { category(it) }.eachCount(),
            topStories = pool.take(5),
            sourcesToday = pool.map { it.sourceName }.distinct(),
        )
    }
}
