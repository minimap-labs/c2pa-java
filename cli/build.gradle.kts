plugins {
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":lib"))
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

application {
    mainClass.set("com.aayushmiglani.c2pa.cli.C2paCli")
    applicationName = "c2pa-inspect"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}
