<!-- SPDX-License-Identifier: MIT -->

# JsMacros TypeScript declarations

Autocomplete and type checking for JavaScript and TypeScript scripts in [JsMacros 26+](https://github.com/grepsedawk/JSMacros). The mod supplies globals like `Chat` and `Player` at runtime. Don't import this package in your scripts.

## Install from npm

Replace `VERSION` with your JsMacros version:

```sh
npm install -D -E jsmacros-types@VERSION
```

For TypeScript on Minecraft 26.4, start with this `tsconfig.json`:

```json
{
  "compilerOptions": {
    "target": "ES2022",
    "types": ["jsmacros-types/26.4"],
    "lib": ["ES2022"],
    "skipLibCheck": true
  }
}
```

Pick one Minecraft profile in `compilerOptions.types`. For JavaScript, use the [project config below](#set-up-a-project) with the same profile:

| Minecraft | Config |
| --- | --- |
| 26.1, 26.1.1, 26.1.2 | `"types": ["jsmacros-types/26.1"]` |
| 26.2 | `"types": ["jsmacros-types/26.2"]` |
| 26.3 | `"types": ["jsmacros-types/26.3"]` |
| 26.4 | `"types": ["jsmacros-types/26.4"]` |

`"types": ["jsmacros-types"]` uses the newest profile in the package. If you're switching from a zip, remove the old headers and `types/index.d.ts` from `include`.

## Set up a project

Save this as `jsconfig.json` for JavaScript or `tsconfig.json` for TypeScript. For npm, use the `types` setting above and remove `"types/index.d.ts"` from `include`.

The example below uses the standalone zip from [GitHub releases](https://github.com/grepsedawk/JSMacros/releases). Extract `jsmacros-typescript-<profile>-<version>.zip` into `types/` beside your `scripts/` folder:

```json
{
  "compilerOptions": {
    "target": "ES2022",
    "lib": ["ES2022"],
    "module": "CommonJS",
    "rootDir": "scripts",
    "allowJs": true,
    "checkJs": true,
    "strict": true,
    "skipLibCheck": true,
    "types": [],
    "noEmit": true
  },
  "include": ["scripts/**/*.js", "scripts/**/*.ts", "types/index.d.ts"]
}
```

Use a TypeScript-language-server editor and open the project folder, rather than a single script. `typescript-language-server`, used by Neovim's `ts_ls`, needs TypeScript 6 rather than 7; install it with `npm install -g typescript-language-server typescript@6`. Type `Chat.` to check that completion is working. If your scripts sit directly in the project folder, set `rootDir` to `"."`, change the script patterns to `**/*.js` and `**/*.ts`, and add `"exclude": ["build"]`.

## Events and files

`event` is `null` when a script runs without a trigger event, such as `JsMacros.runScript("child.js")`, and `file` is `null` for inline scripts. `context` is always set. Narrow the event with `JsMacros.assertEvent(event, "Key")` before using event-specific fields, or check `event !== null` first. Earlier headers typed both as always present, so code that used them unchecked now reports an error.

## TypeScript

Save the config as `tsconfig.json`, install TypeScript 6 as a development dependency, then compile:

```sh
npm install --save-dev typescript@6
npx tsc --noEmit false --outDir build
```

Run the emitted `.js` files from `build/` in JsMacros. The mod does not execute `.ts` files. Keep `lib` free of `DOM` and `types` free of Node typings, since browser and Node globals are not supplied by JsMacros.

## Java callbacks

Java methods that take a functional interface accept a Java object implementing it, such as `JavaWrapper.methodToJava(...)` where `MethodWrapper` implements that interface. Plain JavaScript functions are accepted only for synchronous `java.util` collection and map operations, `Optional`, sequential stream pipelines on the script's thread, and `File.list`. `File.listFiles` needs a real `FileFilter` or `FilenameFilter`, because Graal can't choose between them for a plain function. Threads, thread pools, event listeners and other APIs that keep a callback need a wrapper. The types can't tell a parallel stream from a sequential one, so plain functions in `parallelStream()`, `.parallel()` or any pipeline finished on another thread will fail at runtime.

## Install a GitHub tarball instead

The `.tgz` on each GitHub release contains just one profile. Replace `VERSION` with the downloaded version in this 26.4 example:

```sh
npm install --save-dev ./jsmacros-typescript-26.4-VERSION.tgz
```

Use the package name npm added to `devDependencies` as the only entry in `compilerOptions.types`, without a Minecraft profile suffix. Remove `types/index.d.ts` from `include` and any previously extracted headers.

## Coverage

The main API is generated from the selected profile's Java source. GraalJS interop declarations and Minecraft identifier fallbacks accompany it. Minecraft and JOML internals are permissive placeholders, not complete typed game mappings; custom mods and arbitrary Java classes need their own declarations. Identifier aliases such as `ItemId` accept strings, so they cannot catch a misspelled registry id.

Use `skipLibCheck: true` for the Java compatibility declarations. It skips checking declaration internals, while TypeScript still checks your script against their signatures. The release checks exercise typed API calls and expected errors separately.

[Editor setup](https://grepsedawk.github.io/JSMacros/languages/editor-setup/) covers VS Code, JetBrains editors and Neovim, along with event callbacks and troubleshooting. The [API reference](https://grepsedawk.github.io/JSMacros/api/) describes the methods themselves.

## License

Existing API declarations and generator output follow the project's MPL-2.0 license (`LICENSE`). Newly authored packaging and test files carry MIT markers (`LICENSE-MIT`).
