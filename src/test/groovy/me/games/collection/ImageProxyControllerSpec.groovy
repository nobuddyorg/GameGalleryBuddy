package me.games.collection

import org.springframework.http.HttpStatus
import spock.lang.Specification
import spock.lang.Unroll

class ImageProxyControllerSpec extends Specification {

    static final String COVER = 'https://cf.geekdo-images.com/abc__thumb/img/x=/fit-in/200x150/pic1.jpg'

    def conn = Mock(HttpURLConnection)
    def controller = new ImageProxyController() {
        @Override
        protected HttpURLConnection openConnection(String url) { conn }
    }

    @Unroll
    def "isAllowed(#url) == #allowed"() {
        expect:
            ImageProxyController.isAllowed(url) == allowed

        where:
            url                                              | allowed
            COVER                                            | true
            'https://cf.geekdo-images.com/x__original/img/y=/0x0/filters:format(jpeg)/pic2.jpg' | true
            'http://cf.geekdo-images.com/a.jpg'              | false
            'https://cf.geekdo-images.com.evil.org/a.jpg'    | false
            'https://evil.org/cf.geekdo-images.com/a.jpg'    | false
            'https://user@cf.geekdo-images.com/a.jpg'        | false
            'https://cf.geekdo-images.com:8443/a.jpg'        | false
            'https://169.254.169.254/latest/meta-data'       | false
            'not a url at all'                               | false
            null                                             | false
    }

    def "image - refuses other hosts without connecting"() {
        when:
            def response = controller.image('https://example.org/a.jpg')

        then:
            response.statusCode == HttpStatus.BAD_REQUEST
            0 * conn._
    }

    def "image - passes an image through with long caching"() {
        given:
            conn.responseCode >> 200
            conn.contentType >> 'image/jpeg'
            conn.inputStream >> new ByteArrayInputStream([1, 2, 3] as byte[])

        when:
            def response = controller.image(COVER)

        then:
            response.statusCode == HttpStatus.OK
            response.body == [1, 2, 3] as byte[]
            response.headers.contentType.toString() == 'image/jpeg'
            response.headers.cacheControl.contains('max-age=604800')
    }

    def "image - rejects non-image responses and upstream errors"() {
        given:
            conn.responseCode >> status
            conn.contentType >> type

        expect:
            controller.image(COVER).statusCode == HttpStatus.BAD_GATEWAY

        where:
            status | type
            404    | 'image/jpeg'
            302    | 'image/jpeg'
            200    | 'text/html'
            200    | null
    }

    def "image - rejects oversized images"() {
        given:
            conn.responseCode >> 200
            conn.contentType >> 'image/png'
            conn.inputStream >> new ByteArrayInputStream(new byte[ImageProxyController.MAX_BYTES + 1])

        expect:
            controller.image(COVER).statusCode == HttpStatus.BAD_GATEWAY
    }

    def "image - maps connection failures to 502"() {
        given:
            conn.responseCode >> { throw new IOException('down') }

        expect:
            controller.image(COVER).statusCode == HttpStatus.BAD_GATEWAY
    }
}
