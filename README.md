<p align="center">
  <img src="src/main/resources/assets/jsmacros/icon.png" alt="JsMacros 26+" width="128">
</p>

<h1 align="center">JsMacros 26+</h1>

<p align="center">
  Script the Minecraft client in JavaScript, Ruby, Python, or Rust.
</p>

<p align="center">
  <a href="https://jsmacros.com/"><img alt="Docs" src="https://img.shields.io/badge/docs-jsmacros.com-e0565f"></a>
  <a href="https://modrinth.com/mod/jsmacros-reloaded"><img alt="Modrinth downloads" src="https://img.shields.io/modrinth/dt/jsmacros-reloaded?logo=modrinth&label=modrinth&color=00af5c"></a>
  <a href="https://github.com/grepsedawk/JSMacros/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/grepsedawk/JSMacros?color=6fa4f2"></a>
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/github/license/grepsedawk/JSMacros"></a>
</p>

<p align="center">
  <a href="https://jsmacros.com/start/install/"><b>Install</b></a> ·
  <a href="https://jsmacros.com/start/first-script/"><b>First script</b></a> ·
  <a href="https://jsmacros.com/guides/examples/"><b>Examples</b></a> ·
  <a href="https://jsmacros.com/api/"><b>API reference</b></a>
</p>

---

JsMacros 26+ is a Fabric mod that runs scripts inside your Minecraft client. Scripts react to game events (chat messages, ticks, keybinds, packets), read the player and the world, draw on the HUD and in the world, and send chat or commands. Full documentation, install guides, examples, and the API reference live at [jsmacros.com](https://jsmacros.com/). The original [JsMacros](https://github.com/wagyourtail/JsMacros) is no longer actively maintained, so this fork carries it forward on current Minecraft versions.

## Getting started

1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version.
2. Grab `jsmacros-<version>-fabric.jar` from [Modrinth](https://modrinth.com/mod/jsmacros-reloaded) or [GitHub releases](https://github.com/grepsedawk/JSMacros/releases) and drop it into your `mods` folder. The same jar works on Minecraft 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, and 26.4.1. Remove the old JsMacros jar first.

   Fabric Loader needs to be at least 0.19.3 on 26.1 and 26.2, 0.19.5 on 26.3, and 0.20.1 on 26.4 and 26.4.1.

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

`GlobalVars` keeps the flag between runs, so pressing the key again stops the loop. The [docs](https://jsmacros.com/) walk through events, threads, services, rendering, and the full API from there.

See [Minecraft version differences](https://jsmacros.com/start/install/#minecraft-version-differences) for 26.3+ brewing and furnace API limits, and [surfaces](https://jsmacros.com/guides/rendering/#surfaces) for depth-tested layering.

## Languages

- **JavaScript** runs on GraalJS and is bundled in the jar ([JavaScript docs](https://jsmacros.com/languages/javascript/)).
- **Ruby** comes from [jsmacros-ruby](https://modrinth.com/mod/jsmacros-ruby) ([GitHub](https://github.com/grepsedawk/jsmacros-ruby), [Ruby docs](https://jsmacros.com/languages/ruby/)), a companion mod that runs JRuby scripts with the same API in snake_case (`Player.get_player`, `Client.wait_tick`). Install it and [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) in `mods` alongside JsMacros.
- **Python** comes from [jsmacros-python](https://github.com/grepsedawk/jsmacros-python/releases) (`v1.0.0`, [Python docs](https://jsmacros.com/languages/python/)), a companion mod bundling GraalPy 24.0.1 and LLVM (dev builds also appear on [`main`](https://github.com/grepsedawk/jsmacros-python/actions/workflows/build.yml?query=branch%3Amain); submitted to Modrinth, awaiting review). Python 1.0.0 requires JsMacros 2.5.x, Java 25, and Fabric Loader 0.19.3+, and does not need Fabric Language Kotlin.
- **Rust** comes from [jsmacros-rust](https://github.com/grepsedawk/jsmacros-rust/releases) (`v0.2.0`, [Rust docs](https://jsmacros.com/languages/rust/)), a companion mod with dev builds on [GitHub Actions](https://github.com/grepsedawk/jsmacros-rust/actions/workflows/release.yml) (submitted to Modrinth, awaiting review). Put the jar in `mods` and keep `rustc` 1.80+ on your Minecraft launcher's `PATH`. It targets JsMacros 2.5+ with the full typed API, cached builds, `rust-analyzer` support, and optional `Cargo.toml` projects, and needs no Fabric Language Kotlin.

As of 2.5.0, JsMacros no longer loads extension jars from `config/jsMacros/Extensions`. Extensions now come from Fabric mods, so if you used the old Python extension jar, delete it and install the Python mod instead.

## Editor autocomplete

[Editor setup](https://jsmacros.com/languages/editor-setup/) covers JavaScript autocomplete and TypeScript in VS Code, JetBrains editors, and Neovim. The mod jar is universal, but the headers depend on your Minecraft version. For 26.1.1 or 26.1.2, use the 26.1 headers. For 26.4.1, use the 26.4 headers.

For JsMacros 2.5.1, run `npm install --save-dev --save-exact jsmacros-types@2.5.1`. Then copy the [full `jsconfig.json` or `tsconfig.json` for your Minecraft profile](https://jsmacros.com/languages/editor-setup/#install-from-npm).

You can also download `jsmacros-typescript-<profile>-<version>.zip` or `.tgz` from [GitHub releases](https://github.com/grepsedawk/JSMacros/releases) starting with 2.5.0. The [editor setup](https://jsmacros.com/languages/editor-setup/) page also has development header downloads, Python stubs (`jsmacros-python-stubs-1.0.1.zip` on [jsmacros-python Releases](https://github.com/grepsedawk/jsmacros-python/releases)), and `rust-analyzer` setup for Rust.

## Development

You need a JDK to launch Gradle (21 works) and the build utilizes a JDK 25 toolchain, which Gradle will provision if it can't find one.

```sh
./gradlew build            # compile and assemble the jars
./gradlew fabricRunClient  # launch a dev Minecraft client with the mod loaded
./gradlew createDist       # build the distributable jars
```

Select a build target with `-PmcProfile` (default 26.4). Each target writes its build products to `build/<profile>` and its jars, docs, and TypeScript archives to `dist/<profile>`. The 26.1 target covers Minecraft 26.1, 26.1.1, and 26.1.2, and the 26.4 target covers 26.4 and 26.4.1.

```sh
for profile in 26.1 26.2 26.3 26.4; do
    ./gradlew check createDist checkProfileArtifacts -PmcProfile="$profile" || break
done
```

Run the tests on their own with `./gradlew test`.

The release jar merges all four targets. Build the four profiles above first, then:

```sh
./gradlew checkUniversalJar
```

That produces and checks `dist/universal/jsmacros-2.5.1-fabric.jar`. To run the headless smoke test against it:

```sh
./gradlew checkUniversalCompatibility -PmcProfile=26.1 -PsmokeMinecraft=26.1.1
```

These are build targets, not a claim that every Minecraft version has passed a client smoke test. CI runs the tests, packages every target, and checks the resulting artifacts on pushes and pull requests. Run `fabricRunClient` against the target you are changing for the graphical smoke test.

To prepare an isolated client smoke test for a packaged jar, pass the Minecraft version to test and the jar with `--jar`; the script picks the matching profile. This example runs the universal jar on 26.1.1:

```sh
python3 scripts/smoke-client.py \
  --minecraft-version 26.1.1 \
  --jar dist/universal/jsmacros-2.5.1-fabric.jar \
  --prepare-only
```

Without `--prepare-only`, it launches with the offline `JsMacrosSmoke` account in an isolated `run/<profile>/<minecraft-version>/game` directory. The launcher checks the jar's Fabric metadata before it prepares the client.

For a scripting smoke test, copy `scripts/compatibility-smoke.js` to the isolated client's `config/jsMacros/Macros/index.js` before launch. It logs script startup, tick and key events, then checks world/inventory helpers and registers 2D/3D drawings when you enter a world. The [drawing smoke fixture](scripts/drawing-smoke.md) covers rendering.

The docs site lives in [`website/`](website) (Astro Starlight). The API reference is generated from the Java source, so build it once before running the site locally:

```sh
./gradlew copyWebDoc
cd website && npm install && npm run dev
```

Releases are cut by tagging `vX.Y.Z` (or the older `vX.Y.Z+<mc version>` form) and publishing a GitHub release. CI builds every target from that tag, merges them into the single `jsmacros-<version>-fabric.jar`, and validates it before uploading the same jar to GitHub and Modrinth. GitHub also gets the zip and `.tgz` of TypeScript headers for each profile. The release workflow combines those headers into [jsmacros-types](https://www.npmjs.com/package/jsmacros-types) and publishes it to npm at the mod version. See [building from source](https://jsmacros.com/project/building/) for details.

The Modrinth project listing syncs from this README (title, tagline, and the player section between `---` and `## Development`), `src/fabric/resources/fabric.mod.json` (`name` and `contact` URLs), `src/main/resources/assets/jsmacros/icon.png`, and the latest stable GitHub release notes. Each Modrinth version's changelog also comes from its matching GitHub release notes. Everything updates when those files or `scripts/modrinth-description.mjs` change on `main`, after a release, when published GitHub release notes are edited, or when the description workflow is run manually. Keep those delimiters and use absolute links in the player section so they work on Modrinth too.

## License

Fork of [wagyourtail/JsMacros](https://github.com/wagyourtail/JsMacros), licensed [MPL-2.0](LICENSE).
