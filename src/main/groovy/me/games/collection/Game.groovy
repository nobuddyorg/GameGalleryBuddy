package me.games.collection

import groovy.transform.ToString

/**
 * One board game on the wallpaper. When several collections are combined into a
 * group wall, a game owned by more than one user appears once and lists every owner.
 */
@ToString(includeNames = true, includes = ['id', 'name', 'owners'])
class Game {
    String id
    String name
    String thumbnailUrl
    String imageUrl
    int plays = 0
    /** The owners' own BGG rating, averaged over the owners who rated it; null when unrated. */
    BigDecimal rating
    /** BGG's community average rating. */
    BigDecimal bggRating
    /** BGG weight: average complexity from 1 (light) to 5 (heavy); set only when requested. */
    BigDecimal complexity
    List<String> owners = []

    /** Tile span (1, 2 or 3 cells per side), set by {@link TileWeighter}. */
    int span = 1
    /** Average cover colour as #rrggbb, set only when colour sorting is requested. */
    String color
    /** Most prominent saturated cover colour as #rrggbb, if any (colour sorting only). */
    String accentColor
    /** Share of the cover taken up by {@link #accentColor}, 0–1. */
    double accentShare

    /** Best source for a tile of the given size in CSS pixels. */
    String sourceFor(int px) {
        px > HtmlBuilder.THUMBNAIL_WIDTH && imageUrl ? imageUrl : (thumbnailUrl ?: imageUrl)
    }
}
