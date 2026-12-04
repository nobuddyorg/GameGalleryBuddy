package me.games.collection

import groovy.xml.XmlSlurper
import spock.lang.Specification

class CollectionLoaderSpec extends Specification {

    def bggScraper = Mock(BGGScraper)
    def loader = new CollectionLoader(bggScraper)

    static String item(Map args) {
        """<item objectid="${args.id}" objecttype="thing" subtype="${args.subtype ?: 'boardgame'}">
             <name>${args.name ?: "Game ${args.id}"}</name>
             <thumbnail>https://cf.geekdo-images.com/t${args.id}.jpg</thumbnail>
             <image>https://cf.geekdo-images.com/i${args.id}.jpg</image>
             <stats><rating value="${args.rating ?: 'N/A'}"><average value="${args.avg ?: '0'}"/></rating></stats>
             <status own="${args.own ?: '1'}" prevowned="${args.prev ?: '0'}"/>
             <numplays>${args.plays ?: 0}</numplays>
           </item>"""
    }

    static xml(String... items) {
        new XmlSlurper().parseText("<items>${items.join('')}</items>")
    }

    def "parseUsernames - splits, trims and de-duplicates case-insensitively"() {
        expect:
            CollectionLoader.parseUsernames(' alice, bob ,,Alice ,carol') == ['alice', 'bob', 'carol']
            CollectionLoader.parseUsernames(null) == []
    }

    def "parseUsernames - rejects too many users"() {
        when:
            CollectionLoader.parseUsernames((1..11).collect { "u$it" }.join(','))

        then:
            thrown(IllegalArgumentException)
    }

    def "load - reads plays, rating, thumbnail and full image"() {
        given:
            bggScraper.fetchCollection('alice') >> xml(item(id: 1, plays: 12, rating: '8.5', avg: '7.81234'))

        when:
            def games = loader.load(['alice'], false)

        then:
            games.size() == 1
            with(games[0]) {
                id == '1'
                name == 'Game 1'
                plays == 12
                rating == 8.5
                bggRating == 7.81234
                thumbnailUrl == 'https://cf.geekdo-images.com/t1.jpg'
                imageUrl == 'https://cf.geekdo-images.com/i1.jpg'
                owners == ['alice']
            }
    }

    def "load - filters by ownership and type"() {
        given:
            bggScraper.fetchCollection('alice') >> xml(
                    item(id: 1),
                    item(id: 2, own: '0'),
                    item(id: 3, own: '0', prev: '1'),
                    item(id: 4, subtype: 'boardgameexpansion'))

        expect:
            loader.load(['alice'], false)*.id == ['1']
            loader.load(['alice'], true)*.id == ['1', '3']
    }

    def "load - merges a group wall and keeps every owner"() {
        given:
            bggScraper.fetchCollection('alice') >> xml(item(id: 1, plays: 3, rating: '9'), item(id: 2))
            bggScraper.fetchCollection('bob') >> xml(item(id: 1, plays: 4, rating: '7'), item(id: 3))

        when:
            def games = loader.load(['alice', 'bob'], false)

        then:
            games*.id == ['1', '2', '3']
            games[0].owners == ['alice', 'bob']
            games[0].plays == 7
            games[0].rating == 8.0
            games[1].owners == ['alice']
            games[2].owners == ['bob']
    }

    def "load - unrated games have no rating"() {
        given:
            bggScraper.fetchCollection('alice') >> xml(item(id: 1))

        expect:
            loader.load(['alice'], false)[0].rating == null
    }
}
