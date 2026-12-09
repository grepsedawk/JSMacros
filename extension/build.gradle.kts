plugins {
    java
}

val archives_base_name: String by project.properties

repositories {
    mavenCentral()
    maven("https://libraries.minecraft.net/")
    maven("https://maven.fabricmc.net/")
}

dependencies {
    implementation(rootProject.sourceSets["core"].output)
    implementation(files(rootProject.configurations["minecraftLibraries"]))

    for (dependency in rootProject.configurations.implementation.get().dependencies) {
        implementation(dependency)
    }

    testImplementation(rootProject.libs.junit.api)
    testImplementation(rootProject.libs.jb.annotations)
    testRuntimeOnly(rootProject.libs.junit.engine)
    // Gradle 9 no longer ships the JUnit Platform launcher implicitly.
    testRuntimeOnly(rootProject.libs.junit.launcher)
    // ExtensionLoader links against FabricLoader; needed to load the class under test.
    testRuntimeOnly("net.fabricmc:fabric-loader:${rootProject.extra["profileFabricLoaderVersion"]}")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(rootProject.libs.versions.java.get().toInt())
    }
}

subprojects {
    apply(plugin= "java")

    base {
        archivesName = archives_base_name + "-${project.name}-extension"
    }

    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(rootProject.libs.versions.java.get().toInt())
        }
    }

    val jsmacrosExtensionInclude by configurations.creating

    configurations.implementation.configure {
        extendsFrom(jsmacrosExtensionInclude)
    }

    repositories {
        mavenCentral()
        maven("https://libraries.minecraft.net/")
    }

    dependencies {

        implementation(parent!!.sourceSets.main.get().output)
        for (dependency in parent!!.configurations.implementation.get().dependencies) {
            implementation(dependency)
        }

        testImplementation(parent!!.sourceSets.test.get().output)
    }

    afterEvaluate {
        var includeFiles = files(jsmacrosExtensionInclude) - files(parent!!.configurations.findByName("jsmacrosExtensionInclude") ?: emptySet<File>()).filter{ it.name.endsWith(".jar") }

        tasks.jar {
            from(includeFiles) {
                include("*")
                into("META-INF/jsmacrosdeps")
            }

            isPreserveFileTimestamps = false
            isReproducibleFileOrder = true
        }

        tasks.processResources {
            filesMatching("jsmacros.ext.*.json") {
                expand("dependencies" to includeFiles.joinToString("\", \"") { "META-INF/jsmacrosdeps/${it.name}" })
            }
        }
    }

}
