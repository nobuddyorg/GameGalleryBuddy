package me.games.collection

import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/")
@CrossOrigin(origins = "*")
class GameRestController {

    static final int MAX_SIZE = 2000
    static final int MAX_REPEAT = 50

    final HtmlBuilder htmlBuilder

    GameRestController(HtmlBuilder htmlBuilder) {
        this.htmlBuilder = htmlBuilder
    }

    @GetMapping('/collection')
    String fetchCollection(
            @RequestParam(name = "username") String username,
            @RequestParam(name = "size", required = false, defaultValue = "150") Integer size,
            @RequestParam(name = "showName", required = false, defaultValue = "false") Boolean showName,
            @RequestParam(name = "showUrl", required = false, defaultValue = "true") Boolean showUrl,
            @RequestParam(name = "shuffle", required = false, defaultValue = "false") Boolean shuffle,
            @RequestParam(name = "overflow", required = false, defaultValue = "0") Integer overflow,
            @RequestParam(name = "repeat", required = false, defaultValue = "0") Integer repeat,
            @RequestParam(name = "includePrevOwned", required = false, defaultValue = "false") Boolean includePrevOwned,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "weight", required = false) String weight,
            @RequestParam(name = "showOwners", required = false, defaultValue = "true") Boolean showOwners) {
        int safeSize = Math.max(20, Math.min(MAX_SIZE, size ?: 150))
        htmlBuilder.build(new WallpaperOptions(
                username: username,
                size: safeSize,
                showName: showName,
                showUrl: showUrl,
                order: WallpaperOrder.parse(sort, shuffle),
                overflow: Math.max(0, Math.min(safeSize, overflow ?: 0)),
                repeat: Math.max(0, Math.min(MAX_REPEAT, repeat ?: 0)),
                includePrevOwned: includePrevOwned,
                weight: TileWeighter.Weight.parse(weight),
                showOwners: showOwners))
    }

    @ExceptionHandler(IllegalArgumentException)
    ResponseEntity<String> badRequest(IllegalArgumentException e) {
        ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.TEXT_PLAIN)
                .body(e.message)
    }
}
