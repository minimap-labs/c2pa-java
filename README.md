<img src="assets/icon.svg" width="64" height="64" alt="">

# c2pa-java

Read and validate [C2PA Content Credentials](https://c2pa.org) from Java 17+.

Point it at a JPEG, PNG, WebP or PDF and it tells you whether the file carries a signed C2PA manifest, whether that manifest is valid and trusted, who signed it, and whether it records AI generation or AI editing. OpenAI, Google, Adobe Firefly and others embed these manifests in AI-generated images.

It wraps the official [c2pa-rs](https://github.com/contentauth/c2pa-rs) SDK through its C API, so validation is done by the reference implementation, not a re-implementation.

## Usage

```java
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

## Installation

```kotlin
dependencies { implementation("com.aayushmiglani:c2pa-java:0.1.0") }
```

Until the first release reaches Maven Central, install it locally with `./gradlew :lib:publishToMavenLocal` and add `mavenLocal()` to your repositories.

On JDK 24+, run with `--enable-native-access=ALL-UNNAMED` to silence JNA's native-access warning.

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

## License

MIT. See [LICENSE](LICENSE).

The bundled native libraries are from [c2pa-rs](https://github.com/contentauth/c2pa-rs), licensed under MIT or Apache-2.0. The bundled trust lists come from the [C2PA conformance program](https://github.com/c2pa-org/conformance-public) and the [Content Authenticity Initiative](https://github.com/contentauth/verify-site).
