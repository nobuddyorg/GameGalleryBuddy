package me.games.collection

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Looks up each game's BGG weight (average complexity, 1–5). The collection API doesn't
 * include it, so games are fetched from the thing API in batches of 20, with a pause
 * between batches to stay within BGG's rate limits. Weights barely change, so they are
 * cached by game id and only the first heavy-sorted wallpaper of a collection waits.
 */
@Component('gameWeightService')
class GameWeightService {

    private static final Logger log = LoggerFactory.getLogger(GameWeightService)

    static final int CACHE_SIZE = 50_000
    static final long BATCH_DELAY_MS = 2_000

    /** Cached for games BGG has no weight for (no votes), so they aren't fetched again. */
    static final BigDecimal NO_WEIGHT = BigDecimal.ZERO

    final BGGScraper bggScraper
    private final Map<String, BigDecimal> cache = LruCache.synchronizedOf(CACHE_SIZE)

    GameWeightService(BGGScraper bggScraper) {
        this.bggScraper = bggScraper
    }

    protected void sleepMs(long ms) {
        sleep(ms)
    }

    /** Sets {@link Game#complexity} on every game, fetching uncached weights from BGG. */
    void annotate(List<Game> games) {
        // Locals, so closures never depend on private member lookup (breaks in subclasses).
        def weights = cache
        def scraper = bggScraper
        def logger = log
        def missing = games*.id.unique().findAll { it && !weights.containsKey(it) }
        missing.collate(BGGScraper.MAX_THING_IDS).eachWithIndex { List<String> batch, int i ->
            if (i > 0) sleepMs(BATCH_DELAY_MS)
            try {
                def xml = scraper.fetchThings(batch)
                xml.item.each { item ->
                    weights.put(item.@id.text(), parseWeight(item.statistics.ratings.averageweight.@value.text()))
                }
                batch.each { id -> weights.putIfAbsent(id, NO_WEIGHT) }
            } catch (Exception e) {
                // Leave this batch uncached so a later request can try again.
                logger.warn("Could not fetch BGG weights for ${batch.size()} games", e)
            }
        }
        games.each { game ->
            def weight = weights.get(game.id)
            game.complexity = weight != null && weight > 0 ? weight : null
        }
    }

    static BigDecimal parseWeight(String value) {
        value?.trim()?.isBigDecimal() ? new BigDecimal(value.trim()) : NO_WEIGHT
    }
}
