package com.arybishal.techkura.data

data class NewsSource(
    val id: String, val name: String, val feedUrl: String, val category: String,
    val ai: Boolean = false,
)

object Sources {
    val all = listOf(
        NewsSource("gsmarena", "GSMArena", "https://www.gsmarena.com/rss-news-reviews.php", "Phones"),
        NewsSource("aa", "Android Authority", "https://www.androidauthority.com/feed/", "Android"),
        NewsSource("g360", "Gadgets 360", "https://feeds.feedburner.com/gadgets360-latest", "Gadgets"),
        NewsSource("verge", "The Verge", "https://www.theverge.com/rss/index.xml", "Tech"),
        NewsSource("tc", "TechCrunch", "https://techcrunch.com/feed/", "AI"),
        NewsSource("9to5", "9to5Google", "https://9to5google.com/feed/", "Android"),
    )

    /** Dedicated AI feeds — every URL verified returning RSS/Atom
     *  items from the VM on 2026-12-25. Anthropic has no public feed,
     *  VentureBeat AI and TechCrunch AI are bot-blocked (429/403), and
     *  AI News serves HTML at its /feed/ path, so they are excluded. */
    val ai = listOf(
        NewsSource("openai", "OpenAI", "https://openai.com/news/rss.xml", "AI", ai = true),
        NewsSource("googleai", "Google AI", "https://blog.google/technology/ai/rss/", "AI", ai = true),
        NewsSource("deepmind", "Google DeepMind", "https://deepmind.google/blog/rss.xml", "AI", ai = true),
        NewsSource("hf", "Hugging Face", "https://huggingface.co/blog/feed.xml", "AI", ai = true),
        NewsSource("mittr", "MIT Technology Review", "https://www.technologyreview.com/topic/artificial-intelligence/feed", "AI", ai = true),
        NewsSource("decoder", "The Decoder", "https://the-decoder.com/feed/", "AI", ai = true),
        NewsSource("arsai", "Ars Technica AI", "https://arstechnica.com/ai/feed/", "AI", ai = true),
        NewsSource("wiredai", "Wired AI", "https://www.wired.com/feed/tag/ai/latest/rss", "AI", ai = true),
        NewsSource("vergeai", "The Verge AI", "https://www.theverge.com/rss/ai-artificial-intelligence/index.xml", "AI", ai = true),
        NewsSource("marktech", "MarkTechPost", "https://www.marktechpost.com/feed/", "AI", ai = true),
        NewsSource("uniteai", "Unite.AI", "https://www.unite.ai/feed/", "AI", ai = true),
        NewsSource("synced", "Synced", "https://syncedreview.com/feed/", "AI", ai = true),
        NewsSource("insideai", "Inside AI", "https://insideai.news/feed/", "AI", ai = true),
        NewsSource("nvidia", "NVIDIA Blog", "https://blogs.nvidia.com/feed/", "AI", ai = true),
        NewsSource("amazonsci", "Amazon Science", "https://www.amazon.science/index.rss", "AI", ai = true),
        NewsSource("bair", "BAIR (Berkeley AI)", "https://bair.berkeley.edu/blog/feed.xml", "AI", ai = true),
        NewsSource("lastweekai", "Last Week in AI", "https://lastweekin.ai/feed", "AI", ai = true),
        NewsSource("importai", "Import AI", "https://importai.substack.com/feed", "AI", ai = true),
        NewsSource("tds", "Towards Data Science", "https://towardsdatascience.com/feed", "AI", ai = true),
        NewsSource("kdnuggets", "KDnuggets", "https://www.kdnuggets.com/feed", "AI", ai = true),
        NewsSource("aihub", "AIhub", "https://aihub.org/feed/", "AI", ai = true),
    )

    val everything: List<NewsSource> get() = all + ai
    val aiNames: Set<String> get() = ai.map { it.name }.toSet()
}

data class NewsItem(
    val id: String, val title: String, val summary: String, val body: String,
    val imageUrl: String?, val link: String, val sourceName: String,
    val category: String, val publishedAt: Long,
)

