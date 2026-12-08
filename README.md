<img src="assets/icon.svg" width="64" height="64" alt="">

# c2pa-java

[![Maven Central](https://img.shields.io/maven-central/v/dev.miglani/c2pa-java)](https://central.sonatype.com/artifact/dev.miglani/c2pa-java)

Read and validate [C2PA Content Credentials](https://c2pa.org) from Java 17+.

Point it at a JPEG, PNG, WebP or PDF and it tells you whether the file carries a signed C2PA manifest, whether that manifest is valid and trusted, who signed it, and whether it records AI generation or AI editing. OpenAI, Google, Adobe Firefly and others embed these manifests in AI-generated images.

It wraps the official [c2pa-rs](https://github.com/contentauth/c2pa-rs) SDK (currently 0.92.5) through its C API, so validation is done by the reference implementation, not a re-implementation.

## Installation

Gradle:

```kotlin
repositories { mavenCentral() }
dependencies { implementation("dev.miglani:c2pa-java:0.2.0") }
```

Maven:

```xml
<dependency>
  <groupId>dev.miglani</groupId>
  <artifactId>c2pa-java</artifactId>
  <version>0.2.0</version>
</dependency>
```

On JDK 24+, run with `--enable-native-access=ALL-UNNAMED` to silence JNA's native-access warning.

Upgrading from 0.1.0: the coordinates moved from `com.aayushmiglani:c2pa-java` to `dev.miglani:c2pa-java`, and the package from `com.aayushmiglani.c2pa` to `dev.miglani.c2pa`. The API is otherwise unchanged.

## Usage

```java
import dev.miglani.c2pa.C2paReader;
import dev.miglani.c2pa.C2paResult;

try (C2paReader reader = C2paReader.create()) {
    C2paResult result = reader.read(Path.of("bill.jpg"));

    switch (result.verdict()) {
        case AI_GENERATED, AI_EDITED -> flagForReview(result);
        default -> accept();
    }
}
```

`C2paReader` is thread-safe; create one and reuse it. You can also read from `byte[]` or an `InputStream`.

### Verdicts

| Verdict | Meaning |
|---|---|
| `AI_GENERATED` | The content was created by a generative AI model (`trainedAlgorithmicMedia`). |
| `AI_EDITED` | AI was used to edit or composite the content (`compositeWithTrainedAlgorithmicMedia`, `compositeSynthetic`, or an AI-generated ingredient). |
| `NO_AI_SIGNAL` | A valid manifest exists and records no AI use. |
| `INVALID_MANIFEST` | A manifest exists but failed validation (tampered, bad signature, expired certificate). |
| `REMOTE_MANIFEST_NOT_FETCHED` | The file points to a manifest hosted elsewhere and network access is off. |
| `UNREADABLE_ASSET` | The file is corrupt or truncated. |
| `NO_MANIFEST` | No C2PA data. |

An AI signal sets the verdict even when the manifest is invalid. Check `result.validationState()` (`TRUSTED`, `VALID`, `INVALID`, `NOT_PRESENT`) separately if you need to know whether to trust the signer.

The result also gives you the signer organisation and certificate name, claim generator, signing time, and each AI action with its model name and timestamp when present.

### Options

```java
C2paOptions options = C2paOptions.defaults()
        .withTrustList(TrustList.official())
        .withAllowedNetworkHosts(List.of("*.example.com"))
        .withManifestStoreJson(true);
```

By default the reader trusts the official C2PA trust list plus the legacy interim list (both bundled), and blocks all outbound network requests, so untrusted uploads cannot make the SDK fetch URLs of their choosing.

## Platforms

The jar bundles c2pa-rs native libraries for:

- macOS arm64
- Linux x86_64 (glibc 2.34+)
- Linux arm64 (glibc 2.34+)

Alpine (musl) and Amazon Linux 2 are not supported. To use your own build, set `-Dc2pa.native.library=/path/to/libc2pa_c.so`.

## CLI

```sh
./gradlew :cli:installDist
cli/build/install/c2pa-inspect/bin/c2pa-inspect photo.jpg more-files/
```

## Releasing

1. Bump `libraryVersion` in `gradle.properties` and commit.
2. Push a matching tag, e.g. `git tag v0.2.1 && git push origin v0.2.1`.
3. The release workflow builds, signs and uploads the bundle to the Central Portal. Review the deployment at [central.sonatype.com](https://central.sonatype.com/publishing/deployments) and click Publish.

## License

MIT. See [LICENSE](LICENSE).

The bundled native libraries are from [c2pa-rs](https://github.com/contentauth/c2pa-rs), licensed under MIT or Apache-2.0. The bundled trust lists come from the [C2PA conformance program](https://github.com/c2pa-org/conformance-public) and the [Content Authenticity Initiative](https://github.com/contentauth/verify-site).
