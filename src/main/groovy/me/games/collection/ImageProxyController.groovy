package me.games.collection

import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

import java.util.concurrent.TimeUnit

/**
 * Serves BGG cover images from this site's own origin. The wallpaper's PNG export and
 * photo mosaic draw covers onto a canvas, and a canvas can only be read back if its
 * images are same-origin (or CORS-enabled, which the BGG image CDN doesn't promise).
 *
 * Only images on BGG's image CDN are proxied, so this can't be used to reach anything else.
 */
@RestController
class ImageProxyController {

    static final String ALLOWED_HOST = 'cf.geekdo-images.com'
    static final int MAX_BYTES = 8 * 1024 * 1024

    static boolean isAllowed(String url) {
        if (!url) return false
        try {
            def uri = new URI(url)
            uri.scheme == 'https' && uri.host == ALLOWED_HOST && uri.port == -1 && !uri.userInfo
        } catch (URISyntaxException ignored) {
            false
        }
    }

    protected HttpURLConnection openConnection(String url) {
        (HttpURLConnection) new URL(url).openConnection()
    }

    @GetMapping('/img')
    ResponseEntity<byte[]> image(@RequestParam(name = 'url') String url) {
        if (!isAllowed(url)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build()
        }

        HttpURLConnection conn = openConnection(url)
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 5_000
        conn.readTimeout = 15_000
        try {
            int status = conn.responseCode
            String contentType = conn.contentType
            if (status != 200 || !contentType?.startsWith('image/')) {
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
            }
            byte[] body = readLimited(conn.inputStream)
            if (body == null) {
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
            }
            ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
                    .body(body)
        } catch (IOException ignored) {
            ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
        } finally {
            conn.disconnect()
        }
    }

    /** Reads the whole stream, or returns null if it is larger than {@link #MAX_BYTES}. */
    private static byte[] readLimited(InputStream input) {
        input.withCloseable {
            def out = new ByteArrayOutputStream()
            byte[] buffer = new byte[16 * 1024]
            int read
            while ((read = it.read(buffer)) != -1) {
                out.write(buffer, 0, read)
                if (out.size() > MAX_BYTES) return null
            }
            out.toByteArray()
        }
    }
}
