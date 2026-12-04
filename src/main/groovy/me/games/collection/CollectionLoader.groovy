package me.games.collection

import org.springframework.stereotype.Component

import java.math.RoundingMode

/**
 * Turns one or more BGG collections into a list of {@link Game}s. Several usernames
 * produce a group wall: games owned by more than one user are merged and keep every owner.
 */
@Component('collectionLoader')
class CollectionLoader {

    static final int MAX_USERS = 10

    final BGGScraper bggScraper

    CollectionLoader(BGGScraper bggScraper) {
        this.bggScraper = bggScraper
    }

    /** Splits a comma-separated username field into distinct, trimmed names. */
    static List<String> parseUsernames(String raw) {
        def names = (raw ?: '').split(',')*.trim().findAll { it }.unique { it.toLowerCase() }
        if (names.size() > MAX_USERS) {
            throw new IllegalArgumentException("At most $MAX_USERS usernames can be combined")
        }
        names
    }

    List<Game> load(List<String> usernames, boolean includePrevOwned) {
        Map<String, Game> byId = new LinkedHashMap<>()
        Map<String, List<BigDecimal>> ratings = [:].withDefault { [] }

        usernames.each { username ->
            def xml = bggScraper.fetchCollection(username)
            xml.children().findAll { isIncluded(it, includePrevOwned) }.each { item ->
                String id = item.@objectid.text()
                Game game = byId.computeIfAbsent(id) {
                    new Game(id: id,
                            name: item.name.text(),
                            bggRating: parseRating(item.stats.rating.average.@value.text()),
                            thumbnailUrl: item.thumbnail.text()?.trim() ?: null,
                            imageUrl: item.image.text()?.trim() ?: null)
                }
                if (!game.owners.contains(username)) {
                    game.owners << username
                    game.plays += parseInt(item.numplays.text())
                    def rating = parseRating(item.stats.rating.@value.text())
                    if (rating != null) ratings[id] << rating
                }
            }
        }

        ratings.each { id, values ->
            byId[id].rating = (values.sum() / values.size()).setScale(2, RoundingMode.HALF_UP)
        }
        new ArrayList<>(byId.values())
    }

    private static boolean isIncluded(item, boolean includePrevOwned) {
        (item.status.@own == '1' || (includePrevOwned && item.status.@prevowned == '1')) &&
                item.@objecttype == 'thing' && item.@subtype == 'boardgame'
    }

    private static int parseInt(String value) {
        value?.trim()?.isInteger() ? value.trim() as int : 0
    }

    private static BigDecimal parseRating(String value) {
        value?.trim()?.isBigDecimal() ? new BigDecimal(value.trim()) : null
    }
}
