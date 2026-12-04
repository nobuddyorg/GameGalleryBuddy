package me.games.collection

import groovy.xml.XmlSlurper
import spock.lang.Specification

class GameWeightServiceSpec extends Specification {

    def bggScraper = Mock(BGGScraper)
    List<Long> pauses = []
    def service = new GameWeightService(bggScraper) {
        @Override
        protected void sleepMs(long ms) { pauses << ms }
    }

    static things(Map<String, String> weights) {
        new XmlSlurper().parseText('<items>' + weights.collect { id, w ->
            """<item type="boardgame" id="$id"><statistics page="1"><ratings>
                 <average value="7.5"/><averageweight value="$w"/>
               </ratings></statistics></item>"""
        }.join('') + '</items>')
    }

    static List<Game> games(int count) {
        (1..count).collect { new Game(id: "$it") }
    }

    def "annotate - fetches in batches of 20 with a pause between batches"() {
        given:
            def list = games(45)

        when:
            service.annotate(list)

        then:
            1 * bggScraper.fetchThings({ it == (1..20)*.toString() }) >> things((1..20).collectEntries { ["$it", '2.5'] })
            1 * bggScraper.fetchThings({ it == (21..40)*.toString() }) >> things((21..40).collectEntries { ["$it", '3.75'] })
            1 * bggScraper.fetchThings({ it == (41..45)*.toString() }) >> things((41..45).collectEntries { ["$it", '1.1'] })
            pauses == [GameWeightService.BATCH_DELAY_MS, GameWeightService.BATCH_DELAY_MS]
            list[0].complexity == 2.5
            list[25].complexity == 3.75
            list[44].complexity == 1.1
    }

    def "annotate - caches weights, including games BGG has no weight for"() {
        given:
            def list = [new Game(id: '1'), new Game(id: '2'), new Game(id: '3')]

        when:
            service.annotate(list)
            service.annotate(list)

        then:
            1 * bggScraper.fetchThings(['1', '2', '3']) >> things(['1': '2.2', '2': '0'])
            list*.complexity == [2.2, null, null]
    }

    def "annotate - a failed batch is skipped and retried next time"() {
        given:
            def list = [new Game(id: '7')]

        when:
            service.annotate(list)

        then:
            1 * bggScraper.fetchThings(['7']) >> { throw new IllegalStateException('BGG down') }
            list[0].complexity == null

        when:
            service.annotate(list)

        then:
            1 * bggScraper.fetchThings(['7']) >> things(['7': '3.1'])
            list[0].complexity == 3.1
    }

    def "parseWeight - tolerates junk"() {
        expect:
            GameWeightService.parseWeight('3.14') == 3.14
            GameWeightService.parseWeight('') == 0
            GameWeightService.parseWeight(null) == 0
    }
}
