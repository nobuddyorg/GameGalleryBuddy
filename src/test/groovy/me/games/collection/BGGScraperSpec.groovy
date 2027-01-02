package me.games.collection

import spock.lang.Specification
import spock.lang.Subject

class BGGScraperSpec extends Specification {

    @Subject
    BGGScraper scraper = Spy(new BGGScraper())

    def setup() {
        scraper.apiToken = "testtoken"
        scraper.sleepMs(_) >> { }
    }

    def "fetchCollection - successful fetch"() {

        given:
            def conn = Mock(HttpURLConnection)
            conn.getResponseCode() >> 200
            conn.getInputStream() >> new ByteArrayInputStream(
                    '<items><item objectid="1"><name>Game 1</name></item></items>'.bytes
            )
            scraper.openConnection(_) >> conn

        when:
            def result = scraper.fetchCollection("testuser")

        then:
            result.item.size() == 1
            result.item[0].name.text() == "Game 1"
    }

    def "fetchCollection - asks the configured address, BGG unless set"() {

        given:
            def conn = Mock(HttpURLConnection)
            conn.getResponseCode() >> 200
            conn.getInputStream() >> { new ByteArrayInputStream('<items/>'.bytes) }

        expect:
            new BGGScraper().apiBase == BGGScraper.API_BASE

        when:
            scraper.apiBase = 'http://localhost:1'
            scraper.fetchCollection('testuser')

        then:
            1 * scraper.openConnection({ it.startsWith('http://localhost:1/collection?username=testuser&') }) >> conn
    }

    def "fetchCollection - retries when in queue (202) then succeeds"() {

        given:
            def conn1 = Mock(HttpURLConnection)
            conn1.getResponseCode() >> 202

            def conn2 = Mock(HttpURLConnection)
            conn2.getResponseCode() >> 200
            conn2.getInputStream() >> new ByteArrayInputStream(
                    '<items><item objectid="2"><name>Game 2</name></item></items>'.bytes
            )

            scraper.openConnection(_) >>> [conn1, conn2]

        when:
            def result = scraper.fetchCollection("testuser")

        then:
            result.item.size() == 1
            result.item[0].name.text() == "Game 2"
            1 * scraper.sleepMs(5_000)
    }

    def "fetchCollection - handles exception and retries"() {

        given:
            def conn = Mock(HttpURLConnection)
            conn.getResponseCode() >> 200
            conn.getInputStream() >> new ByteArrayInputStream(
                    '<items><item objectid="3"><name>Game 3</name></item></items>'.bytes
            )

            scraper.openConnection(_) >> { throw new IOException("boom") } >> conn

        when:
            def result = scraper.fetchCollection("testuser")

        then:
            result.item.size() == 1
            result.item[0].name.text() == "Game 3"
            1 * scraper.sleepMs(5_000)
    }

    def "fetchCollection - URL-encodes the username and leaves out expansions"() {
        given:
            def conn = Mock(HttpURLConnection)
            conn.getResponseCode() >> 200
            conn.getInputStream() >> new ByteArrayInputStream('<items/>'.bytes)

        when:
            scraper.fetchCollection("Jane Doe&x=1")

        then:
            1 * scraper.openConnection('https://boardgamegeek.com/xmlapi2/collection?username=Jane+Doe%26x%3D1&excludesubtype=boardgameexpansion&stats=1') >> conn
    }

    def "fetchThings - asks for stats of up to 20 ids, retrying when throttled"() {
        given:
            def throttled = Mock(HttpURLConnection)
            throttled.getResponseCode() >> 429
            def conn = Mock(HttpURLConnection)
            conn.getResponseCode() >> 200
            conn.getInputStream() >> new ByteArrayInputStream(
                    '<items><item id="13"><statistics><ratings><averageweight value="2.3"/></ratings></statistics></item></items>'.bytes)

        when:
            def result = scraper.fetchThings(['13', '42'])

        then:
            2 * scraper.openConnection('https://boardgamegeek.com/xmlapi2/thing?id=13,42&stats=1') >>> [throttled, conn]
            1 * scraper.sleepMs(5_000)
            result.item[0].statistics.ratings.averageweight.@value.text() == '2.3'
    }

    def "fetchThings - refuses more than 20 ids"() {
        when:
            scraper.fetchThings((1..21)*.toString())

        then:
            thrown(IllegalArgumentException)
    }
}
