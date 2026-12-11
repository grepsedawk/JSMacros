import me.modmuss50.mpp.PublishModTask
import me.modmuss50.mpp.ReleaseType
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.GradleException
import org.gradle.api.tasks.bundling.AbstractArchiveTask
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
extra["profileFabricLoaderVersion"] = fabricLoaderVersion

subprojects {
    val projectPath = path.removePrefix(":").replace(':', '/')
    layout.buildDirectory.set(rootProject.layout.buildDirectory.dir("projects/$projectPath"))
}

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
val jsmacrosExtensionInclude by configurations.creating

val clientCompileOnly by configurations.getting {
    extendsFrom(configurations.compileOnly.get())
}

core.apply {
    compileClasspath += minecraftLibraries
    runtimeClasspath += minecraftLibraries
}

dependencies {
    val coreImplementation by configurations.getting
    val coreCompileOnly by configurations.getting
    val fabricModImplementation by configurations.getting
    val fabricInclude by configurations.getting
    val fabricRuntimeOnly by configurations.getting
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

    jsmacrosExtensionInclude(project(":extension:graal")) { isTransitive = false }
    jsmacrosExtensionInclude(project(":extension:graal:js")) { isTransitive = false }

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

    fabricRuntimeOnly(project(":extension:graal"))
    fabricRuntimeOnly(project(":extension:graal:js"))
    fabricRuntimeOnly(project(":extension:graal:python"))
}

val removeDist by tasks.registering(Delete::class) {
    delete(File(rootProject.rootDir, "dist/$mcProfile"))
}

tasks.clean.configure {
    finalizedBy(removeDist)
}

val processCoreResources by tasks.getting(ProcessResources::class) {
    inputs.property("dependencies", jsmacrosExtensionInclude.files)

    filesMatching("jsmacros.extension.json") {
        expand("dependencies" to jsmacrosExtensionInclude.files.map { "\"META-INF/jsmacrosdeps/${it.name}\"" }.joinToString(", "))
    }
}

tasks.jar {
    enabled = false
}

val processFabricResources by tasks.getting(ProcessResources::class) {
    inputs.property("version", project.version)
    inputs.property("minecraftVersions", supportedMinecraftVersions)
    inputs.property("fabricLoaderVersion", fabricLoaderVersion)

    filesMatching("fabric.mod.json") {
        expand(
            "version" to project.version,
            "minecraft_versions" to supportedMinecraftVersions.joinToString("\", \""),
            "fabric_loader_version" to fabricLoaderVersion,
        )
    }
}

val fabricJar by tasks.getting(Zip::class) {
    dependsOn(":extension:graal:jar")
    dependsOn(":extension:graal:js:jar")
    from(fabric.output, sourceSets.main.get().output, core.output, client.output)

    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    from(jsmacrosExtensionInclude.files) {
        include("*")
        into("META-INF/jsmacrosdeps")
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

val generatePyDoc = docTask("generatePyDoc", "Generates the python documentation for the project", "pydoclet", "python/JsMacrosAC/")

val copyPyDoc by tasks.registering(Copy::class) {
    group = "documentation"
    dependsOn(generatePyDoc)

    description = "Copies the python documentation to the build folder"
    from(File(rootProject.rootDir, "docs/python"))
    into(File(rootProject.layout.buildDirectory.get().asFile, "docs/python"))
}

val generateTSDoc = docTask("generateTSDoc", "Generates the typescript documentation for the project", "tsdoclet", "typescript/headers/")

val copyTSDoc by tasks.registering(Copy::class) {
    group = "documentation"
    description = "Copies the typescript files to the build folder"
    dependsOn(generateTSDoc)

    from(File(rootProject.rootDir, "docs/typescript"))
    into(File(rootProject.layout.buildDirectory.get().asFile, "docs/typescript"))
}

val generateWebDoc = docTask("generateWebDoc", "Generates the web documentation for the project", "webdoclet", "web/") {
    (options as CoreJavadocOptions).addStringOption("mcv", minecraftVersion)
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
    dependsOn(copyPyDoc, copyTSDoc, copyWebDoc)

    from(File(rootProject.layout.buildDirectory.get().asFile, "docs"))
    from(remapFabricJar.archiveFile)
    from(project(":extension:graal:python").tasks.jar.get().outputs)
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

fun modrinthChangelog(): String = """
    JsMacros ${project.version} for Fabric on Minecraft ${allMinecraftVersions.joinToString()}. Replace your previous JsMacros jar.

    Full changelog: https://github.com/grepsedawk/JsMacros/releases/tag/v${project.version}
""".trimIndent()

publishMods {
    val publishModrinth = modrinthToken.isPresent && channel != "dev"

    if (publishModrinth) {
        modrinth("modrinthFabric") {
            projectId.set(modrinthProjectId)
            accessToken.set(modrinthToken)
            minecraftVersions.addAll(allMinecraftVersions)
            modLoaders.set(listOf("fabric"))
            version.set("${project.version}+fabric")
            displayName.set("JsMacros ${project.version} (Fabric)")
            changelog.set(modrinthChangelog())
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
        val pythonArtifact = project(":extension:graal:python").tasks.named("jar", AbstractArchiveTask::class.java)
            .get().archiveFile.get().asFile
        check(file("dist/$mcProfile/${pythonArtifact.name}").isFile) {
            "Missing Python extension artifact: dist/$mcProfile/${pythonArtifact.name}"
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

            requireEntry("jsmacros.extension.json")
            val extensionMetadata = JsonSlurper().parseText(readEntry("jsmacros.extension.json")) as Map<*, *>
            val nestedDependencies = extensionMetadata["dependencies"] as List<*>
            check(nestedDependencies.any { it.toString().contains("graal", ignoreCase = true) }) {
                "Core metadata does not declare a Graal extension dependency."
            }
            nestedDependencies.forEach { nestedDependency -> requireEntry(nestedDependency.toString()) }
            check(jar.entries().asSequence().any { it.name.startsWith("META-INF/jsmacrosdeps/") && it.name.contains("graal", ignoreCase = true) }) {
                "The remapped artifact does not embed a Graal extension dependency."
            }
        }
    }
}
