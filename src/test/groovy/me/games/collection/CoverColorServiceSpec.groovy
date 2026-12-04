package me.games.collection

import spock.lang.Specification

import java.awt.Color
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicInteger

class CoverColorServiceSpec extends Specification {

    static BufferedImage image(Closure paint) {
        def img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB)
        def g = img.createGraphics()
        paint(g)
        g.dispose()
        img
    }

    def "dominantColor - picks the prominent hue rather than the muddy average"() {
        given: "a cover that is mostly dark grey with a big red band"
            def cover = image { g ->
                g.color = new Color(40, 40, 40)
                g.fillRect(0, 0, 64, 64)
                g.color = new Color(220, 20, 20)
                g.fillRect(0, 0, 64, 24)
            }

        when:
            def c = CoverColorService.dominantColor(cover)

        then:
            c.red > 180
            c.green < 60
            c.blue < 60
    }

    def "dominantColor - falls back to the average for colourless covers"() {
        given:
            def cover = image { g ->
                g.color = Color.WHITE
                g.fillRect(0, 0, 64, 64)
            }

        expect:
            CoverColorService.toHex(CoverColorService.dominantColor(cover)) == '#ffffff'
    }

    def "rainbowKey - hues first, then greys light to dark, then unknown"() {
        expect:
            CoverColorService.rainbowKey('#ff0000') < CoverColorService.rainbowKey('#00ff00')
            CoverColorService.rainbowKey('#00ff00') < CoverColorService.rainbowKey('#0000ff')
            CoverColorService.rainbowKey('#0000ff') < CoverColorService.rainbowKey('#eeeeee')
            CoverColorService.rainbowKey('#eeeeee') < CoverColorService.rainbowKey('#222222')
            CoverColorService.rainbowKey('#222222') < CoverColorService.rainbowKey(null)
    }

    def "annotate - downloads each cover once and caches its colour"() {
        given:
            def downloads = new AtomicInteger()
            def service = new CoverColorService() {
                @Override
                protected BufferedImage download(String url) {
                    downloads.incrementAndGet()
                    url.contains('blue') ? image { g -> g.color = Color.BLUE; g.fillRect(0, 0, 64, 64) } : null
                }
            }
            def games = [
                    new Game(id: '1', thumbnailUrl: 'https://cf.geekdo-images.com/blue.jpg'),
                    new Game(id: '2', thumbnailUrl: 'https://cf.geekdo-images.com/broken.jpg'),
                    new Game(id: '3', imageUrl: 'https://cf.geekdo-images.com/blue.jpg'),
            ]

        when:
            service.annotate(games)
            service.annotate(games)

        then:
            downloads.get() == 2
            games*.color == ['#0000ff', null, '#0000ff']
    }

    def "LruCache - forgets the least recently used entry"() {
        given:
            def cache = new CoverColorService.LruCache<String, String>(2)

        when:
            cache.a = '1'
            cache.b = '2'
            cache.get('a')
            cache.c = '3'

        then:
            cache.keySet() as List == ['a', 'c']
    }
}
