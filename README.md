# GameGalleryBuddy

**Your board game shelf, as a wallpaper.** Enter a [BoardGameGeek](https://boardgamegeek.com) username and GameGalleryBuddy tiles every game cover from that collection into one wallpaper page. Use it as a desktop background, a second-screen display or a poster.

**Live:** [gamegallery.nobuddy.org](https://gamegallery.nobuddy.org/)

<img src="src/main/resources/static/powered-by-bgg.png" alt="Powered by BGG" width="140">

![Start page](docs/start-page.png)

## Features

- **Any public collection:** Type a BGG username, click **Generate Wallpaper**, done. No sign-up. Expansions are left out, so the wall shows base games only.
- **Your shelf by love:** Make the games you play most take up 2×2 or 3×3 tiles. You can also size them by your own rating, the BGG community rating or the BGG weight (complexity). Your favourites, or your heaviest games, stand out at a glance.
- **Rainbow shelf:** Sort the covers by their dominant colour for a gradient wall. You can also sort by name, plays, your rating, BGG rating or BGG weight, shuffle, or keep the collection's order.
- **Group walls:** Enter several usernames separated by commas to combine a game group's, club's or café's collections. Each cover shows coloured badges for its owners, with a legend.
- **Download as PNG:** Export the wallpaper at an exact resolution: this screen, Full HD, QHD, 4K, ultrawide, a phone lock screen, a tablet or a custom size. The export fills the whole frame without gaps.
- **Photo mosaic:** Pick any picture and rebuild it from your own covers, then download it. The picture never leaves your browser.
- **Sharp covers:** Small tiles use BGG's thumbnails. Big tiles and high-DPI screens get the full-size cover image.
- **Tunable layout:** Cover size, overflow past the screen edges and repeat passes for large displays.
- **Optional overlays:** Show game names on the covers, or make each cover link to its BGG page.
- **Previously owned:** Include games marked as _previously owned_. Owned games are always included.
- **Adjust in place:** Hover the top-right corner of a wallpaper to open the settings panel (⚙), change options and hit **Apply** to regenerate. The PNG download and the photo mosaic are in the same panel.
- **Shareable URLs:** Every wallpaper is a plain `/collection` URL with query parameters (see [Parameters](#parameters)).

## Using the Live Site

1. Open [gamegallery.nobuddy.org](https://gamegallery.nobuddy.org/).
2. Enter your BGG username and adjust the options if you like.
3. Click **Generate Wallpaper**.
4. Bookmark the result, or use the settings panel (⚙) to tweak it.

Try the example wallpaper for the user `besessener`:

```
https://gamegallery.nobuddy.org/collection?username=besessener&size=85&showName=no&showUrl=no&shuffle=yes&overflow=20&repeat=1
```

The same collection as a rainbow, with the most played games enlarged:

```
https://gamegallery.nobuddy.org/collection?username=besessener&size=85&sort=color&weight=plays
```

![Wall preview](https://user-images.githubusercontent.com/8039350/124144974-b876c480-da8c-11eb-9cc0-76a2c350bf6b.png)

## Parameters

The form and settings panel cover all of these. They also work directly as `/collection` query parameters.

| Parameter          | Required | Default | Description                                                                              |
| ------------------ | -------- | ------- | ---------------------------------------------------------------------------------------- |
| `username`         | ✅ Yes   | —       | BGG username of the collection owner. Several names separated by commas (up to 10) make a group wall. |
| `size`             | ❌ No    | `150`   | Size (in pixels) of each board game cover on the wallpaper.                              |
| `showName`         | ❌ No    | `false` | Whether to display the game name as an overlay on the image.                             |
| `showUrl`          | ❌ No    | `true`  | Whether to make game images clickable, linking to their BGG pages.                       |
| `sort`             | ❌ No    | `collection` | Order of the covers: `collection`, `shuffle`, `color` (rainbow), `name`, `plays`, `rating` (yours), `bggrating` or `complexity` (BGG weight, heaviest first). |
| `weight`           | ❌ No    | `none`  | Tile size: `none` (all equal); `plays` (most played games get bigger tiles); `rating` (your rating ≥ 8 gets 2×2, ≥ 9 gets 3×3); `bggrating` (BGG average ≥ 7.5 gets 2×2, ≥ 8 gets 3×3); `complexity` (BGG weight ≥ 2.5 gets 2×2, ≥ 3.5 gets 3×3). |
| `showOwners`       | ❌ No    | `true`  | On group walls, show coloured owner badges on each cover and a legend.                   |
| `shuffle`          | ❌ No    | `false` | Older form of `sort=shuffle`; used only when `sort` isn't given.                         |
| `overflow`         | ❌ No    | `0`     | Allows images to overflow the container edges, in pixels.                                |
| `repeat`           | ❌ No    | `0`     | Repeats the image list `(repeat + 1)` times to extend the wallpaper (at most 50).        |
| `includePrevOwned` | ❌ No    | `false` | Also include games marked as _previously owned_ on BGG. Owned games are always included. |

BGG weight isn't part of BGG's collection data, so `complexity` looks it up for each game, 20 games per request, about 2 seconds apart. The first such wallpaper of a large collection takes a while; the weights are then cached.

## Run It Yourself

The hosted site is the easiest way to use GameGalleryBuddy. To run your own copy (Spring Boot, Java 21), you need a BoardGameGeek API token:

1. Generate a token at [boardgamegeek.com/applications](https://boardgamegeek.com/applications).
2. Create a `.env` file in the project root:

   ```env
   BGG_API_TOKEN=your-token-here
   ```

3. Start the app and choose Docker, Gradle or tests-only:

   ```bash
   ./run.sh
   ```

4. Open <http://localhost:8080/>.

### Accessibility and Lighthouse checks

CI checks the start page and the wallpaper with its settings against WCAG 2.2 AA (axe) and against the Lighthouse budgets in [`tests/ui/lighthouserc.json`](tests/ui/lighthouserc.json). A small stand-in answers for BoardGameGeek, so no token is needed. To run them yourself (Java 21 and Node.js 22.19 or newer):

```bash
./gradlew bootJar
cd tests/ui
npm ci
npx playwright install chromium
npm test
npm run lighthouse   # uses Chrome, or the browser in CHROME_PATH
```

If you put your copy online, change the legal notice link in `src/main/resources/static/index.html`: it names the operator of the original site.

Deployment recipes (Terraform and Ansible) live in [`deploy/`](deploy).

## Contributing

GameGalleryBuddy is a personal hobby project and doesn't accept outside pull requests, issues or feature requests; they are closed without review. Want to change something? Fork it — the MIT License allows it. See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

This project is licensed under the [MIT License](LICENSE). Game data and cover images come from [BoardGameGeek](https://boardgamegeek.com).
