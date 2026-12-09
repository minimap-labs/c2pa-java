import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipInputStream

plugins {
    `java-library`
    id("com.vanniktech.maven.publish") version "0.37.0"
}

group = "dev.miglani"
version = providers.gradleProperty("libraryVersion").get()

base {
    archivesName.set("c2pa-java")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("net.java.dev.jna:jna:5.19.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

abstract class DownloadC2paNatives : DefaultTask() {
    @get:Input
    abstract val nativeVersion: Property<String>

    @get:Input
    abstract val platforms: MapProperty<String, String>

    @get:Input
    abstract val checksums: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Internal
    abstract val cacheDir: DirectoryProperty

    @TaskAction
    fun download() {
        val version = nativeVersion.get()
        val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
        platforms.get().forEach { (resourcePrefix, triple) ->
            val archiveName = "c2pa-v$version-$triple.zip"
            val archive = cacheDir.get().file(archiveName).asFile
            if (!archive.exists()) {
                archive.parentFile.mkdirs()
                val uri = URI.create("https://github.com/contentauth/c2pa-rs/releases/download/c2pa-v$version/$archiveName")
                val response = client.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofFile(archive.toPath()))
                if (response.statusCode() != 200) {
                    archive.delete()
                    throw GradleException("Failed to download $uri: HTTP ${response.statusCode()}")
                }
            }
            val actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(archive.readBytes()))
            val expected = checksums.get()[triple] ?: throw GradleException("No checksum pinned for $triple")
            if (!actual.equals(expected, ignoreCase = true)) {
                archive.delete()
                throw GradleException("Checksum mismatch for $archiveName: expected $expected, got $actual")
            }
            val targetDir = outputDir.get().dir(resourcePrefix).asFile
            targetDir.mkdirs()
            var extracted = false
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val name = entry.name.substringAfterLast('/')
                    if (entry.name.startsWith("lib/") && (name == "libc2pa_c.so" || name == "libc2pa_c.dylib" || name == "c2pa_c.dll")) {
                        targetDir.resolve(name).outputStream().use { zip.copyTo(it) }
                        extracted = true
                    }
                }
            }
            if (!extracted) {
                throw GradleException("No shared library found in $archiveName")
            }
        }
    }
}

val downloadC2paNatives = tasks.register<DownloadC2paNatives>("downloadC2paNatives") {
    nativeVersion.set(providers.gradleProperty("c2paNativeVersion"))
    platforms.set(
        mapOf(
            "darwin-aarch64" to "aarch64-apple-darwin",
            "darwin-x86-64" to "x86_64-apple-darwin",
            "linux-x86-64" to "x86_64-unknown-linux-gnu",
            "linux-aarch64" to "aarch64-unknown-linux-gnu",
            "win32-x86-64" to "x86_64-pc-windows-msvc",
            "win32-aarch64" to "aarch64-pc-windows-msvc",
        )
    )
    checksums.set(
        mapOf(
            "aarch64-apple-darwin" to "e685724679a194dac08586d2e8c17d9fd3dd62e7454c645ce8ac3ca5d9b45c52",
            "x86_64-unknown-linux-gnu" to "cf4737cb4e69e1e87767e613e7282ddaf7b5aaf6ddb786f2f864af7f43157c87",
            "aarch64-unknown-linux-gnu" to "4872e80158db59911797164f4a2f93fd33526eeb4ed29d312710a207d9513651",
            "x86_64-apple-darwin" to "86c4e524cd2d40597851967add98a0c3c46fa2fc10318ae3bd8c0e5f606d6b5f",
            "x86_64-pc-windows-msvc" to "3f35d42be06b121892978c538c98f058b1209b018c999aa296945245c849e4e9",
            "aarch64-pc-windows-msvc" to "b5314462b35b9da241e24865459486a1f3144146b60faff715e7165b9bdf5367",
        )
    )
    outputDir.set(layout.buildDirectory.dir("generated/c2pa-natives"))
    cacheDir.set(rootProject.layout.projectDirectory.dir(".gradle/c2pa-native-cache"))
}

sourceSets {
    main {
        resources.srcDir(downloadC2paNatives)
    }
}

tasks.withType<Jar>().matching { it.name == "sourcesJar" }.configureEach {
    exclude("darwin-*/**", "linux-*/**", "win32-*/**")
}

tasks.withType<Javadoc>().configureEach {
    exclude("**/internal/**")
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to "c2pa-java",
            "Implementation-Version" to project.version,
            "C2PA-Native-Version" to providers.gradleProperty("c2paNativeVersion").get(),
        )
    }
}

mavenPublishing {
    publishToMavenCentral()
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    coordinates("dev.miglani", "c2pa-java", version.toString())
    pom {
        name.set("c2pa-java")
        description.set("Read and validate C2PA Content Credentials, including AI-generation provenance, in JPEG, PNG, WebP and PDF from Java 17+, via the c2pa-rs C API.")
        inceptionYear.set("2026")
        url.set("https://github.com/minimap-labs/c2pa-java")
        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("AayushMiglani")
                name.set("AayushMiglani")
                url.set("https://github.com/AayushMiglani")
            }
        }
        organization {
            name.set("minimap-labs")
            url.set("https://github.com/minimap-labs")
        }
        scm {
            url.set("https://github.com/minimap-labs/c2pa-java")
            connection.set("scm:git:git://github.com/minimap-labs/c2pa-java.git")
            developerConnection.set("scm:git:ssh://git@github.com/minimap-labs/c2pa-java.git")
        }
    }
}
