/*
 * Client-side tools for a generated wallpaper:
 *  - PNG export at an exact screen resolution (desktop, 4K, phone lock screen, ...)
 *  - Photo mosaic: rebuild any picture out of the collection's covers
 *
 * Covers are loaded through the site's /img proxy so the canvas stays readable.
 * Nothing the user picks for the mosaic leaves their browser.
 */
(function () {
    'use strict';

    var THUMB_WIDTH = 200;
    var MAX_PARALLEL = 6;
    var MAX_CANVAS_SIDE = 8192;

    var PRESETS = {
        screen: null,
        '1080p': [1920, 1080],
        '1440p': [2560, 1440],
        '4k': [3840, 2160],
        ultrawide: [3440, 1440],
        phone: [1179, 2556],
        tablet: [2048, 2732]
    };

    function $(id) {
        return document.getElementById(id);
    }

    function proxied(url) {
        return '/img?url=' + encodeURIComponent(url);
    }

    function status(text) {
        var el = $('tools-status');
        if (el) el.textContent = text || '';
    }

    function readTiles() {
        return Array.prototype.map.call(document.querySelectorAll('.wall .tile'), function (el) {
            return {
                id: el.dataset.id,
                name: el.dataset.name,
                thumb: el.dataset.thumb,
                image: el.dataset.image,
                span: parseInt(el.dataset.span, 10) || 1,
                owners: (el.dataset.owners || '').split(',').filter(Boolean)
            };
        });
    }

    function settings() {
        var b = document.body.dataset;
        return {
            size: parseInt(b.size, 10) || 150,
            showName: b.showName === 'true',
            username: b.username || 'collection',
            ownerColors: JSON.parse(b.ownerColors || '{}')
        };
    }

    function loadImage(src) {
        return new Promise(function (resolve) {
            if (!src) return resolve(null);
            var img = new Image();
            img.decoding = 'async';
            img.onload = function () { resolve(img); };
            img.onerror = function () { resolve(null); };
            img.src = src;
        });
    }

    /** Loads many images with limited parallelism, reporting progress. */
    function loadAll(srcs, onProgress) {
        var results = new Array(srcs.length);
        var next = 0, done = 0;
        return new Promise(function (resolve) {
            if (!srcs.length) return resolve(results);
            function pump() {
                if (next >= srcs.length) return;
                var i = next++;
                loadImage(srcs[i]).then(function (img) {
                    results[i] = img;
                    done++;
                    if (onProgress) onProgress(done, srcs.length);
                    if (done === srcs.length) resolve(results); else pump();
                });
            }
            for (var k = 0; k < Math.min(MAX_PARALLEL, srcs.length); k++) pump();
        });
    }

    function coverSource(tile, px) {
        var url = px > THUMB_WIDTH && tile.image ? tile.image : (tile.thumb || tile.image);
        return url ? proxied(url) : null;
    }

    /** Draws an image like CSS object-fit: cover. */
    function drawCover(ctx, img, x, y, w, h) {
        var scale = Math.max(w / img.naturalWidth, h / img.naturalHeight);
        var sw = w / scale, sh = h / scale;
        var sx = (img.naturalWidth - sw) / 2, sy = (img.naturalHeight - sh) / 2;
        ctx.drawImage(img, sx, sy, sw, sh, x, y, w, h);
    }

    /**
     * Packs weighted tiles into a cols \u00d7 rows grid without gaps: every empty cell
     * takes the next tile (cycling through the collection), shrunk if its span
     * doesn't fit there. Tiles may run past the bottom edge; the canvas clips them.
     */
    function pack(tiles, cols, rows) {
        var used = [];
        for (var r = 0; r < rows + 3; r++) used.push(new Array(cols).fill(false));
        var placements = [];
        var t = 0;
        function free(r0, c0, s) {
            if (c0 + s > cols) return false;
            for (var r = r0; r < r0 + s; r++)
                for (var c = c0; c < c0 + s; c++)
                    if (used[r][c]) return false;
            return true;
        }
        for (var r0 = 0; r0 < rows; r0++) {
            for (var c0 = 0; c0 < cols; c0++) {
                if (used[r0][c0]) continue;
                var tile = tiles[t++ % tiles.length];
                var s = Math.min(tile.span, 3);
                while (s > 1 && !free(r0, c0, s)) s--;
                for (var r = r0; r < r0 + s; r++)
                    for (var c = c0; c < c0 + s; c++) used[r][c] = true;
                placements.push({tile: tile, row: r0, col: c0, span: s});
            }
        }
        return placements;
    }

    function drawWatermark(ctx, w, h, unit) {
        return loadImage('/powered-by-bgg.png').then(function (logo) {
            if (!logo) return;
            var lw = Math.min(w * 0.18, 280 * unit);
            var lh = lw * logo.naturalHeight / logo.naturalWidth;
            ctx.globalAlpha = 0.8;
            ctx.drawImage(logo, w - lw - 16 * unit, h - lh - 16 * unit, lw, lh);
            ctx.globalAlpha = 1;
        });
    }

    function drawNameOverlay(ctx, name, x, y, w, unit) {
        var fontPx = Math.max(10 * unit, w / 12);
        ctx.font = '600 ' + fontPx + 'px -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif';
        ctx.fillStyle = 'rgba(100,100,100,0.5)';
        ctx.fillRect(x, y, w, fontPx * 1.5);
        ctx.fillStyle = '#eeeeee';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(name, x + w / 2, y + fontPx * 0.75, w - 4 * unit);
    }

    function drawOwners(ctx, owners, colors, x, y, w, unit) {
        var r = Math.max(5 * unit, w / 18);
        owners.forEach(function (owner, i) {
            ctx.beginPath();
            ctx.arc(x + w - r * 1.4 - i * r * 2.2, y + r * 1.4, r, 0, Math.PI * 2);
            ctx.fillStyle = colors[owner] || '#ffffff';
            ctx.fill();
            ctx.lineWidth = Math.max(1, unit);
            ctx.strokeStyle = 'rgba(0,0,0,0.6)';
            ctx.stroke();
        });
    }

    function download(canvas, filename) {
        return new Promise(function (resolve) {
            canvas.toBlob(function (blob) {
                var a = document.createElement('a');
                a.href = URL.createObjectURL(blob);
                a.download = filename;
                document.body.appendChild(a);
                a.click();
                a.remove();
                setTimeout(function () { URL.revokeObjectURL(a.href); }, 10000);
                resolve();
            }, 'image/png');
        });
    }

    function slug(text) {
        return text.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || 'collection';
    }

    // ---------- PNG export ----------

    function exportScale(preset, w, h) {
        if (preset === 'screen') return window.devicePixelRatio || 1;
        // Covers take the same share of the screen's short side as on a 1080p display.
        return Math.max(1, Math.min(w, h) / 1080);
    }

    function applyPreset() {
        var preset = $('export-preset').value;
        var dims = PRESETS[preset];
        if (preset === 'screen') {
            var dpr = window.devicePixelRatio || 1;
            dims = [Math.round(screen.width * dpr), Math.round(screen.height * dpr)];
        }
        if (dims) {
            $('export-w').value = dims[0];
            $('export-h').value = dims[1];
        }
    }

    function exportPng() {
        var cfg = settings();
        var tiles = readTiles();
        if (!tiles.length) return status('No covers to export.');
        var w = Math.min(MAX_CANVAS_SIDE, parseInt($('export-w').value, 10) || 0);
        var h = Math.min(MAX_CANVAS_SIDE, parseInt($('export-h').value, 10) || 0);
        if (w < 100 || h < 100) return status('Pick a size of at least 100\u00d7100.');

        var unit = exportScale($('export-preset').value, w, h);
        var cell = Math.max(8, Math.round(cfg.size * unit));
        var cols = Math.max(1, Math.ceil(w / cell));
        var rows = Math.ceil(h / cell);
        var placements = pack(tiles, cols, rows);

        var srcs = [], index = {};
        placements.forEach(function (p) {
            var src = coverSource(p.tile, cell * p.span);
            if (src && !(src in index)) { index[src] = srcs.length; srcs.push(src); }
            p.src = src;
        });

        $('export-btn').disabled = true;
        return loadAll(srcs, function (done, total) {
            status('Loading covers ' + done + '/' + total + '\u2026');
        }).then(function (images) {
            status('Drawing\u2026');
            var canvas = document.createElement('canvas');
            canvas.width = w;
            canvas.height = h;
            var ctx = canvas.getContext('2d');
            ctx.imageSmoothingQuality = 'high';
            ctx.fillStyle = '#999999';
            ctx.fillRect(0, 0, w, h);
            placements.forEach(function (p) {
                var img = p.src ? images[index[p.src]] : null;
                var x = p.col * cell, y = p.row * cell, size = cell * p.span;
                if (img) drawCover(ctx, img, x, y, size, size);
                if (cfg.showName) drawNameOverlay(ctx, p.tile.name, x, y, size, unit);
                if (p.tile.owners.length && Object.keys(cfg.ownerColors).length > 1) {
                    drawOwners(ctx, p.tile.owners, cfg.ownerColors, x, y, size, unit);
                }
            });
            return drawWatermark(ctx, w, h, unit).then(function () {
                return download(canvas, 'gamegallery-' + slug(cfg.username) + '-' + w + 'x' + h + '.png');
            });
        }).then(function () {
            status('Saved ' + w + '\u00d7' + h + ' PNG.');
        }).catch(function (e) {
            status('Export failed: ' + e.message);
        }).then(function () {
            $('export-btn').disabled = false;
        });
    }

    // ---------- Photo mosaic ----------

    function srgbToLinear(v) {
        v /= 255;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** sRGB -> CIE Lab, so colour distances match what the eye sees. */
    function toLab(r, g, b) {
        var R = srgbToLinear(r), G = srgbToLinear(g), B = srgbToLinear(b);
        var x = (R * 0.4124 + G * 0.3576 + B * 0.1805) / 0.95047;
        var y = (R * 0.2126 + G * 0.7152 + B * 0.0722);
        var z = (R * 0.0193 + G * 0.1192 + B * 0.9505) / 1.08883;
        function f(t) { return t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 16 / 116; }
        var fx = f(x), fy = f(y), fz = f(z);
        return [116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)];
    }

    function distance(a, b) {
        var dl = a[0] - b[0], da = a[1] - b[1], db = a[2] - b[2];
        return Math.sqrt(dl * dl + da * da + db * db);
    }

    /** Scales an image down in halving steps so each pixel is a fair average of its area. */
    function downscale(img, w, h) {
        var cur = img, cw = img.naturalWidth || img.width, ch = img.naturalHeight || img.height;
        while (cw / 2 > w && ch / 2 > h) {
            cw = Math.ceil(cw / 2);
            ch = Math.ceil(ch / 2);
            var step = document.createElement('canvas');
            step.width = cw;
            step.height = ch;
            step.getContext('2d').drawImage(cur, 0, 0, cw, ch);
            cur = step;
        }
        var out = document.createElement('canvas');
        out.width = w;
        out.height = h;
        var ctx = out.getContext('2d');
        ctx.imageSmoothingQuality = 'high';
        ctx.drawImage(cur, 0, 0, w, h);
        return ctx.getImageData(0, 0, w, h).data;
    }

    function averageLab(img) {
        var data = downscale(img, 4, 4);
        var r = 0, g = 0, b = 0;
        for (var i = 0; i < data.length; i += 4) { r += data[i]; g += data[i + 1]; b += data[i + 2]; }
        var n = data.length / 4;
        return toLab(r / n, g / n, b / n);
    }

    function loadLocalFile(file) {
        return new Promise(function (resolve, reject) {
            var url = URL.createObjectURL(file);
            var img = new Image();
            img.onload = function () { resolve(img); };
            img.onerror = function () { URL.revokeObjectURL(url); reject(new Error('That file is not an image.')); };
            img.src = url;
        });
    }

    function buildMosaic() {
        var file = $('mosaic-file').files[0];
        if (!file) return status('Choose a picture first.');
        var cols = Math.max(8, Math.min(160, parseInt($('mosaic-cols').value, 10) || 48));
        var blend = Math.max(0, Math.min(80, parseInt($('mosaic-blend').value, 10) || 0)) / 100;

        var unique = {};
        readTiles().forEach(function (t) { if (t.thumb || t.image) unique[t.id] = t; });
        var covers = Object.keys(unique).map(function (k) { return unique[k]; });
        if (covers.length < 8) return status('A mosaic needs at least 8 covers.');

        $('mosaic-btn').disabled = true;
        var target;
        loadLocalFile(file).then(function (img) {
            target = img;
            return loadAll(covers.map(function (c) { return coverSource(c, THUMB_WIDTH); }), function (done, total) {
                status('Analysing covers ' + done + '/' + total + '\u2026');
            });
        }).then(function (images) {
            status('Matching\u2026');
            var palette = [];
            images.forEach(function (img) {
                if (img) palette.push({img: img, lab: averageLab(img), uses: 0});
            });
            if (palette.length < 8) throw new Error('Could not load enough covers.');

            var rows = Math.max(1, Math.round(cols * target.naturalHeight / target.naturalWidth));
            var pixels = downscale(target, cols, rows);
            var grid = new Array(cols * rows);
            // Repeats cost a little, so the mosaic uses the whole shelf instead of the same few covers.
            var repeatCost = 1.5;

            for (var r = 0; r < rows; r++) {
                for (var c = 0; c < cols; c++) {
                    var i = (r * cols + c) * 4;
                    var lab = toLab(pixels[i], pixels[i + 1], pixels[i + 2]);
                    var left = c > 0 ? grid[r * cols + c - 1].cover : null;
                    var up = r > 0 ? grid[(r - 1) * cols + c].cover : null;
                    var best = null, bestCost = Infinity;
                    palette.forEach(function (p) {
                        if (p === left || p === up) return;
                        var cost = distance(lab, p.lab) + repeatCost * p.uses;
                        if (cost < bestCost) { bestCost = cost; best = p; }
                    });
                    best.uses++;
                    grid[r * cols + c] = {cover: best, rgb: [pixels[i], pixels[i + 1], pixels[i + 2]]};
                }
            }

            var cell = Math.max(16, Math.min(96, Math.floor(4096 / cols)));
            var canvas = document.createElement('canvas');
            canvas.width = cols * cell;
            canvas.height = rows * cell;
            var ctx = canvas.getContext('2d');
            ctx.imageSmoothingQuality = 'high';
            grid.forEach(function (g, k) {
                var x = (k % cols) * cell, y = Math.floor(k / cols) * cell;
                drawCover(ctx, g.cover.img, x, y, cell, cell);
                if (blend > 0) {
                    ctx.globalAlpha = blend;
                    ctx.fillStyle = 'rgb(' + g.rgb.join(',') + ')';
                    ctx.fillRect(x, y, cell, cell);
                    ctx.globalAlpha = 1;
                }
            });
            showMosaic(canvas);
            status('Mosaic built from ' + palette.length + ' covers.');
        }).catch(function (e) {
            status('Mosaic failed: ' + e.message);
        }).then(function () {
            $('mosaic-btn').disabled = false;
        });
    }

    function showMosaic(canvas) {
        var old = $('mosaic-view');
        if (old) old.remove();
        var view = document.createElement('div');
        view.id = 'mosaic-view';
        canvas.className = 'mosaic-canvas';
        var bar = document.createElement('div');
        bar.className = 'mosaic-bar';
        var save = document.createElement('button');
        save.type = 'button';
        save.textContent = 'Download PNG';
        save.onclick = function () {
            download(canvas, 'gamegallery-mosaic-' + slug(settings().username) + '.png');
        };
        var close = document.createElement('button');
        close.type = 'button';
        close.className = 'secondary';
        close.textContent = 'Close';
        close.onclick = function () { view.remove(); };
        bar.appendChild(save);
        bar.appendChild(close);
        view.appendChild(canvas);
        view.appendChild(bar);
        document.body.appendChild(view);
    }

    window.initWallpaperTools = function () {
        if (!$('export-btn')) return;
        $('export-preset').addEventListener('change', applyPreset);
        ['export-w', 'export-h'].forEach(function (id) {
            $(id).addEventListener('input', function () { $('export-preset').value = 'custom'; });
        });
        $('export-btn').addEventListener('click', exportPng);
        $('mosaic-btn').addEventListener('click', buildMosaic);
        applyPreset();
    };

    // Exposed for tests.
    window.WallpaperTools = {pack: pack, toLab: toLab, exportScale: exportScale};
})();
