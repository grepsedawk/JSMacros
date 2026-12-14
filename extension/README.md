## Language support

The root build compiles the Graal adapter and JavaScript support here. Run `./gradlew test` to exercise JavaScript and Python callbacks.

Other languages ship as Fabric mods. [Ruby](https://github.com/grepsedawk/jsmacros-ruby) registers a language through the `jsmacros` entrypoint. [Python](https://github.com/grepsedawk/jsmacros-python) supplies GraalPy to the existing Graal engine.
