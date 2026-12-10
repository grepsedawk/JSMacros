<p align="center">
  <img src="src/main/resources/assets/jsmacros/icon.png" alt="JsMacros" width="128">
</p>

<h1 align="center">JsMacros Reloaded</h1>

<p align="center">
  Script the Minecraft client in JavaScript, Ruby or Python.
</p>

<p align="center">
  <a href="https://grepsedawk.github.io/JSMacros/"><img alt="Docs" src="https://img.shields.io/badge/docs-grepsedawk.github.io%2FJSMacros-e0565f"></a>
  <a href="https://modrinth.com/mod/jsmacros-reloaded"><img alt="Modrinth downloads" src="https://img.shields.io/modrinth/dt/jsmacros-reloaded?logo=modrinth&label=modrinth&color=00af5c"></a>
  <a href="https://github.com/grepsedawk/JSMacros/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/grepsedawk/JSMacros?color=6fa4f2"></a>
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/github/license/grepsedawk/JSMacros"></a>
</p>

<p align="center">
  <a href="https://grepsedawk.github.io/JSMacros/start/install/"><b>Install</b></a> ·
  <a href="https://grepsedawk.github.io/JSMacros/start/first-script/"><b>First script</b></a> ·
  <a href="https://grepsedawk.github.io/JSMacros/guides/examples/"><b>Examples</b></a> ·
  <a href="https://grepsedawk.github.io/JSMacros/api/"><b>API reference</b></a>
</p>

---

JsMacros Reloaded is a Fabric mod that runs scripts inside your Minecraft client. Scripts react to game events (chat messages, ticks, keybinds, packets), read the player and the world, draw on the HUD and in the world, and send chat or commands. The original [JsMacros](https://github.com/wagyourtail/JsMacros) is no longer actively maintained, so this fork carries it forward on current Minecraft versions.

## Getting started

1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version.
2. Grab the jar for your version from [Modrinth](https://modrinth.com/mod/jsmacros-reloaded) or [GitHub releases](https://github.com/grepsedawk/JSMacros/releases) and drop it into your `mods` folder. Each release has one main jar per Minecraft group:

   | Minecraft | Jar group |
   | --- | --- |
   | 26.1, 26.1.1, 26.1.2 | 26.1 |
   | 26.2 | 26.2 |
   | 26.3 | 26.3 |
   | 26.4 | 26.4 |

3. Launch the game and press `K` to open the JsMacros hub.
4. Create a script and bind it to a key or an event.

Scripts live in `config/jsMacros/Macros`. Here is one that toggles a loop each time you press its key, like so:

```js
const name = "ToggleScript";
const enabled = GlobalVars.toggleBoolean(name);
Chat.log(name + (enabled ? " enabled" : " disabled"));

while (GlobalVars.getBoolean(name)) {
    Chat.log("do stuff here...");
    Client.waitTick(20);
}
```

`GlobalVars` keeps the flag between runs, so pressing the key again stops the loop. The [docs](https://grepsedawk.github.io/JSMacros/) walk through events, threads, services, rendering and the full API from there.

See [Minecraft version differences](https://grepsedawk.github.io/JSMacros/start/install/#minecraft-version-differences) for 26.3+ brewing and furnace API limits, and [surfaces](https://grepsedawk.github.io/JSMacros/guides/rendering/#surfaces) for depth-tested layering.

## Languages

- **JavaScript** runs on GraalJS and ships with the mod.
- **Ruby** comes from [jsmacros-ruby](https://modrinth.com/mod/jsmacros-ruby), a companion mod that runs JRuby scripts with the same API in snake_case (`Player.get_player`, `Client.wait_tick`). Install it and [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) in `mods` alongside JsMacros.
- **Python** uses the `jsmacros-python-extension.jar` attached to releases. It's newer and less tested than the other two.

## Editor autocomplete

[Download TypeScript headers](https://grepsedawk.github.io/JSMacros/languages/editor-setup/) for JavaScript autocomplete or TypeScript scripts. The editor setup page covers VS Code, JetBrains editors and Neovim. New [GitHub releases](https://github.com/grepsedawk/JSMacros/releases) include a zip and npm-compatible tarball for each Minecraft profile, generated from that release's API. Python stubs are available on the same setup page.

## Development

You need a JDK to launch Gradle (21 works) and the build utilizes a JDK 25 toolchain, which Gradle will provision if it can't find one.

```sh
./gradlew build            # compile and assemble the jars
./gradlew fabricRunClient  # launch a dev Minecraft client with the mod loaded
./gradlew createDist       # build the distributable jars
```

The build has one target per jar group in the table above. Select one with `-PmcProfile`; omitting it selects 26.4. Each target writes its build products to `build/<profile>` and its distributable jars to `dist/<profile>`.

```sh
./gradlew check createDist checkProfileArtifacts -PmcProfile=<profile>
```

Run the extension tests on their own with `./gradlew :extension:test :extension:graal:js:test :extension:graal:python:test`.

The 26.1 target packages the 26.1, 26.1.1 and 26.1.2 compatibility group. These are build targets, not a claim that every target has passed a client smoke test. CI runs the extension tests, packages every target, and checks the resulting artifacts on pushes and pull requests. Run `fabricRunClient` against the target you are changing for the graphical smoke test.

To prepare an isolated client smoke test for a packaged jar, pass the Minecraft version to test; the script picks the matching profile. This example exercises the 26.1.1 entry in the 26.1 group:

```sh
python3 scripts/smoke-client.py \
  --minecraft-version 26.1.1 \
  --jar dist/26.1/jsmacros-26.1-<version>-fabric.jar \
  --prepare-only
```

Without `--prepare-only`, it launches with the offline `JsMacrosSmoke` account in an isolated `run/<profile>/<minecraft-version>/game` directory. The launcher checks the jar's Fabric metadata before it prepares the client.

For a scripting smoke test, copy `scripts/compatibility-smoke.js` to the isolated client's `config/jsMacros/Macros/index.js` before launch. It logs script startup, tick and key events, then checks world/inventory helpers and registers 2D/3D drawings when you enter a world. The [drawing smoke fixture](scripts/drawing-smoke.md) covers rendering.

The docs site lives in [`website/`](website) (Astro Starlight). The API reference is generated from the Java source, so build it once before running the site locally:

```sh
./gradlew copyWebDoc
cd website && npm install && npm run dev
```

Releases are cut by tagging `vX.Y.Z` (or the older `vX.Y.Z+<mc version>` form) and publishing a GitHub release. CI builds every target from that tag, attaches one main jar per compatibility group, and publishes the corresponding Modrinth versions. More detail is on the [building from source](https://grepsedawk.github.io/JSMacros/project/building/) page.

## License

Fork of [wagyourtail/JsMacros](https://github.com/wagyourtail/JsMacros), licensed [MPL-2.0](LICENSE).
