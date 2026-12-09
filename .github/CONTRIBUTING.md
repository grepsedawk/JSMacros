## Setting up the project

Open the repo in IntelliJ IDEA and let Gradle import it. Launching Gradle needs JDK 21, and the build utilizes a JDK 25 toolchain that Gradle provisions if it can't find one.

```sh
./gradlew build            # compile and assemble the jars
./gradlew fabricRunClient  # launch a dev client with the mod loaded
```

The [building from source](https://grepsedawk.github.io/JSMacros/project/building/) page has the rest, including how to run the docs site in `website/`.

## PR guidelines

* Try not to mess with the style too much, it makes merging upstream changes harder.
    * If you *only* change the style in a file, don't.
* Target the `main` branch.
* Split PRs up by feature.
    * A PR should cover a **single** feature, or a related group of features (like a new library).
* If you change behavior that the docs describe, update the page under `website/src/content/docs/` in the same PR.
