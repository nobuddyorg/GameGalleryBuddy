package me.games.collection

import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import spock.lang.Specification

class GameRestControllerSpec extends Specification {

    def htmlBuilder = Mock(HtmlBuilder, constructorArgs: [Mock(BGGScraper)])
    def controller = new GameRestController(htmlBuilder)

    def setup() {
        def request = new MockHttpServletRequest()
        def response = new MockHttpServletResponse()
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response))
    }

    def "fetchCollection - all params customized"() {
        when:
            def result = controller.fetchCollection("alice,bob", 42, true, false, false, 5, 2, true, "color", "plays", false)

        then:
            1 * htmlBuilder.build({ WallpaperOptions o ->
                o.username == "alice,bob" && o.size == 42 && o.showName && !o.showUrl &&
                        o.order == WallpaperOrder.COLOR && o.overflow == 5 && o.repeat == 2 &&
                        o.includePrevOwned && o.weight == TileWeighter.Weight.PLAYS && !o.showOwners
            }) >> "<html>Custom</html>"
            result == "<html>Custom</html>"
    }

    def "fetchCollection - legacy shuffle flag still shuffles when no sort is given"() {
        when:
            controller.fetchCollection("alice", 150, false, true, true, 0, 0, false, null, null, true)

        then:
            1 * htmlBuilder.build({ WallpaperOptions o -> o.order == WallpaperOrder.SHUFFLE && o.weight == TileWeighter.Weight.NONE }) >> "ok"
    }

    def "fetchCollection - clamps size, overflow and repeat"() {
        when:
            controller.fetchCollection("alice", 99_999, false, true, false, 99_999, 10_000, false, "nonsense", "nonsense", true)

        then:
            1 * htmlBuilder.build({ WallpaperOptions o ->
                o.size == GameRestController.MAX_SIZE && o.overflow == GameRestController.MAX_SIZE &&
                        o.repeat == GameRestController.MAX_REPEAT && o.order == WallpaperOrder.COLLECTION
            }) >> "ok"
    }

    def "badRequest - turns invalid input into a 400"() {
        when:
            def response = controller.badRequest(new IllegalArgumentException("too many"))

        then:
            response.statusCode == HttpStatus.BAD_REQUEST
            response.body == "too many"
    }
}
