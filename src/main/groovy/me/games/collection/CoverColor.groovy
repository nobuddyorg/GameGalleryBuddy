package me.games.collection

import groovy.transform.Immutable

/** What a cover looks like, colour-wise. */
@Immutable
class CoverColor {
    /** Average colour of the whole cover (#rrggbb): its overall look. */
    String average
    /** Most prominent saturated colour (#rrggbb), or null when the cover has none. */
    String accent
    /** Share of the cover (0–1) covered by the accent colour. */
    double accentShare

    /** Marks a cover that could not be read, so it isn't downloaded again. */
    static final CoverColor UNKNOWN = new CoverColor(null, null, 0d)
}
