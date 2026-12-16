plugins {
    java
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains:annotations:24.0.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("packetauth.test.version", providers.gradleProperty("mod_version").get())
}

tasks.processResources {
    val modVersion = providers.gradleProperty("mod_version").get()
    inputs.property("modVersion", modVersion)
    filesMatching("packetauth-protocol.properties") {
        expand("modVersion" to modVersion)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}
