package me.games.collection

/** The order in which covers are laid out on the wallpaper. */
enum WallpaperOrder {
    COLLECTION, SHUFFLE, COLOR, NAME, PLAYS, RATING, BGGRATING, COMPLEXITY

    /**
     * Reads the {@code sort} parameter. Old URLs only carry {@code shuffle=true}, which
     * still shuffles when no explicit order is given.
     */
    static WallpaperOrder parse(String value, boolean legacyShuffle) {
        def order = values().find { it.name().equalsIgnoreCase(value?.trim()) }
        order ?: (legacyShuffle ? SHUFFLE : COLLECTION)
    }

    void apply(List<Game> games) {
        switch (this) {
            case SHUFFLE:
                Collections.shuffle(games)
                break
            case COLOR:
                games.sort { CoverColorService.rainbowKey((Game) it) }
                break
            case NAME:
                games.sort { (it.name ?: '').toLowerCase() }
                break
            case PLAYS:
                games.sort { -it.plays }
                break
            case RATING:
                games.sort { -(it.rating ?: 0) }
                break
            case BGGRATING:
                games.sort { -(it.bggRating ?: 0) }
                break
            case COMPLEXITY:
                games.sort { -(it.complexity ?: 0) }
                break
            default:
                break
        }
    }
}
