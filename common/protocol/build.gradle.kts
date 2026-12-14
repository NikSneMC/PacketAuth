plugins {
    java
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains:annotations:24.0.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}
