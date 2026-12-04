package me.games.collection

import groovy.transform.ToString

/** Everything that shapes one wallpaper, as read from the /collection query parameters. */
@ToString(includeNames = true)
class WallpaperOptions {
    /** One username, or several separated by commas for a group wall. */
    String username
    int size = 150
    boolean showName = false
    boolean showUrl = true
    WallpaperOrder order = WallpaperOrder.COLLECTION
    int overflow = 0
    int repeat = 0
    boolean includePrevOwned = false
    TileWeighter.Weight weight = TileWeighter.Weight.NONE
    boolean showOwners = true

    List<String> getUsernames() {
        CollectionLoader.parseUsernames(username)
    }
}
