package me.games.collection

import groovy.xml.XmlSlurper
import org.springframework.stereotype.Component
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Component('bggScraper')
class BGGScraper {

    private static final Logger log = LoggerFactory.getLogger(BGGScraper)

    private static final int CONNECT_TIMEOUT_MS = 10_000
    private static final int READ_TIMEOUT_MS = 10_000
    private static final int MAX_ATTEMPTS = 20

    static final String API_BASE = 'https://boardgamegeek.com/xmlapi2'
    /** The thing endpoint accepts at most 20 ids per request. */
    static final int MAX_THING_IDS = 20

    String apiToken = System.getenv('BGG_API_TOKEN')
    /** tests/ui points this at a stand-in. */
    String apiBase = System.getenv('BGG_API_BASE') ?: API_BASE

    protected HttpURLConnection openConnection(String urlString) {
        (HttpURLConnection) new URL(urlString).openConnection()
    }

    protected void sleepMs(long ms) {
        sleep(ms)
    }

    /**
     * Fetches the base games of a collection. BGG reports expansions with subtype
     * boardgame too, so only excludesubtype=boardgameexpansion keeps them off the wall.
     */
    def fetchCollection(String username) {
        fetchXml("$apiBase/collection?username=${URLEncoder.encode(username, 'UTF-8')}&excludesubtype=boardgameexpansion&stats=1",
                "BGG collection for '$username'")
    }

    /** Fetches up to {@link #MAX_THING_IDS} games with their statistics (ratings, average weight). */
    def fetchThings(List<String> ids) {
        if (ids.size() > MAX_THING_IDS) {
            throw new IllegalArgumentException("BGG accepts at most $MAX_THING_IDS ids per thing request")
        }
        def encoded = ids.collect { URLEncoder.encode(it, 'UTF-8') }.join(',')
        fetchXml("$apiBase/thing?id=$encoded&stats=1", "BGG things ${ids.join(',')}")
    }

    /**
     * GETs BGG XML, waiting while BGG queues the request (202) and retrying on
     * errors, including throttling (429).
     */
    protected fetchXml(String urlString, String what) {

        if (!apiToken) {
            log.error('BGG_API_TOKEN is not set. Cannot call BoardGameGeek XML API.')
            throw new IllegalStateException('BGG_API_TOKEN is not set')
        }

        String content
        Exception lastError

        for (int attempt = 1; attempt <= MAX_ATTEMPTS && !content; attempt++) {
            try {
                HttpURLConnection conn = openConnection(urlString)
                conn.setRequestMethod('GET')
                conn.setRequestProperty('Authorization', "Bearer $apiToken")
                conn.instanceFollowRedirects = true
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS

                int status = conn.responseCode

                if (status == 202) {
                    sleepMs(5_000)
                    continue
                }

                if (status != 200) {
                    String errorBody = conn.errorStream?.getText('UTF-8')
                    throw new RuntimeException("BGG returned $status: $errorBody")
                }

                content = conn.inputStream.getText('UTF-8')
            } catch (Exception e) {
                lastError = e
                sleepMs(5_000)
            }
        }

        if (!content) {
            throw new IllegalStateException("Failed to fetch $what after $MAX_ATTEMPTS attempts", lastError)
        }

        new XmlSlurper().parseText(content)
    }
}
