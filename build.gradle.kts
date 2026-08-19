plugins {
    kotlin("jvm") version "2.4.10"
}

group = "org.example"
version = "1.0-SNAPSHOT"
val ktor_version = "3.5.2"

repositories {
    mavenCentral()
}

dependencies {
    // Ktor 3.x: routing входит в ktor-server-core, отдельного артефакта ktor-server-routing нет
    implementation("io.ktor:ktor-server-core:$ktor_version")
    implementation("io.ktor:ktor-server-netty:$ktor_version")

    // Реализация SLF4J — без неё Ktor пишет предупреждения и не логирует в консоль
    implementation("ch.qos.logback:logback-classic:1.5.18")

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(24)
}