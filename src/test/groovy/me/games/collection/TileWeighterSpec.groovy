package me.games.collection

import spock.lang.Specification
import spock.lang.Unroll

import static me.games.collection.TileWeighter.Weight

class TileWeighterSpec extends Specification {

    @Unroll
    def "spanForPlays(#plays of max #max) == #span"() {
        expect:
            TileWeighter.spanForPlays(plays, max) == span

        where:
            plays | max | span
            0     | 100 | 1
            1     | 100 | 1
            9     | 100 | 1
            10    | 100 | 2
            40    | 100 | 3
            100   | 100 | 3
            5     | 0   | 1
    }

    @Unroll
    def "spanForRating(#rating) == #span"() {
        expect:
            TileWeighter.spanForRating(rating) == span

        where:
            rating | span
            null   | 1
            7.9    | 1
            8.0    | 2
            8.9    | 2
            9.0    | 3
            10     | 3
    }

    @Unroll
    def "spanForBggRating(#rating) == #span and spanForComplexity(#weight) == #wspan"() {
        expect:
            TileWeighter.spanForBggRating(rating) == span
            TileWeighter.spanForComplexity(weight) == wspan

        where:
            rating | span | weight | wspan
            null   | 1    | null   | 1
            7.49   | 1    | 2.49   | 1
            7.5    | 2    | 2.5    | 2
            8.0    | 3    | 3.5    | 3
    }

    def "apply - sets spans by the chosen weight"() {
        given:
            def games = [new Game(plays: 100, rating: 6, bggRating: 6.5, complexity: 4.2),
                         new Game(plays: 0, rating: 9.5, bggRating: 8.1, complexity: 1.2)]

        when:
            TileWeighter.apply(games, Weight.PLAYS)

        then:
            games*.span == [3, 1]

        when:
            TileWeighter.apply(games, Weight.RATING)

        then:
            games*.span == [1, 3]

        when:
            TileWeighter.apply(games, Weight.BGGRATING)

        then:
            games*.span == [1, 3]

        when:
            TileWeighter.apply(games, Weight.COMPLEXITY)

        then:
            games*.span == [3, 1]

        when:
            TileWeighter.apply(games, Weight.NONE)

        then:
            games*.span == [1, 1]
    }

    def "Weight.parse - is lenient"() {
        expect:
            Weight.parse('Plays') == Weight.PLAYS
            Weight.parse(' rating ') == Weight.RATING
            Weight.parse('bggrating') == Weight.BGGRATING
            Weight.parse('complexity') == Weight.COMPLEXITY
            Weight.parse(null) == Weight.NONE
            Weight.parse('bogus') == Weight.NONE
    }
}
