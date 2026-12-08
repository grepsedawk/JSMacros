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
2. Grab the jar for your version from [Modrinth](https://modrinth.com/mod/jsmacros-reloaded) or [GitHub releases](https://github.com/grepsedawk/JSMacros/releases) and drop it into your `mods` folder.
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

## Languages

- **JavaScript** runs on GraalJS and ships with the mod.
- **Ruby** comes from [jsmacros-ruby](https://modrinth.com/mod/jsmacros-ruby), a separate mod that runs JRuby scripts with the same API in snake_case (`Player.get_player`, `Client.wait_tick`).
- **Python** uses the `jsmacros-python-extension.jar` attached to releases. It's newer and less tested than the other two.

The [editor setup page](https://grepsedawk.github.io/JSMacros/languages/editor-setup/) has TypeScript typings and Python stubs for autocomplete.

## Development

You need a JDK to launch Gradle (21 works) and the build utilizes a JDK 25 toolchain, which Gradle will provision if it can't find one.

```sh
./gradlew build            # compile and assemble the jars
./gradlew fabricRunClient  # launch a dev Minecraft client with the mod loaded
./gradlew createDist       # build the distributable jars (what CI runs)
```

JUnit tests live in `extension/src/test`, `extension/graal/js/src/test` and `extension/graal/python/src/test`. Run them with `./gradlew :extension:test :extension:graal:js:test :extension:graal:python:test`. Use `fabricRunClient` for an in-game smoke test. CI runs `createDist` on every push to `main` or `reloaded-canonical`.

The docs site lives in [`website/`](website) (Astro Starlight). The API reference is generated from the Java source, so build it once before running the site locally:

```sh
./gradlew copyWebDoc
cd website && npm install && npm run dev
```

Releases are cut by tagging `vX.Y.Z+<mc version>` on `main` and publishing a GitHub release; CI attaches the jars and publishes to Modrinth. More detail is on the [building from source](https://grepsedawk.github.io/JSMacros/project/building/) page.

## Credits

Fork of [JsMacros](https://github.com/wagyourtail/JsMacros) by WagYourTail. The Minecraft 26.1 port is based on work by Pablete1234, and the rendering subsystem is by Jack Manning.

## License

[MPL-2.0](LICENSE)
