package me.games.collection

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

import javax.imageio.ImageIO
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Finds the dominant colour of each cover so a collection can be sorted into a rainbow.
 * Covers are downloaded once and their colour is cached by URL, so only the first
 * colour-sorted wallpaper for a collection pays for the downloads.
 */
@Component('coverColorService')
class CoverColorService {

    private static final Logger log = LoggerFactory.getLogger(CoverColorService)

    static final int SAMPLE_SIZE = 32
    static final int HUE_BINS = 36
    static final int CACHE_SIZE = 20_000
    static final long OVERALL_TIMEOUT_SECONDS = 45

    /** Marks a cover whose colour could not be read, so it isn't downloaded again. */
    private static final String UNKNOWN = ''

    /** Least-recently-used map that forgets the oldest entry once it holds more than maxSize. */
    static class LruCache<K, V> extends LinkedHashMap<K, V> {
        final int maxSize

        LruCache(int maxSize) {
            super(1024, 0.75f, true)
            this.maxSize = maxSize
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            this.size() > maxSize
        }
    }

    private final Map<String, String> cache = Collections.synchronizedMap(new LruCache<String, String>(CACHE_SIZE))

    private final ExecutorService pool = Executors.newFixedThreadPool(8, { Runnable r ->
        Thread t = new Thread(r, 'cover-color')
        t.daemon = true
        t
    })

    protected BufferedImage download(String url) {
        if (!ImageProxyController.isAllowed(url)) return null
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection()
        conn.connectTimeout = 5_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = false
        try {
            conn.responseCode == 200 ? conn.inputStream.withCloseable { ImageIO.read(it) } : null
        } finally {
            conn.disconnect()
        }
    }

    /** Sets {@link Game#color} on every game, downloading uncached covers in parallel. */
    void annotate(List<Game> games) {
        // Locals, so the tasks don't depend on private member lookup from inside closures.
        def colors = cache
        def service = this
        def logger = log
        def missing = games.collect { it.thumbnailUrl ?: it.imageUrl }.findAll { it && !colors.containsKey(it) }.unique()
        if (missing) {
            List<Callable<Void>> tasks = missing.collect { url ->
                ({ ->
                    try {
                        colors.put(url, service.safeColorOf(url))
                    } catch (Throwable t) {
                        logger.warn("Could not analyse cover $url", t)
                    }
                    null
                } as Callable<Void>)
            }
            pool.invokeAll(tasks, OVERALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        }
        games.each { game ->
            def color = cache.get(game.thumbnailUrl ?: game.imageUrl)
            game.color = color ?: null
        }
    }

    protected String safeColorOf(String url) {
        try {
            def image = download(url)
            image ? toHex(dominantColor(image)) : UNKNOWN
        } catch (Exception e) {
            log.debug("Could not read cover colour of $url", e)
            UNKNOWN
        }
    }

    /**
     * The average of the pixels in the most prominent hue band, weighted by saturation and
     * brightness. A plain average turns most covers brown; this picks the colour you notice.
     * Covers without a meaningful hue (black, white, grey) return their average grey.
     */
    static Color dominantColor(BufferedImage source) {
        def sample = new BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB)
        def g = sample.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(source, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE, null)
        g.dispose()

        double[] binWeight = new double[HUE_BINS]
        double[][] binRgb = new double[HUE_BINS][3]
        double[] grey = new double[3]
        double total = 0
        float[] hsb = new float[3]

        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int rgb = sample.getRGB(x, y)
                int r = (rgb >> 16) & 0xff, gr = (rgb >> 8) & 0xff, b = rgb & 0xff
                grey[0] += r; grey[1] += gr; grey[2] += b
                Color.RGBtoHSB(r, gr, b, hsb)
                double w = hsb[1] * hsb[2]
                if (w < 0.15) continue
                int bin = Math.min(HUE_BINS - 1, (int) (hsb[0] * HUE_BINS))
                binWeight[bin] += w
                total += w
                binRgb[bin][0] += r * w; binRgb[bin][1] += gr * w; binRgb[bin][2] += b * w
            }
        }

        int pixels = SAMPLE_SIZE * SAMPLE_SIZE
        // Pool each bin with its neighbours so a hue split across a bin edge still wins.
        int best = (0..<HUE_BINS).max { i ->
            binWeight[(i + HUE_BINS - 1) % HUE_BINS] + binWeight[i] + binWeight[(i + 1) % HUE_BINS]
        }
        if (total < pixels * 0.05 || binWeight[best] == 0) {
            return new Color((int) (grey[0] / pixels), (int) (grey[1] / pixels), (int) (grey[2] / pixels))
        }
        double bestWeight = binWeight[best]
        new Color((int) (binRgb[best][0] / bestWeight), (int) (binRgb[best][1] / bestWeight), (int) (binRgb[best][2] / bestWeight))
    }

    static String toHex(Color c) {
        String.format('#%02x%02x%02x', c.red, c.green, c.blue)
    }

    /**
     * Sort key for a rainbow: colourful covers by hue (red → violet), then greys from
     * light to dark, then covers whose colour is unknown.
     */
    static double rainbowKey(String hex) {
        if (!hex) return 3d
        def c = Color.decode(hex)
        float[] hsb = Color.RGBtoHSB(c.red, c.green, c.blue, null)
        if (hsb[1] < 0.2 || hsb[2] < 0.15) {
            return 1d + (1d - hsb[2])
        }
        hsb[0] as double
    }
}
