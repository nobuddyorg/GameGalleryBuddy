// Starts the built app on port 8090 with a stand-in for BoardGameGeek, so no token is needed and BGG is never called.
import { spawn } from "node:child_process";
import { createServer } from "node:http";
import { fileURLToPath } from "node:url";

const APP_PORT = 8090;
const BGG_PORT = 8091;
const BGG = `http://127.0.0.1:${BGG_PORT}`;

const GAMES = 40;
const game = (id) => `
  <item objecttype="thing" objectid="${id}" subtype="boardgame">
    <name>Game ${id}</name>
    <thumbnail>${BGG}/cover/${id}.svg</thumbnail>
    <image>${BGG}/cover/${id}.svg</image>
    <stats><rating value="${(id % 10) + 1}"><average value="7.5"/></rating></stats>
    <status own="1" prevowned="0"/>
    <numplays>${id}</numplays>
  </item>`;
const collection = `<items>${Array.from({ length: GAMES }, (_, i) => game(i + 1)).join("")}</items>`;
const cover = (id) =>
  `<svg xmlns="http://www.w3.org/2000/svg" width="200" height="200"><rect width="200" height="200" fill="hsl(${id * 9} 60% 30%)"/></svg>`;

const bgg = createServer((request, response) => {
  const id = request.url?.match(/^\/cover\/(\d+)\.svg$/)?.[1];
  if (id) {
    response.writeHead(200, { "Content-Type": "image/svg+xml" });
    response.end(cover(Number(id)));
  } else if (request.url?.startsWith("/collection?")) {
    response.writeHead(200, { "Content-Type": "application/xml" });
    response.end(collection);
  } else {
    response.writeHead(404).end();
  }
});

bgg.listen(BGG_PORT, "127.0.0.1", () => {
  const app = spawn(
    "java",
    [
      "-jar",
      fileURLToPath(
        new URL("../../build/libs/boardgames-0.0.1.jar", import.meta.url),
      ),
      `--server.port=${APP_PORT}`,
    ],
    {
      env: { ...process.env, BGG_API_TOKEN: "stand-in", BGG_API_BASE: BGG },
      stdio: "inherit",
    },
  );
  app.on("exit", (code) => process.exit(code ?? 0));
  for (const signal of ["SIGINT", "SIGTERM"])
    process.on(signal, () => app.kill());
});
