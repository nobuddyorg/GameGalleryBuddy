package me.games.collection

import groovy.json.JsonOutput
import groovy.xml.MarkupBuilder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Component

@Component('htmlBuilder')
class HtmlBuilder {

    /** BGG thumbnails fit into 200×150; anything drawn larger than this uses the full image. */
    static final int THUMBNAIL_WIDTH = 200
    /** Width the browser assumes for BGG's full-size image when picking from srcset. */
    static final int IMAGE_WIDTH = 1200

    static final List<String> OWNER_COLORS = [
            '#e6194b', '#3cb44b', '#ffe119', '#4363d8', '#f58231',
            '#911eb4', '#42d4f4', '#f032e6', '#bfef45', '#fabed4',
    ]

    static final String ICON_URL = 'https://raw.githubusercontent.com/nobuddyorg/nobuddyorg.github.io/refs/heads/main/web-buddy/public/logos/gamegallery.svg'

    final CollectionLoader collectionLoader
    final CoverColorService coverColorService
    final GameWeightService gameWeightService

    @Autowired
    HtmlBuilder(CollectionLoader collectionLoader, CoverColorService coverColorService, GameWeightService gameWeightService) {
        this.collectionLoader = collectionLoader
        this.coverColorService = coverColorService
        this.gameWeightService = gameWeightService
    }

    HtmlBuilder(BGGScraper bggScraper) {
        this(new CollectionLoader(bggScraper), new CoverColorService(), new GameWeightService(bggScraper))
    }

    /** The original parameter list, kept so existing callers keep working. */
    def build(String username, Integer size, Boolean showName, Boolean showUrl, Boolean shuffle, int overflow = 0, int repeat = 0, Boolean includePrevOwned = false) {
        build(new WallpaperOptions(username: username, size: size, showName: showName, showUrl: showUrl,
                order: shuffle ? WallpaperOrder.SHUFFLE : WallpaperOrder.COLLECTION,
                overflow: overflow, repeat: repeat, includePrevOwned: includePrevOwned))
    }

    String build(WallpaperOptions opts) {
        List<String> usernames = opts.usernames
        List<Game> games = collectionLoader.load(usernames, opts.includePrevOwned)

        if (opts.weight == TileWeighter.Weight.COMPLEXITY || opts.order == WallpaperOrder.COMPLEXITY) {
            gameWeightService.annotate(games)
        }
        TileWeighter.apply(games, opts.weight)
        if (opts.order == WallpaperOrder.COLOR) {
            coverColorService.annotate(games)
        }
        opts.order.apply(games)
        games = games * (opts.repeat + 1)

        boolean group = usernames.size() > 1
        Map<String, String> ownerColors = [:]
        usernames.eachWithIndex { name, i -> ownerColors[name] = OWNER_COLORS[i % OWNER_COLORS.size()] }
        boolean badges = group && opts.showOwners
        String displayName = usernames.join(', ')

        def writer = new StringWriter()
        writer.write('<!DOCTYPE html>\n')
        def markup = new MarkupBuilder(writer)

        markup.html(lang: 'en') {
            head {
                meta(charset: 'UTF-8')
                meta(name: 'viewport', content: 'width=device-width, initial-scale=1.0')
                meta(name: 'description', content: 'Board game covers of a BoardGameGeek collection as a wallpaper.')
                title(group ? "$displayName: group collection" : "$displayName's collection")
                link(rel: 'icon', type: 'image/svg+xml', href: ICON_URL)
                style(type: 'text/css') { mkp.yieldUnescaped(css(opts)) }
            }

            body('data-username': displayName,
                    'data-size': opts.size,
                    'data-show-name': opts.showName,
                    'data-owner-colors': JsonOutput.toJson(badges ? ownerColors : [:])) {

                main(class: 'wall') {
                    games.each { Game game ->
                        int px = opts.size * game.span
                        def content = {
                            def imgAttrs = [alt: game.name, title: opts.showName ? '' : game.name,
                                            src: game.sourceFor(px), loading: 'lazy', decoding: 'async']
                            if (game.thumbnailUrl && game.imageUrl) {
                                imgAttrs.srcset = "${game.thumbnailUrl} ${THUMBNAIL_WIDTH}w, ${game.imageUrl} ${IMAGE_WIDTH}w".toString()
                                imgAttrs.sizes = "${px}px".toString()
                            }
                            img(imgAttrs)
                            if (opts.showName) span(class: 'overlay', game.name)
                            if (badges) {
                                span(class: 'owners') {
                                    game.owners.each { member ->
                                        i(style: "background-color: ${ownerColors[member]}", title: member, member.take(1).toUpperCase())
                                    }
                                }
                            }
                        }

                        div(class: "tile s${game.span}",
                                'data-id': game.id,
                                'data-name': game.name,
                                'data-thumb': game.thumbnailUrl ?: '',
                                'data-image': game.imageUrl ?: '',
                                'data-span': game.span,
                                'data-owners': game.owners.join(',')) {
                            if (opts.showUrl) {
                                a(href: "https://boardgamegeek.com/boardgame/${game.id}", target: '_blank', rel: 'noopener') {
                                    content()
                                }
                            } else {
                                content()
                            }
                        }
                    }
                }

                if (badges) {
                    div(class: 'legend') {
                        ownerColors.each { member, color ->
                            span {
                                i(style: "background-color: $color", '')
                                mkp.yield(member)
                            }
                        }
                    }
                }

                div(class: 'bgg-watermark') {
                    img(src: '/powered-by-bgg.png', alt: 'Powered by BoardGameGeek')
                }

                div(id: 'settings-hotzone') {
                    button(id: 'settings-toggle', type: 'button', title: 'Settings', 'aria-label': 'Settings',
                            onclick: "document.getElementById('settings-panel').classList.toggle('open'); document.getElementById('settings-hotzone').classList.toggle('panel-open')", '⚙')
                }

                div(id: 'settings-panel') {
                    form(id: 'settings-form') {
                        div(class: 'field') {
                            label(for: 's-username', 'Username(s)')
                            input(type: 'text', id: 's-username', name: 'username', value: opts.username, required: 'required')
                        }
                        div(class: 'field') {
                            label(for: 's-size', 'Cover Size (px)')
                            input(type: 'number', id: 's-size', name: 'size', value: opts.size, min: '20')
                        }
                        div(class: 'field') {
                            label(for: 's-overflow', 'Overflow (px)')
                            input(type: 'number', id: 's-overflow', name: 'overflow', value: opts.overflow, min: '0')
                        }
                        div(class: 'field') {
                            label(for: 's-repeat', 'Repeat')
                            input(type: 'number', id: 's-repeat', name: 'repeat', value: opts.repeat, min: '0')
                        }
                        selectField(delegate, 's-sort', 'sort', 'Order', SORT_OPTIONS, opts.order.name().toLowerCase())
                        selectField(delegate, 's-weight', 'weight', 'Tile size', WEIGHT_OPTIONS, opts.weight.name().toLowerCase())

                        def checkboxDefs = [
                                [name: 'showName', label: 'Show names', checked: opts.showName],
                                [name: 'showUrl', label: 'Link to BGG', checked: opts.showUrl],
                                [name: 'includePrevOwned', label: 'Include prev. owned', checked: opts.includePrevOwned],
                                [name: 'showOwners', label: 'Owner badges (groups)', checked: opts.showOwners],
                        ]
                        checkboxDefs.each { cb ->
                            def attrs = [type: 'checkbox', id: "s-${cb.name}", name: cb.name]
                            if (cb.checked) attrs.checked = 'checked'
                            div(class: 'checkbox-field') {
                                input(attrs)
                                label(for: "s-${cb.name}", cb.label)
                            }
                        }

                        button(type: 'submit', 'Apply')
                        button(type: 'button', class: 'secondary', onclick: "window.location.href='/'", 'Home')
                    }

                    div(class: 'tools') {
                        h4('Download as PNG')
                        div(class: 'field') {
                            label(for: 'export-preset', 'Resolution')
                            select(id: 'export-preset') {
                                EXPORT_PRESETS.each { value, text -> option(value: value, text) }
                            }
                        }
                        div(class: 'field pair') {
                            input(type: 'number', id: 'export-w', min: '100', max: '8192', 'aria-label': 'Width (px)')
                            span('×')
                            input(type: 'number', id: 'export-h', min: '100', max: '8192', 'aria-label': 'Height (px)')
                        }
                        button(type: 'button', id: 'export-btn', 'Download PNG')

                        h4('Photo mosaic')
                        div(class: 'field') {
                            label(for: 'mosaic-file', 'Picture (stays on your device)')
                            input(type: 'file', id: 'mosaic-file', accept: 'image/*')
                        }
                        div(class: 'field pair') {
                            div {
                                label(for: 'mosaic-cols', 'Covers across')
                                input(type: 'number', id: 'mosaic-cols', value: '48', min: '8', max: '160')
                            }
                            div {
                                label(for: 'mosaic-blend', 'Tint %')
                                input(type: 'number', id: 'mosaic-blend', value: '30', min: '0', max: '80')
                            }
                        }
                        button(type: 'button', id: 'mosaic-btn', 'Build mosaic')
                        p(id: 'tools-status', role: 'status', '')
                    }
                }

                script(src: '/collection-form.js', '')
                script(src: '/wallpaper-tools.js', '')
                script(type: 'text/javascript', "bindCollectionForm('settings-form'); initWallpaperTools();")
            }
        }

        writer.toString()
    }

    static final Map<String, String> SORT_OPTIONS = [
            collection: 'Collection order',
            shuffle   : 'Shuffle',
            color     : 'Rainbow (by cover colour)',
            name      : 'Name',
            plays     : 'Most played',
            rating    : 'My rating',
            bggrating : 'BGG rating',
            complexity: 'BGG weight (heaviest first)',
    ]

    static final Map<String, String> WEIGHT_OPTIONS = [
            none      : 'All equal',
            plays     : 'Bigger = more plays',
            rating    : 'Bigger = my rating',
            bggrating : 'Bigger = BGG rating',
            complexity: 'Bigger = heavier (BGG weight)',
    ]

    static final Map<String, String> EXPORT_PRESETS = [
            screen   : 'This screen',
            '1080p'  : 'Full HD 1920×1080',
            '1440p'  : 'QHD 2560×1440',
            '4k'     : '4K 3840×2160',
            ultrawide: 'Ultrawide 3440×1440',
            phone    : 'Phone lock screen 1179×2556',
            tablet   : 'Tablet 2048×2732',
            custom   : 'Custom',
    ]

    private static void selectField(builder, String id, String name, String labelText, Map<String, String> options, String selected) {
        builder.div(class: 'field') {
            builder.label(for: id, labelText)
            builder.select(id: id, name: name) {
                options.each { value, text ->
                    def attrs = [value: value]
                    if (value == selected) attrs.selected = 'selected'
                    builder.option(attrs, text)
                }
            }
        }
    }

    private static String css(WallpaperOptions opts) {
        int size = opts.size
        int font = Math.max(10, (int) (size / 10))
        int badge = Math.max(14, (int) (size / 8))
        """
            * { margin: 0; padding: 0; }

            html { overflow: auto; }
            ::-webkit-scrollbar { width: 0px; background: transparent; }
            html, body { overflow-x: visible; }

            body {
                background-color: #999999;
                font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            }

            .wall {
                display: grid;
                grid-template-columns: repeat(auto-fill, ${size}px);
                grid-auto-rows: ${size}px;
                grid-auto-flow: row dense;
                width: calc(100% + ${opts.overflow}px);
            }

            .tile {
                position: relative;
                overflow: hidden;
                z-index: 1;
            }
            .tile.s1 { width: ${size}px; height: ${size}px; }
            .tile.s2 { grid-column: span 2; grid-row: span 2; }
            .tile.s3 { grid-column: span 3; grid-row: span 3; }

            .tile a { display: block; width: 100%; height: 100%; text-decoration: none; }

            .tile img {
                display: block;
                width: 100%;
                height: 100%;
                object-fit: cover;
            }

            .overlay {
                position: absolute;
                top: 0;
                left: 0;
                right: 0;
                text-align: center;
                color: #eeeeee;
                text-shadow: 0px 0px 4px #cccccc;
                font-size: ${font}px;
                background-color: rgba(100,100,100,0.5);
            }
            .tile.s2 .overlay { font-size: ${font * 2}px; }
            .tile.s3 .overlay { font-size: ${font * 3}px; }

            .owners {
                position: absolute;
                right: 4px;
                bottom: 4px;
                display: flex;
                gap: 2px;
            }
            .owners i, .legend i {
                display: inline-block;
                width: ${badge}px;
                height: ${badge}px;
                line-height: ${badge}px;
                border-radius: 50%;
                border: 1px solid rgba(0,0,0,0.6);
                font-style: normal;
                font-size: ${(int) (badge * 0.6)}px;
                font-weight: 700;
                text-align: center;
                color: #ffffff;
                text-shadow: 0 0 2px #000000;
            }

            .legend {
                position: fixed;
                left: 12px;
                bottom: 12px;
                z-index: 5000;
                display: flex;
                flex-wrap: wrap;
                gap: 6px 12px;
                max-width: 60vw;
                padding: 6px 10px;
                border-radius: 8px;
                background-color: rgba(255, 255, 255, 0.85);
                color: #17203a;
                font-size: 0.8rem;
            }
            .legend span { display: inline-flex; align-items: center; gap: 5px; }
            .legend i { width: 12px; height: 12px; }

            .bgg-watermark {
                position: fixed;
                bottom: ${(int) (size / 2)}px;
                right: ${(int) (size / 2)}px;
                z-index: 0;
                opacity: 0.8;
                pointer-events: none;
            }

            #settings-hotzone {
                position: fixed;
                top: 0;
                right: 0;
                width: 90px;
                height: 90px;
                z-index: 10000;
                pointer-events: none;
            }

            #settings-toggle {
                position: absolute;
                top: 12px;
                right: 12px;
                width: 36px;
                height: 36px;
                border: none;
                border-radius: 50%;
                background-color: rgba(255, 255, 255, 0.85);
                color: #17203a;
                font-size: 1.1rem;
                cursor: pointer;
                opacity: 0;
                pointer-events: auto;
                transition: opacity 0.15s ease;
            }

            #settings-toggle:hover,
            #settings-toggle:focus-visible,
            #settings-hotzone.panel-open #settings-toggle {
                opacity: 1;
            }

            #settings-panel {
                display: none;
                position: fixed;
                top: 56px;
                right: 12px;
                z-index: 10000;
                width: 240px;
                max-height: calc(100vh - 80px);
                overflow-y: auto;
                padding: 16px;
                border-radius: 8px;
                background-color: rgba(255, 255, 255, 0.95);
                color: #17203a;
                font-size: 0.8rem;
                box-shadow: 0 8px 24px rgba(23, 32, 58, 0.18);
            }

            #settings-panel.open { display: block; }

            #settings-panel label {
                display: block;
                margin-bottom: 3px;
                color: #6a6e7c;
            }

            #settings-panel .field { margin-bottom: 10px; }

            #settings-panel .pair { display: flex; align-items: flex-end; gap: 6px; }
            #settings-panel .pair span { padding-bottom: 6px; }

            #settings-panel input[type="text"],
            #settings-panel input[type="number"],
            #settings-panel select {
                width: 100%;
                box-sizing: border-box;
                padding: 5px 6px;
                border-radius: 4px;
                border: 1px solid #8c8779;
                background-color: #e3e0d8;
                color: #17203a;
            }

            #settings-panel input[type="file"] { width: 100%; font-size: 0.75rem; }

            #settings-panel .checkbox-field {
                display: flex;
                align-items: center;
                gap: 6px;
                min-height: 24px;
                margin-bottom: 4px;
            }

            #settings-panel .checkbox-field label { margin-bottom: 0; }

            #settings-panel button,
            #mosaic-view button {
                width: 100%;
                margin-top: 4px;
                padding: 7px;
                border: none;
                border-radius: 4px;
                background-color: #ad5725;
                color: #ffffff;
                font-weight: 600;
                cursor: pointer;
            }

            #settings-panel button:disabled { opacity: 0.6; cursor: progress; }

            #settings-panel button.secondary,
            #mosaic-view button.secondary {
                margin-top: 6px;
                background-color: #eceae3;
                color: #17203a;
            }

            #settings-panel .tools {
                margin-top: 14px;
                padding-top: 4px;
                border-top: 1px solid #e3e0d8;
            }

            #settings-panel h4 {
                margin: 10px 0 6px;
                font-size: 0.85rem;
            }

            #tools-status {
                margin-top: 8px;
                min-height: 1em;
                color: #6a6e7c;
            }

            #mosaic-view {
                position: fixed;
                inset: 0;
                z-index: 20000;
                display: flex;
                flex-direction: column;
                align-items: center;
                justify-content: center;
                gap: 12px;
                padding: 16px;
                background-color: rgba(23, 32, 58, 0.92);
            }
            #mosaic-view .mosaic-canvas {
                max-width: 100%;
                max-height: calc(100vh - 100px);
                box-shadow: 0 8px 24px rgba(0, 0, 0, 0.4);
            }
            #mosaic-view .mosaic-bar { display: flex; gap: 8px; width: 320px; }
            #mosaic-view .mosaic-bar button { margin-top: 0; }
        """.stripIndent()
    }
}
