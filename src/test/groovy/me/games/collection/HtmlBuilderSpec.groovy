package me.games.collection

import spock.lang.Specification
import spock.lang.Subject
import groovy.xml.XmlSlurper

class HtmlBuilderSpec extends Specification {

    HtmlBuilder htmlBuilder
    def bggScraper = Mock(BGGScraper)

    def setup() {
        htmlBuilder = new HtmlBuilder(bggScraper)
    }

    def "build - generates HTML with games"() {
        given:
            def mockXml = '''<items>
                <item objectid="1" objecttype="thing" subtype="boardgame">
                    <status own="1"/>
                    <name>Game 1</name>
                    <thumbnail>https://example.com/game1.jpg</thumbnail>
                </item>
                <item objectid="2" objecttype="thing" subtype="boardgame">
                    <status own="1"/>
                    <name>Game 2</name>
                    <thumbnail>https://example.com/game2.jpg</thumbnail>
                </item>
                <item objectid="3" objecttype="other" subtype="boardgame">
                    <status own="1"/>
                    <name>Game 3</name>
                    <thumbnail>https://example.com/game3.jpg</thumbnail>
                </item>
                <item objectid="4" objecttype="thing" subtype="boardgame">
                    <status own="0"/>
                    <name>Game 4</name>
                    <thumbnail>https://example.com/game4.jpg</thumbnail>
                </item>
                <item objectid="5" objecttype="thing" subtype="other">
                    <status own="1"/>
                    <name>Game 5</name>
                    <thumbnail>https://example.com/game5.jpg</thumbnail>
                </item>
              </items>'''

            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 200, true, true, false)

        then:
            println(result)

            result.contains("<title>testuser's collection</title>")
            result.contains("<img alt='Game 1' title='' src='https://example.com/game1.jpg'")
            result.contains("<img alt='Game 2' title='' src='https://example.com/game2.jpg'")
            result.contains("href='https://boardgamegeek.com/boardgame/1'")
            result.contains("href='https://boardgamegeek.com/boardgame/2'")
    }

    def "build - handles empty collection gracefully"() {
        given:
            def mockXml = '''<items></items>'''
            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 200, true, true, false)

        then:
            println(result)
            result.contains("<body ")
            result.contains("</body>")
            !result.contains("<div class='image'>")
    }

    def "build - hides name overlay when showName is false"() {
        given:
            def mockXml = '''<items>
            <item objectid="1" objecttype="thing" subtype="boardgame">
                <status own="1"/>
                <name>Game 1</name>
                <thumbnail>https://example.com/game1.jpg</thumbnail>
            </item>
          </items>'''
            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 200, false, true, false)

        then:
            println(result)
            !result.contains("<span class='overlay'>Game 1</span>")
    }

    def "build - hides URL when showUrl is false"() {
        given:
            def mockXml = '''<items>
            <item objectid="1" objecttype="thing" subtype="boardgame">
                <status own="1"/>
                <name>Game 1</name>
                <thumbnail>https://example.com/game1.jpg</thumbnail>
            </item>
          </items>'''
            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 200, true, false, false)

        then:
            println(result)
            !result.contains("<a href=")
    }

    def "build - handles large number of games"() {
        given:
            def mockXml = '''<items>'''
            (1..100).each { i ->
                mockXml += """<item objectid="${i}" objecttype="thing" subtype="boardgame">
                            <status own="1"/>
                            <name>Game ${i}</name>
                            <thumbnail>https://example.com/game${i}.jpg</thumbnail>
                          </item>"""
            }
            mockXml += '</items>'

            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 200, true, true, false)

        then:
            println(result)
            (1..100).each { i ->
                result.contains("<img alt='Game ${i}' src='https://example.com/game${i}.jpg'")
            }
    }

    def "build - generates correct image size based on size parameter"() {
        given:
            def mockXml = '''<items>
            <item objectid="1" objecttype="thing" subtype="boardgame">
                <status own="1"/>
                <name>Game 1</name>
                <thumbnail>https://example.com/game1.jpg</thumbnail>
            </item>
          </items>'''
            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def result = htmlBuilder.build("testuser", 300, true, true, false)

        then:
            println(result)
            result.contains('width: 300px')
            result.contains('height: 300px')
    }

    def "build - shuffles games when shuffle flag is true"() {
        given:
            def mockXml = '''<items>'''
            (1..250).each { i ->
                mockXml += """<item objectid="${i}" objecttype="thing" subtype="boardgame">
                            <status own="1"/>
                            <name>Game ${i}</name>
                            <thumbnail>https://example.com/game${i}.jpg</thumbnail>
                          </item>"""
            }
            mockXml += '</items>'

            bggScraper.fetchCollection("testuser") >> new XmlSlurper().parseText(mockXml)

        when:
            def resultBeforeShuffle = htmlBuilder.build("testuser", 200, true, true, false)
            def resultAfterShuffle = htmlBuilder.build("testuser", 200, true, true, true)

            def gamesBeforeShuffle = extractGameOrder(resultBeforeShuffle)
            def gamesAfterShuffle = extractGameOrder(resultAfterShuffle)

        then:
            assert gamesBeforeShuffle != gamesAfterShuffle
    }

    static String richItem(Map a) {
        """<item objectid="${a.id}" objecttype="thing" subtype="boardgame">
             <name>${a.name ?: "Game ${a.id}"}</name>
             <thumbnail>https://cf.geekdo-images.com/t${a.id}.jpg</thumbnail>
             <image>https://cf.geekdo-images.com/i${a.id}.jpg</image>
             <stats><rating value="${a.rating ?: 'N/A'}"/></stats>
             <status own="1"/>
             <numplays>${a.plays ?: 0}</numplays>
           </item>"""
    }

    def "build - weights tiles by plays and serves sharp images to big tiles"() {
        given:
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText(
                    "<items>${richItem(id: 1, plays: 100)}${richItem(id: 2, plays: 1)}</items>")

        when:
            def html = htmlBuilder.build(new WallpaperOptions(username: 'alice', size: 100, weight: TileWeighter.Weight.PLAYS))

        then:
            html.contains("class='tile s3' data-id='1'")
            html.contains("class='tile s1' data-id='2'")
            // a 3×3 tile is 300px wide, so its fallback src is the full image
            html.contains("src='https://cf.geekdo-images.com/i1.jpg'")
            html.contains("src='https://cf.geekdo-images.com/t2.jpg'")
            html.contains("srcset='https://cf.geekdo-images.com/t1.jpg 200w, https://cf.geekdo-images.com/i1.jpg 1200w' sizes='300px'")
            html.contains("grid-auto-flow: row dense")
    }

    def "build - group wall shows owner badges and a legend"() {
        given:
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText("<items>${richItem(id: 1)}</items>")
            bggScraper.fetchCollection("bob") >> new XmlSlurper().parseText("<items>${richItem(id: 1)}${richItem(id: 2)}</items>")

        when:
            def html = htmlBuilder.build(new WallpaperOptions(username: 'alice, bob'))

        then:
            html.contains("<title>alice, bob: group collection</title>")
            html.contains("data-owners='alice,bob'")
            html.contains("<i style='background-color: #e6194b' title='alice'>A</i>")
            html.contains("<i style='background-color: #3cb44b' title='bob'>B</i>")
            html.count("title='alice'>A</i>") == 1
            html.count("title='bob'>B</i>") == 2
            html.contains("<div class='legend'>")
            html.contains('data-owner-colors=\'{"alice":"#e6194b","bob":"#3cb44b"}\'')
    }

    def "build - owner badges can be switched off"() {
        given:
            bggScraper.fetchCollection(_) >> new XmlSlurper().parseText("<items>${richItem(id: 1)}</items>")

        when:
            def html = htmlBuilder.build(new WallpaperOptions(username: 'alice,bob', showOwners: false))

        then:
            !html.contains("<span class='owners'>")
            !html.contains("<div class='legend'>")
    }

    def "build - rainbow order asks for cover colours"() {
        given:
            def colors = Mock(CoverColorService)
            def builder = new HtmlBuilder(new CollectionLoader(bggScraper), colors, Mock(GameWeightService))
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText("<items>${richItem(id: 1)}${richItem(id: 2)}</items>")

        when:
            def html = builder.build(new WallpaperOptions(username: 'alice', order: WallpaperOrder.COLOR))

        then:
            1 * colors.annotate(_) >> { args ->
                args[0].find { it.id == '1' }.color = '#0000ff'
                args[0].find { it.id == '2' }.color = '#ff0000'
            }
            html.indexOf("data-id='2'") < html.indexOf("data-id='1'")
            html.contains("<option value='color' selected='selected'>")
    }

    def "build - BGG weight looks up complexity only when it is needed"() {
        given:
            def weights = Mock(GameWeightService)
            def builder = new HtmlBuilder(new CollectionLoader(bggScraper), Mock(CoverColorService), weights)
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText("<items>${richItem(id: 1)}${richItem(id: 2)}</items>")

        when:
            def html = builder.build(new WallpaperOptions(username: 'alice', weight: TileWeighter.Weight.COMPLEXITY))

        then:
            1 * weights.annotate(_) >> { args -> args[0].find { it.id == '2' }.complexity = 4.1 }
            html.contains("class='tile s3' data-id='2'")
            html.contains("class='tile s1' data-id='1'")

        when:
            builder.build(new WallpaperOptions(username: 'alice', weight: TileWeighter.Weight.BGGRATING))

        then:
            0 * weights.annotate(_)
    }

    def "build - escapes names that contain markup"() {
        given:
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText(
                    "<items>${richItem(id: 1, name: '&lt;script&gt;alert(1)&lt;/script&gt;')}</items>")

        when:
            def html = htmlBuilder.build(new WallpaperOptions(username: 'alice', showName: true))

        then:
            !html.contains('<script>alert(1)')
            html.contains('&lt;script&gt;alert(1)&lt;/script&gt;')
    }

    def "build - includes the export and mosaic tools"() {
        given:
            bggScraper.fetchCollection("alice") >> new XmlSlurper().parseText("<items>${richItem(id: 1)}</items>")

        when:
            def html = htmlBuilder.build(new WallpaperOptions(username: 'alice'))

        then:
            html.contains("id='export-btn'")
            html.contains("id='mosaic-btn'")
            html.contains("<script src='/wallpaper-tools.js'></script>")
            html.contains("initWallpaperTools();")
    }

    def extractGameOrder(String html) {
        def gameOrder = []
        def matcher = (html =~ /<img alt='([^']+)'/)
        matcher.each { match ->
            gameOrder << match[1]
        }
        return gameOrder
    }
}
