package me.games.collection

/**
 * Gives each game a tile span (1×1, 2×2 or 3×3) so that the games played most,
 * or rated highest, take up the most room on the wallpaper.
 */
class TileWeighter {

    enum Weight {
        NONE, PLAYS, RATING

        static Weight parse(String value) {
            values().find { it.name().equalsIgnoreCase(value?.trim()) } ?: NONE
        }
    }

    static void apply(List<Game> games, Weight weight) {
        switch (weight) {
            case Weight.PLAYS:
                int max = games*.plays.max() ?: 0
                games.each { it.span = spanForPlays(it.plays, max) }
                break
            case Weight.RATING:
                games.each { it.span = spanForRating(it.rating) }
                break
            default:
                games.each { it.span = 1 }
        }
    }

    /** Log scale relative to the most played game, so one heavy hitter doesn't flatten the rest. */
    static int spanForPlays(int plays, int maxPlays) {
        if (plays <= 0 || maxPlays <= 0) return 1
        double ratio = Math.log1p(plays) / Math.log1p(maxPlays)
        ratio >= 0.8 ? 3 : ratio >= 0.5 ? 2 : 1
    }

    static int spanForRating(BigDecimal rating) {
        if (rating == null) return 1
        rating >= 9 ? 3 : rating >= 8 ? 2 : 1
    }
}
