plugins {
    java
}

dependencies {
    jsmacrosExtensionInclude(graalLibs.python)
    jsmacrosExtensionInclude(graalLibs.llvm)

    testImplementation(rootProject.libs.junit.api)
    testImplementation(rootProject.libs.jb.annotations)
    testRuntimeOnly(rootProject.libs.junit.engine)
}

tasks.test {
    useJUnitPlatform()
}