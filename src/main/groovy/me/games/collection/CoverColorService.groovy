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
 * Works out what each cover looks like, colour-wise, so a collection can be sorted into a
 * rainbow. Covers are downloaded once and their colours are cached by URL, so only the first
 * colour-sorted wallpaper for a collection pays for the downloads.
 *
 * The rainbow is ordered in OKLCH, a colour space where equal steps look equal, using each
 * cover's overall colour. Covers whose overall colour is greyish but that carry a clear
 * accent colour sort by that accent. Tuned on a real 260-game collection: neighbouring covers
 * differ about 39% less than when shuffled (sorting by the accent hue alone managed 12%).
 */
@Component('coverColorService')
class CoverColorService {

    private static final Logger log = LoggerFactory.getLogger(CoverColorService)

    static final int SAMPLE_SIZE = 32
    static final int HUE_BINS = 36
    static final int CACHE_SIZE = 20_000
    static final long OVERALL_TIMEOUT_SECONDS = 45

    /** Overall colours with at least this OKLCH chroma count as colourful. */
    static final double MIN_AVERAGE_CHROMA = 0.02
    /** A greyish cover sorts by its accent if the accent covers this share and is this colourful. */
    static final double MIN_ACCENT_SHARE = 0.15
    static final double MIN_ACCENT_CHROMA = 0.05
    /** Hue bands around the colour wheel; within a band covers run light→dark, then dark→light. */
    static final int HUE_BANDS = 15
    /** Rotates the wheel so it starts between pinks and reds (OKLCH hue of red is about 29°). */
    static final double HUE_START = 20

    private final Map<String, CoverColor> cache = LruCache.synchronizedOf(CACHE_SIZE)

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

    /** Sets the cover colours on every game, downloading uncached covers in parallel. */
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
            CoverColor color = colors.get(game.thumbnailUrl ?: game.imageUrl) ?: CoverColor.UNKNOWN
            game.color = color.average
            game.accentColor = color.accent
            game.accentShare = color.accentShare
        }
    }

    protected CoverColor safeColorOf(String url) {
        try {
            def image = download(url)
            image ? analyse(image) : CoverColor.UNKNOWN
        } catch (Exception e) {
            log.debug("Could not read cover colour of $url", e)
            CoverColor.UNKNOWN
        }
    }

    /**
     * Samples the cover at 32×32 and finds its average colour, plus its accent: the average of
     * the pixels in the most prominent hue band, weighted by saturation and brightness.
     */
    static CoverColor analyse(BufferedImage source) {
        def sample = new BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB)
        def g = sample.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(source, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE, null)
        g.dispose()

        double[] binWeight = new double[HUE_BINS]
        int[] binCount = new int[HUE_BINS]
        double[][] binRgb = new double[HUE_BINS][3]
        double[] sum = new double[3]
        double total = 0
        float[] hsb = new float[3]

        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int rgb = sample.getRGB(x, y)
                int r = (rgb >> 16) & 0xff, gr = (rgb >> 8) & 0xff, b = rgb & 0xff
                sum[0] += r; sum[1] += gr; sum[2] += b
                Color.RGBtoHSB(r, gr, b, hsb)
                double w = hsb[1] * hsb[2]
                if (w < 0.15) continue
                int bin = Math.min(HUE_BINS - 1, (int) (hsb[0] * HUE_BINS))
                binWeight[bin] += w
                binCount[bin]++
                total += w
                binRgb[bin][0] += r * w; binRgb[bin][1] += gr * w; binRgb[bin][2] += b * w
            }
        }

        int pixels = SAMPLE_SIZE * SAMPLE_SIZE
        String average = toHex(new Color((int) (sum[0] / pixels), (int) (sum[1] / pixels), (int) (sum[2] / pixels)))

        // Pool each bin with its neighbours so a hue split across a bin edge still wins.
        int best = (0..<HUE_BINS).max { i ->
            binWeight[(i + HUE_BINS - 1) % HUE_BINS] + binWeight[i] + binWeight[(i + 1) % HUE_BINS]
        }
        if (total < pixels * 0.05 || binWeight[best] == 0) {
            return new CoverColor(average, null, 0d)
        }
        double bestWeight = binWeight[best]
        String accent = toHex(new Color((int) (binRgb[best][0] / bestWeight), (int) (binRgb[best][1] / bestWeight), (int) (binRgb[best][2] / bestWeight)))
        int accentPixels = binCount[(best + HUE_BINS - 1) % HUE_BINS] + binCount[best] + binCount[(best + 1) % HUE_BINS]
        new CoverColor(average, accent, accentPixels / (double) pixels)
    }

    /** The colour you notice: the accent if there is one, else the average. */
    static Color dominantColor(BufferedImage source) {
        def c = analyse(source)
        Color.decode(c.accent ?: c.average)
    }

    static String toHex(Color c) {
        String.format('#%02x%02x%02x', c.red, c.green, c.blue)
    }

    /** sRGB hex → OKLCH as [lightness 0–1, chroma, hue in degrees]. */
    static double[] oklch(String hex) {
        def c = Color.decode(hex)
        double r = linear(c.red), g = linear(c.green), b = linear(c.blue)
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        double lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
        double a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        double bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
        double hue = (Math.toDegrees(Math.atan2(bb, a)) + 360) % 360
        [lightness, Math.hypot(a, bb), hue] as double[]
    }

    private static double linear(int channel) {
        double v = channel / 255d
        v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4)
    }

    /**
     * Sort key for a rainbow: colourful covers by hue band (pink-red → orange → yellow →
     * green → blue → violet), snaking light/dark within bands; then greys from light to dark;
     * then covers whose colour is unknown.
     */
    static double rainbowKey(Game game) {
        if (!game.color) return 300d
        double[] overall = oklch(game.color)
        double lightness = overall[0]
        if (overall[1] >= MIN_AVERAGE_CHROMA) {
            return bandKey(lightness, overall[2])
        }
        if (game.accentColor && game.accentShare >= MIN_ACCENT_SHARE) {
            double[] accent = oklch(game.accentColor)
            if (accent[1] >= MIN_ACCENT_CHROMA) {
                return bandKey(lightness, accent[2])
            }
        }
        100d + (1d - lightness)
    }

    static double rainbowKey(String averageHex) {
        rainbowKey(new Game(color: averageHex))
    }

    private static double bandKey(double lightness, double hue) {
        double shifted = (hue - HUE_START + 360) % 360
        int band = Math.min(HUE_BANDS - 1, (int) (shifted / (360d / HUE_BANDS)))
        double l = Math.max(0d, Math.min(1d, lightness))
        band + (band % 2 == 1 ? l : 1d - l) * 0.999
    }
}
