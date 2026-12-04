package me.games.collection

import spock.lang.Specification

class WallpaperOrderSpec extends Specification {

    def games() {
        [
                new Game(id: '1', name: 'banana', plays: 5, rating: 7, color: '#0000ff'),
                new Game(id: '2', name: 'Apple', plays: 50, rating: null, color: '#ff0000'),
                new Game(id: '3', name: 'cherry', plays: 0, rating: 9, color: '#808080'),
                new Game(id: '4', name: 'date', plays: 1, rating: 8, color: null),
                new Game(id: '5', name: 'elder', plays: 2, rating: 6, color: '#00ff00'),
        ]
    }

    def "parse - reads sort and falls back to the legacy shuffle flag"() {
        expect:
            WallpaperOrder.parse('color', false) == WallpaperOrder.COLOR
            WallpaperOrder.parse('PLAYS', true) == WallpaperOrder.PLAYS
            WallpaperOrder.parse(null, true) == WallpaperOrder.SHUFFLE
            WallpaperOrder.parse('', false) == WallpaperOrder.COLLECTION
    }

    def "apply - orders games"() {
        given:
            def list = games()

        when:
            order.apply(list)

        then:
            list*.id == expected

        where:
            order                     | expected
            WallpaperOrder.COLLECTION | ['1', '2', '3', '4', '5']
            WallpaperOrder.NAME       | ['2', '1', '3', '4', '5']
            WallpaperOrder.PLAYS      | ['2', '1', '5', '4', '3']
            WallpaperOrder.RATING     | ['3', '4', '1', '5', '2']
            // red, green, blue, then grey, then unknown colour
            WallpaperOrder.COLOR      | ['2', '5', '1', '3', '4']
    }

    def "apply - shuffle keeps every game"() {
        given:
            def list = games()

        when:
            WallpaperOrder.SHUFFLE.apply(list)

        then:
            list*.id.sort() == ['1', '2', '3', '4', '5']
    }
}
