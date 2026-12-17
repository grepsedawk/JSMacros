import me.modmuss50.mpp.PublishModTask
import me.modmuss50.mpp.ReleaseType
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.GradleException
import xyz.wagyourtail.unimined.internal.minecraft.task.RemapJarTaskImpl
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    id("xyz.wagyourtail.unimined")
    id("me.modmuss50.mod-publish-plugin") version "1.1.0"
}

val mod_version: String by project.properties
val maven_group: String by project.properties

val profiles = fileTree("versions") { include("*.properties") }.files.sortedBy { it.name }.associate { profile ->
    profile.nameWithoutExtension to Properties().apply { profile.inputStream().use(::load) }
}
val profileVersions = profiles.mapValues { (name, properties) ->
    val versions = (properties.getProperty("minecraft_versions")
        ?: throw GradleException("versions/$name.properties is missing 'minecraft_versions'."))
        .split(',').map(String::trim)
    require(versions.none(String::isEmpty) && properties.getProperty("minecraft_version") in versions) {
        "Invalid minecraft_versions in versions/$name.properties"
    }
    versions
}
val allMinecraftVersions = profileVersions.values.flatten()
require(allMinecraftVersions.distinct().size == allMinecraftVersions.size) { "Overlapping Minecraft profiles" }
val mcProfile = providers.gradleProperty("mcProfile").orElse("26.4").get()
val profileProperties = profiles[mcProfile] ?: throw GradleException("Unknown Minecraft profile: $mcProfile")

fun profileProperty(name: String): String = profileProperties.getProperty(name)
    ?: throw GradleException("versions/$mcProfile.properties is missing '$name'.")

val minecraftVersion = profileProperty("minecraft_version")
val supportedMinecraftVersions = profileVersions.getValue(mcProfile)
val fabricLoaderVersion = profileProperty("fabric_loader_version")
val fabricApiVersion = profileProperty("fabric_api_version")
val modMenuVersion = profileProperty("modmenu_version")
val sodiumVersion = profileProperty("sodium_version")
val sourceOverlays = (profileProperties.getProperty("source_overlays") ?: mcProfile).split(',').map(String::trim).filter(String::isNotEmpty)
val profileAccessWidener = sourceOverlays.reversed()
    .map { file("src/versions/$it/main/resources/jsmacros.accesswidener") }
    .firstOrNull(File::isFile)
    ?: file("src/main/resources/jsmacros.accesswidener")

layout.buildDirectory.set(layout.projectDirectory.dir("build/$mcProfile"))

base {
    archivesName.set("jsmacros-$mcProfile")
}

// Release builds get the full version from the release tag (mod_version); dev builds
// get a -dev-<sha> suffix. channel selects the Modrinth release type.
val channel: String = (findProperty("channel") as String?) ?: "release"
val buildSha: String = ((findProperty("build_sha") as String?)
    ?: System.getenv("GITHUB_SHA") ?: "local").take(7)
version = if (channel == "dev") "$mod_version-dev-$buildSha" else mod_version
group = maven_group

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get().toInt())
    }
}

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://maven.terraformersmc.com/releases/")
    maven("https://files.minecraftforge.net/maven/")
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven/") }
        filter { includeGroup("maven.modrinth") }
    }
    mavenCentral()
}

val core by sourceSets.creating {
    compileClasspath += configurations.implementation.get()
    runtimeClasspath += configurations.implementation.get()
}

val client by sourceSets.creating {
    compileClasspath += core.output + core.compileClasspath + sourceSets.main.get().output
    runtimeClasspath += core.output + core.runtimeClasspath + sourceSets.main.get().output
}

val fabric by sourceSets.creating {
    compileClasspath += core.output + core.compileClasspath + sourceSets.main.get().output + client.output
    runtimeClasspath += core.output + core.runtimeClasspath + sourceSets.main.get().output + client.output
}

val profileExclusions = sourceOverlays.flatMap { overlay ->
    file("src/versions/$overlay/excluded-paths.txt")
        .takeIf(File::isFile)
        ?.readLines()
        ?.map(String::trim)
        ?.filter { it.isNotEmpty() && !it.startsWith("#") }
        ?: emptyList()
}.distinct()
val allSourceSets = listOf(sourceSets.main.get(), core, client, fabric)

val prepareProfileSources by tasks.registering(Sync::class) {
    group = "build setup"
    description = "Stages base sources with the $mcProfile compatibility overlay"
    into(layout.buildDirectory.dir("sources"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    for (sourceSet in allSourceSets) {
        for (kind in listOf("java", "resources")) {
            val path = "${sourceSet.name}/$kind"
            for (overlay in sourceOverlays.reversed()) {
                from("src/versions/$overlay/$path") { into(path) }
            }
            from("src/$path") {
                into(path)
                exclude(profileExclusions.filter { it.startsWith("src/$path/") }.map { it.removePrefix("src/$path/") })
            }
        }
    }
}

for (sourceSet in allSourceSets) {
    sourceSet.java.setSrcDirs(listOf(prepareProfileSources.map { it.destinationDir.resolve("${sourceSet.name}/java") }))
    sourceSet.resources.setSrcDirs(listOf(prepareProfileSources.map { it.destinationDir.resolve("${sourceSet.name}/resources") }))

    tasks.named<ProcessResources>(sourceSet.processResourcesTaskName) {
        val stagedJava = prepareProfileSources.map { it.destinationDir.resolve("${sourceSet.name}/java") }
        val allJavaRoots = listOf(file("src/${sourceSet.name}/java")) +
            file("src/versions").listFiles().orEmpty().map { it.resolve("${sourceSet.name}/java") }
        inputs.dir(stagedJava)

        doLast {
            destinationDir.listFiles { file -> file.name.endsWith(".mixins.json") }.orEmpty().forEach { config ->
                @Suppress("UNCHECKED_CAST")
                val mixins = JsonSlurper().parseText(config.readText()) as MutableMap<String, Any?>
                val packagePath = (mixins["package"] as String).replace('.', '/')
                for (side in listOf("mixins", "client", "server")) {
                    val entries = mixins[side] as List<*>? ?: continue
                    mixins[side] = entries.filter { entry ->
                        val path = "$packagePath/${entry.toString().replace('.', '/')}.java"
                        check(allJavaRoots.any { it.resolve(path).isFile }) { "${config.name} lists $entry, which has no source." }
                        stagedJava.get().resolve(path).isFile
                    }
                }
                config.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(mixins)) + "\n")
            }
        }
    }
}

core.java.srcDirs("extension/graal/src/main/java", "extension/graal/js/src/main/java")
core.resources.srcDir("extension/graal/src/main/resources")

tasks.withType<JavaExec>().configureEach {
    workingDir(file("run/$mcProfile"))
}

sourceSets.main {
    compileClasspath += core.output + core.compileClasspath
    runtimeClasspath += core.output + core.runtimeClasspath
}

unimined.minecraft {
    version(minecraftVersion)
    side("server")

    mappings {
        mojmap()
    }

    accessWidener {
        accessWidener(profileAccessWidener)
    }
    if (sourceSet == sourceSets.main.get() || sourceSet == client) {
        defaultRemapJar = false
        runs.off = true
    }
}

unimined.minecraft(client) {
    combineWith(":core")
    combineWith(":main")
    side("joined")
}

unimined.minecraft(fabric) {
    combineWith(":main")
    side("joined")

    fabric {
        loader(fabricLoaderVersion)
        accessWidener(profileAccessWidener)
    }
}


configurations.implementation.configure {
    isCanBeResolved = true
}

val minecraftLibraries by configurations.getting
val graalRuntime by configurations.creating
configurations.implementation.configure { extendsFrom(graalRuntime) }

val clientCompileOnly by configurations.getting {
    extendsFrom(configurations.compileOnly.get())
}

core.apply {
    compileClasspath += minecraftLibraries
    runtimeClasspath += minecraftLibraries
}

sourceSets.test {
    java.srcDirs("extension/src/test/java", "extension/graal/js/src/test/java")
    compileClasspath += client.output + client.compileClasspath + core.output + core.compileClasspath
    runtimeClasspath += client.output + client.runtimeClasspath + core.output + core.runtimeClasspath
}

tasks.test {
    useJUnitPlatform()
}

dependencies {
    testImplementation(libs.junit.api)
    testRuntimeOnly(libs.junit.engine)
    testRuntimeOnly(libs.junit.launcher)

    val coreImplementation by configurations.getting
    val coreCompileOnly by configurations.getting
    val fabricModImplementation by configurations.getting
    val fabricInclude by configurations.getting
    val fabricCompileOnly by configurations.getting

    // ExtensionLoader discovers companion-mod extensions via the Fabric entrypoint API.
    // FabricLoader is present at runtime (single fabric mod jar); core only needs it to compile.
    coreCompileOnly("net.fabricmc:fabric-loader:$fabricLoaderVersion")

    compileOnly(libs.mixin)
    compileOnly(libs.mixin.extra)
    implementation(libs.asm)

    implementation(libs.prism4j)
    coreImplementation(libs.joor)
    coreImplementation(libs.nv.websocket)
    coreImplementation(libs.javassist)

    graalRuntime(graalLibs.graal.sdk)
    graalRuntime(graalLibs.truffle)
    graalRuntime(graalLibs.regex)
    graalRuntime(graalLibs.js)
    graalRuntime(graalLibs.truffle.runtime)

    testImplementation(libs.jb.annotations)
    testRuntimeOnly(graalLibs.python)
    testRuntimeOnly(graalLibs.llvm)
    testRuntimeOnly("net.fabricmc:fabric-loader:$fabricLoaderVersion")

    listOf(
        "fabric-api-base",
        "fabric-lifecycle-events-v1",
        "fabric-key-mapping-api-v1",
        "fabric-resource-loader-v1",
        "fabric-command-api-v2",
        "fabric-rendering-v1",
    ).forEach {
        fabricModImplementation(fabricApi.fabricModule(it, fabricApiVersion))
        fabricInclude(fabricApi.fabricModule(it, fabricApiVersion))
    }
    fabricModImplementation(fabricApi.fabricModule("fabric-screen-api-v1", fabricApiVersion))

    fabricModImplementation("com.terraformersmc:modmenu:$modMenuVersion")
    fabricCompileOnly("maven.modrinth:sodium:$sodiumVersion")

    fabricInclude(libs.prism4j)
    fabricInclude(libs.nv.websocket)
    fabricInclude(libs.javassist)
    fabricInclude(libs.joor)

}

val removeDist by tasks.registering(Delete::class) {
    delete(File(rootProject.rootDir, "dist/$mcProfile"))
}

tasks.clean.configure {
    finalizedBy(removeDist)
}

val nestedGraalJars by tasks.registering {
    val artifacts = graalRuntime.resolvedConfiguration.resolvedArtifacts
    val output = layout.buildDirectory.dir("graal-jars")
    inputs.files(graalRuntime)
    inputs.property("coordinates", artifacts.map { it.moduleVersion.id.toString() }.sorted())
    outputs.dir(output)
    doLast {
        delete(output)
        artifacts.forEach { artifact ->
            check(artifact.extension == "jar") { "Not a runtime JAR: $artifact" }
            val module = artifact.moduleVersion.id
            check(!module.name.contains("enterprise")) { "Enterprise runtime must not be bundled: $module" }
            val id = module.group.replace('.', '_') + "_" + module.name.replace('-', '_')
            xyz.wagyourtail.NestedJar.wrap(artifact.file, id, module.version, output.get().file(artifact.file.name).asFile)
        }
    }
}

val processCoreResources by tasks.getting(ProcessResources::class) {
    exclude("jsmacros*.json")
}

tasks.jar {
    enabled = false
}

val processFabricResources by tasks.getting(ProcessResources::class) {
    inputs.property("version", project.version)
    inputs.property("minecraftVersions", supportedMinecraftVersions)
    inputs.property("fabricLoaderVersion", fabricLoaderVersion)
    inputs.files(graalRuntime)

    filesMatching("fabric.mod.json") {
        expand(
            "version" to project.version,
            "minecraft_versions" to supportedMinecraftVersions.joinToString("\", \""),
            "fabric_loader_version" to fabricLoaderVersion,
        )
    }
    doLast {
        val metadataFile = destinationDir.resolve("fabric.mod.json")
        @Suppress("UNCHECKED_CAST")
        val metadata = JsonSlurper().parse(metadataFile) as MutableMap<String, Any?>
        metadata["jars"] = graalRuntime.files.sortedBy { it.name }.map { mapOf("file" to "META-INF/jars/${it.name}") }
        metadataFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(metadata)) + "\n")
    }
}

val fabricJar by tasks.getting(Zip::class) {
    from(fabric.output, sourceSets.main.get().output, core.output, client.output)

    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    from(nestedGraalJars) {
        into("META-INF/jars")
    }
}

val remapFabricJar by tasks.getting(RemapJarTaskImpl::class) {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

fun docTask(name: String, description: String, doclet: String, outputDir: String, configure: Javadoc.() -> Unit = {}) =
    tasks.register<Javadoc>(name) {
        group = "documentation"
        this.description = description
        source = sourceSets.main.get().allJava + core.allJava + client.allJava
        classpath = sourceSets.main.get().compileClasspath + core.compileClasspath + client.compileClasspath
        setDestinationDir(File(rootProject.layout.buildDirectory.get().asFile, "docs/$outputDir"))
        options.doclet = "xyz.wagyourtail.doclet.$doclet.Main"
        options.docletpath(File(rootProject.rootDir, "buildSrc/build/libs/buildSrc.jar"))
        (options as CoreJavadocOptions).addStringOption("v", mod_version)
        configure()
    }

val generateTSDoc = docTask("generateTSDoc", "Generates the TypeScript declarations for the project", "tsdoclet", "typescript-generated/") {
    setDestinationDir(layout.buildDirectory.dir("typescript-generated").get().asFile)
    (options as CoreJavadocOptions).addStringOption("v", project.version.toString())
}

val generateTypeScriptMetadata by tasks.registering {
    group = "documentation"
    description = "Generates the TypeScript package entry point and version metadata"
    val output = layout.buildDirectory.dir("typescript-package")
    inputs.property("version", project.version.toString())
    inputs.property("profile", mcProfile)
    inputs.property("minecraftVersions", supportedMinecraftVersions)
    outputs.dir(output)

    doLast {
        val directory = output.get().asFile.apply { mkdirs() }
        val headers = listOf("Graal.d.ts", "Minecraft.d.ts", "McIdsAndEnums.d.ts", "WorldScannerBuilder.d.ts", "JsMacros-${project.version}.d.ts")
        directory.resolve("index.d.ts").writeText(
            "// SPDX-License-Identifier: MIT\n" + headers.joinToString("\n", postfix = "\n") {
                "/// <reference path=\"./headers/$it\" />"
            }
        )
        val metadata = mapOf(
            "name" to "@jsmacros-reloaded/types",
            "version" to project.version.toString(),
            "description" to "TypeScript declarations for JsMacros 26+ on Minecraft $mcProfile",
            "types" to "./index.d.ts",
            "files" to listOf("index.d.ts", "headers/*.d.ts", "README.md", "LICENSE", "LICENSE-MIT"),
            "license" to "MPL-2.0 AND MIT",
            "repository" to mapOf("type" to "git", "url" to "https://github.com/grepsedawk/JSMacros.git"),
            "homepage" to "https://jsmacros.com/languages/editor-setup/",
            "jsmacros" to mapOf("profile" to mcProfile, "minecraftVersions" to supportedMinecraftVersions)
        )
        directory.resolve("package.json").writeText(JsonOutput.prettyPrint(JsonOutput.toJson(metadata)) + "\n")
    }
}

val packetNames = layout.buildDirectory.file("packet-names.txt")
val generatePacketNames by tasks.registering(JavaExec::class) {
    classpath = client.runtimeClasspath
    mainClass.set("xyz.wagyourtail.jsmacros.client.api.helper.PacketByteBufferHelper")
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    workingDir(layout.buildDirectory)
    outputs.file(packetNames)
    args(packetNames.get().asFile.absolutePath)
}

val copyTSDoc by tasks.registering(Sync::class) {
    dependsOn(generatePacketNames)
    inputs.file(packetNames)
    group = "documentation"
    description = "Assembles the TypeScript editor bundle"
    from(generateTSDoc) {
        include("JsMacros-${project.version}.d.ts")
        into("headers")
    }
    from(generateTypeScriptMetadata)
    from("docs/typescript") {
        include("headers/*.d.ts", "README.md", "LICENSE-MIT")
        exclude("headers/Structure.d.ts")
        filesMatching("headers/McIdsAndEnums.d.ts") {
            val names = packetNames.get().asFile.readLines().joinToString(" | ") { JsonOutput.toJson(it) }
            filter { line: String ->
                if (line == "type PacketName = string") "type PacketName = $names | (string & {})" else line
            }
        }
    }
    from("LICENSE")
    into(layout.buildDirectory.dir("docs/typescript"))
}

val zipTypeScript by tasks.registering(Zip::class) {
    group = "distribution"
    description = "Packages version-matched TypeScript headers for editors"
    from(copyTSDoc)
    archiveFileName.set("jsmacros-typescript-$mcProfile-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

val packTypeScript by tasks.registering(Tar::class) {
    group = "distribution"
    description = "Packages the TypeScript declarations for installation with npm"
    from(copyTSDoc) { into("package") }
    compression = Compression.GZIP
    archiveFileName.set("jsmacros-typescript-$mcProfile-${project.version}.tgz")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

val generateWebDoc = docTask("generateWebDoc", "Generates the web documentation for the project", "webdoclet", "web/") {
    (options as StandardJavadocDocletOptions).links("https://docs.oracle.com/javase/8/docs/api/", "https://www.javadoc.io/doc/org.slf4j/slf4j-api/1.7.30/", "https://javadoc.io/doc/com.neovisionaries/nv-websocket-client/latest/")
}

val copyWebDoc by tasks.registering(Copy::class) {
    group = "documentation"
    description = "Copies the web documentation to the build folder"
    dependsOn(generateWebDoc)

    from(File(rootProject.rootDir, "docs/web"))
    into(File(rootProject.layout.buildDirectory.get().asFile, "docs/web"))

    inputs.property("version", project.version)

    filesMatching("index.html") {
        expand("version" to project.version)
    }
}

val createDist by tasks.registering(Sync::class) {
    group = "build"
    description = "Creates all files for the distribution of the project"
    dependsOn(copyTSDoc, copyWebDoc)

    from(layout.buildDirectory.dir("docs")) {
        include("web/**", "typescript/**")
    }
    from(zipTypeScript.flatMap { it.archiveFile })
    from(packTypeScript.flatMap { it.archiveFile })
    from(remapFabricJar.archiveFile)
    into(File(rootProject.rootDir, "dist/$mcProfile"))
}

tasks.build.configure {
    finalizedBy(createDist)
}

val universalJar = layout.projectDirectory.file("dist/universal/jsmacros-${project.version}-fabric.jar")
val checkUniversalJar by tasks.registering {
    group = "verification"
    description = "Assemble the universal Fabric jar from checked profile distributions"
    val jars = profiles.keys.associateWith { file("dist/$it/jsmacros-$it-${project.version}-fabric.jar") }
    inputs.files(jars.values)
    inputs.property("profileVersions", profileVersions)
    inputs.property("modVersion", project.version)
    outputs.file(universalJar)
    doLast {
        xyz.wagyourtail.UniversalJar.assemble(jars, profileVersions, project.version.toString(), universalJar.asFile)
    }
}

val validatedUniversalSha256 = providers.gradleProperty("validatedUniversalSha256")
val verifyUniversalDigest by tasks.registering {
    group = "verification"
    description = "Verify the universal jar matches the SHA-256 recorded after validation"
    doLast {
        val expected = validatedUniversalSha256.orNull
            ?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
            ?: throw GradleException("Set -PvalidatedUniversalSha256 to the SHA-256 recorded after universal validation.")
        val jars = fileTree("dist/universal") { include("jsmacros-*-fabric.jar") }.files
        if (jars.singleOrNull() != universalJar.asFile) {
            throw GradleException("Expected exactly one universal main jar: ${universalJar.asFile}.")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        universalJar.asFile.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var count = input.read(buffer)
            while (count != -1) {
                digest.update(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(expected, ignoreCase = true)) {
            throw GradleException("Universal jar SHA-256 mismatch: expected $expected, found $actual.")
        }
    }
}

tasks.withType<PublishModTask>().configureEach {
    if (name == "publishModrinthFabric") {
        dependsOn(verifyUniversalDigest)
    }
}

val smokeMinecraft = providers.gradleProperty("smokeMinecraft")
val smokeJava = javaToolchains.launcherFor(java.toolchain)
val checkUniversalCompatibility by tasks.registering(Exec::class) {
    group = "verification"
    description = "Load the packaged mod with Fabric on every supported Minecraft version"
    mustRunAfter(checkUniversalJar)
    inputs.file(universalJar)
    doFirst {
        val targets = smokeMinecraft.orNull?.let {
            require(it in allMinecraftVersions) { "Unsupported Minecraft version: $it" }
            listOf(it)
        } ?: allMinecraftVersions
        commandLine(listOf("python3", "scripts/smoke-client.py", "--headless", "--jar", universalJar.asFile,
            "--java", smokeJava.get().executablePath.asFile) + targets.flatMap { listOf("--minecraft-version", it) })
    }
}

val releaseType = when (channel) {
    "release" -> ReleaseType.STABLE
    "beta" -> ReleaseType.BETA
    else -> ReleaseType.ALPHA
}

val modrinthProjectId = providers.gradleProperty("modrinth_id")
    .orElse(providers.environmentVariable("MODRINTH_PROJECT"))
val modrinthToken = providers.gradleProperty("modrinth_token")
    .orElse(providers.environmentVariable("MODRINTH_TOKEN"))
val modrinthChangelogFile = providers.gradleProperty("modrinthChangelogFile")

val defaultModrinthChangelog = """
    JsMacros 26+ ${project.version} for Fabric on Minecraft ${allMinecraftVersions.joinToString()}. Replace your previous JsMacros jar.

    [GitHub release](https://github.com/grepsedawk/JSMacros/releases/tag/v${project.version})
""".trimIndent()
val rootDir = layout.projectDirectory
val modrinthChangelog = modrinthChangelogFile.map { path ->
    val changelogFile = File(path).let { if (it.isAbsolute) it else rootDir.file(path).asFile }
    val notes = changelogFile.takeIf(File::isFile)?.readText()?.trim().orEmpty()
    if (notes.isEmpty()) {
        throw GradleException("Modrinth changelog file is missing or empty: $path")
    }
    notes
}.orElse(defaultModrinthChangelog)

publishMods {
    val publishModrinth = modrinthToken.isPresent && channel != "dev"

    if (publishModrinth) {
        modrinth("modrinthFabric") {
            projectId.set(modrinthProjectId)
            accessToken.set(modrinthToken)
            minecraftVersions.addAll(allMinecraftVersions)
            modLoaders.set(listOf("fabric"))
            version.set("${project.version}+fabric")
            displayName.set("JsMacros 26+ ${project.version} (Fabric)")
            changelog.set(modrinthChangelog)
            type.set(releaseType)
            file.set(universalJar)
        }
    }
}

val checkProfileArtifacts by tasks.registering {
    group = "verification"
    description = "Verifies the $mcProfile artifact and generated Fabric metadata"
    dependsOn(createDist)

    doLast {
        val artifact = remapFabricJar.archiveFile.get().asFile
        check(artifact.isFile) { "Missing remapped artifact: ${artifact.path}" }
        for (archive in listOf(zipTypeScript.get(), packTypeScript.get())) {
            val built = archive.archiveFile.get().asFile
            val distributed = file("dist/$mcProfile/${built.name}")
            check(distributed.isFile && distributed.readBytes().contentEquals(built.readBytes())) {
                "Missing or stale TypeScript archive: ${distributed.path}"
            }
        }
        ZipFile(zipTypeScript.get().archiveFile.get().asFile).use { bundle ->
            val entries = bundle.entries().asSequence().map { it.name }.toSet()
            val expectedHeaders = setOf("Graal.d.ts", "Minecraft.d.ts", "McIdsAndEnums.d.ts", "WorldScannerBuilder.d.ts", "JsMacros-${project.version}.d.ts")
                .map { "headers/$it" }.toSet()
            check(entries.filter { it.startsWith("headers/") && it.endsWith(".d.ts") }.toSet() == expectedHeaders) {
                "TypeScript bundle contains missing or stale declarations."
            }
            fun read(name: String) = bundle.getInputStream(bundle.getEntry(name)).bufferedReader().use { it.readText() }
            val metadata = JsonSlurper().parseText(read("package.json")) as Map<*, *>
            check(metadata["version"] == project.version.toString() && metadata["types"] == "./index.d.ts") {
                "TypeScript package metadata does not match the build."
            }
            val compatibility = metadata["jsmacros"] as Map<*, *>
            check(compatibility["profile"] == mcProfile && compatibility["minecraftVersions"] == supportedMinecraftVersions) {
                "TypeScript package metadata has the wrong Minecraft versions."
            }
            val references = Regex("path=\"\\./([^\"]+)\"").findAll(read("index.d.ts")).map { it.groupValues[1] }.toSet()
            check(references == expectedHeaders) { "TypeScript entry point does not reference every declaration. current=$references" }
        }

        ZipFile(artifact).use { jar ->
            fun entry(name: String) = jar.getEntry(name)
            fun requireEntry(name: String) = check(entry(name) != null) { "Missing $name in ${artifact.name}" }
            fun readEntry(name: String): String = jar.getInputStream(entry(name)).bufferedReader().use { it.readText() }

            requireEntry("fabric.mod.json")
            requireEntry("xyz/wagyourtail/jsmacros/core/Core.class")
            val metadata = JsonSlurper().parseText(readEntry("fabric.mod.json")) as Map<*, *>
            check(metadata["id"] == "jsmacros") { "Fabric metadata has the wrong id." }
            check(metadata["version"] == project.version.toString()) { "Fabric metadata has the wrong version." }
            val dependencies = metadata["depends"] as Map<*, *>
            check(dependencies["minecraft"] == supportedMinecraftVersions) { "Fabric metadata has the wrong Minecraft versions." }
            check(dependencies["fabricloader"] == ">=$fabricLoaderVersion") { "Fabric metadata has the wrong Fabric Loader floor." }

            val entrypoints = metadata["entrypoints"] as Map<*, *>
            entrypoints.values.flatMap { it as List<*> }.forEach { entrypoint ->
                requireEntry("${entrypoint.toString().replace('.', '/')}.class")
            }

            fun mixinClasses(config: String): List<String> {
                check(config in metadata["mixins"] as List<*>) { "Fabric metadata does not register $config." }
                requireEntry(config)
                val mixins = JsonSlurper().parseText(readEntry(config)) as Map<*, *>
                val mixinPackage = (mixins["package"] as String).replace('.', '/')
                return listOf("mixins", "client", "server")
                    .flatMap { mixins[it] as List<*>? ?: emptyList() }
                    .map { "$mixinPackage/${it.toString().replace('.', '/')}.class" }
                    .onEach { requireEntry(it) }
            }

            mixinClasses("jsmacros-client.mixins.json")
            check("xyz/wagyourtail/jsmacros/fabric/client/mixins/fix/MixinSodiumVideoSettingsScreen.class" in mixinClasses("jsmacros-fabric.mixins.json")) {
                "Sodium settings screen mixin is not registered in ${artifact.name}."
            }

            requireEntry("xyz/wagyourtail/jsmacros/graal/GraalExtension.class")
            requireEntry("xyz/wagyourtail/jsmacros/graal/js/JsExtension.class")
            check(entrypoints["jsmacros"] == listOf("xyz.wagyourtail.jsmacros.graal.GraalExtension", "xyz.wagyourtail.jsmacros.graal.js.JsExtension")) {
                "Fabric metadata does not register the built-in Graal and JavaScript extensions."
            }
            val nestedDependencies = (metadata["jars"] as List<*>).map { (it as Map<*, *>)["file"].toString() }
            graalRuntime.files.forEach { dependency ->
                val path = "META-INF/jars/${dependency.name}"
                check(path in nestedDependencies) { "Fabric metadata does not declare $path" }
                requireEntry(path)
            }
            check(jar.entries().asSequence().none { it.name.startsWith("META-INF/jsmacrosdeps/") || it.name == "jsmacros.extension.json" || it.name.startsWith("jsmacros.ext.") }) {
                "Legacy extension packaging remains in ${artifact.name}"
            }
        }
    }
}
