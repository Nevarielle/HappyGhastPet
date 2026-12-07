plugins {
    java
    id("com.gradleup.shadow") version "9.5.1"
}

group = "com.nevarielle"
version = "1.1.0"
val paperApiVersion = "26.3.build.218-stable"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    // Shaded + relocated into the plugin jar (see shadowJar below).
    implementation("org.bstats:bstats-bukkit:3.1.0")
    // sqlite-jdbc is NOT shaded: it is downloaded at runtime via plugin.yml `libraries`.
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.118.0")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.46.1.0")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
    val testTempDir = layout.buildDirectory.dir("tmp/test")
    systemProperty("java.io.tmpdir", testTempDir.get().asFile.absolutePath)
    doFirst { testTempDir.get().asFile.mkdirs() }
}

tasks.jar {
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    relocate("org.bstats", "com.nevarielle.happyghastpet.libs.bstats")
    archiveClassifier.set("")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
