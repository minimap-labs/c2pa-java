<img src="assets/icon.svg" width="64" height="64" alt="">

# c2pa-java

[![Maven Central](https://img.shields.io/maven-central/v/dev.miglani/c2pa-java)](https://central.sonatype.com/artifact/dev.miglani/c2pa-java)

Read and validate [C2PA Content Credentials](https://c2pa.org) from Java 17+.

Point it at an image, video, audio file, PDF or document and it tells you whether the file carries a signed C2PA manifest, whether that manifest is valid and trusted, who signed it, and whether it records AI generation or AI editing. OpenAI, Google, Adobe Firefly and others embed these manifests in AI-generated images.

When a file has no manifest, it also looks for unsigned AI metadata (IPTC `DigitalSourceType` in XMP, and the generation parameters that Stable Diffusion WebUI, ComfyUI, InvokeAI, Fooocus and NovelAI write), and can hand the file to detectors you plug in, such as a watermark or classifier service.

It wraps the official [c2pa-rs](https://github.com/contentauth/c2pa-rs) SDK (currently 0.92.5) through its C API, so validation is done by the reference implementation, not a re-implementation.

## Installation

Gradle:

```kotlin
repositories { mavenCentral() }
dependencies { implementation("dev.miglani:c2pa-java:0.3.0") }
```

Maven:

```xml
<dependency>
  <groupId>dev.miglani</groupId>
  <artifactId>c2pa-java</artifactId>
  <version>0.3.0</version>
</dependency>
```

On JDK 24+, run with `--enable-native-access=ALL-UNNAMED` to silence JNA's native-access warning.

Upgrading from 0.2.0: see [Changes in 0.3.0](#changes-in-030). Upgrading from 0.1.0: the coordinates moved from `com.aayushmiglani:c2pa-java` to `dev.miglani:c2pa-java`, and the package from `com.aayushmiglani.c2pa` to `dev.miglani.c2pa`. The API is otherwise unchanged.

## Usage

```java
import dev.miglani.c2pa.C2paReader;
import dev.miglani.c2pa.C2paResult;

try (C2paReader reader = C2paReader.create()) {
    C2paResult result = reader.read(Path.of("bill.jpg"));

    switch (result.verdict()) {
        case AI_GENERATED, AI_EDITED -> flagForReview(result);
        case VERIFIED_CAPTURE, NO_AI_SIGNAL -> accept();
        default -> needsHumanCheck(result);
    }
}
```

`C2paReader` is thread-safe; create one and reuse it. You can also read from `byte[]` or an `InputStream`, and read fragmented MP4 (DASH) with `reader.readFragment(initSegment, fragment)`.

### Verdicts

| Verdict | Meaning |
|---|---|
| `AI_GENERATED` | The content was created by a generative AI model (`trainedAlgorithmicMedia` on the asset's origin, including an AI-generated parent ingredient). |
| `AI_EDITED` | AI was used to edit or composite the content (`compositeWithTrainedAlgorithmicMedia`, `compositeSynthetic`, an AI-generated component, or an ingredient labelled as AI that has no manifest of its own). |
| `VERIFIED_CAPTURE` | A trusted signer records a camera capture (`digitalCapture` or `computationalCapture`) as the origin, and nothing records AI use. Later non-AI edits and algorithmic enhancement are allowed. |
| `NO_AI_SIGNAL` | A trusted manifest exists and records no AI use. |
| `NO_AI_SIGNAL_UNTRUSTED` | A valid manifest records no AI use, but its signer is not on the trust list, so the claim proves nothing. |
| `INVALID_MANIFEST` | A manifest exists but failed validation (tampered, bad signature, expired certificate). |
| `REMOTE_MANIFEST_NOT_FETCHED` | The file points to a manifest hosted elsewhere and network access is off. |
| `UNREADABLE_ASSET` | The file is corrupt or truncated. |
| `NO_MANIFEST` | No C2PA data and no AI metadata found. This does not mean the content is human-made: most platforms strip metadata on upload. |

An AI signal sets the verdict even when the manifest is invalid or untrusted. `result.evidence()` tells you how much to rely on it:

| Evidence | Source of the verdict |
|---|---|
| `TRUSTED_MANIFEST` | A valid manifest from a signer on the trust list. |
| `UNTRUSTED_MANIFEST` | A valid manifest from a signer not on the trust list (anyone can make one). |
| `INVALID_MANIFEST` | A manifest that failed validation. |
| `UNSIGNED_METADATA` | XMP or generator metadata outside C2PA. Easy to add, remove or forge. |
| `EXTERNAL_DETECTOR` | One of your `AiDetector`s. |
| `NONE` | Nothing was found. |

Each `AiSignal` carries its `kind` (`GENERATED`, `EDITED`, or `ENHANCED` for `algorithmicallyEnhanced`, which never changes the verdict), its `source`, the action, digital source type, software agent and timestamp, the model details from a `c2pa.ai-disclosure` assertion when present, the AI-modified regions (`changesJson`) when recorded, and a `score` for detector results. Prompts and reference images recorded as `inputTo` ingredients are not treated as AI use of the output.

The result also gives you the signer organisation and certificate name, claim generator, signing time, and every digital source type found in the provenance chain (including `humanEdits`).

### Options

```java
C2paOptions options = C2paOptions.defaults()
        .withTrustList(TrustList.official())
        .withAllowedNetworkHosts(List.of("*.example.com"))
        .withUnsignedMetadataScan(true)
        .withDetectors(List.of(new MyWatermarkDetector()))
        .withManifestStoreJson(true);
```

By default the reader trusts the official C2PA trust list plus the legacy interim list (both bundled), and blocks all outbound network requests, so untrusted uploads cannot make the SDK fetch URLs of their choosing.

The unsigned metadata scan is on by default and only runs when a file has no manifest. Turn it off with `withUnsignedMetadataScan(false)`.

### Plugging in other detectors

C2PA only helps while the manifest survives. For stripped files you can add detectors, for example a SynthID or TrustMark watermark service or an AI-image classifier. They run in order, only when there is no manifest and the metadata scan found nothing:

```java
class MyWatermarkDetector implements AiDetector {
    public String name() { return "my-watermark-service"; }

    public Optional<Detection> detect(byte[] content, String mediaType) throws Exception {
        double score = callService(content, mediaType);
        return score >= 0.9
                ? Optional.of(new Detection(AiSignal.Kind.GENERATED, score, Optional.of("watermark")))
                : Optional.empty();
    }
}
```

A detector that throws makes `read` throw a `C2paException`, so a service outage is never reported as "no AI".

## Supported formats

JPEG, PNG, WebP, GIF, TIFF, DNG, HEIC/HEIF, AVIF, JPEG XL, SVG, MP4, MOV, AVI, fragmented MP4 (DASH), MP3, WAV, FLAC, M4A, PDF, ZIP-based documents (DOCX, XLSX, PPTX, EPUB, ODF) and plain text that carries an embedded C2PA manifest. Media types are detected from the file contents, falling back to the file extension; pass the type explicitly for `byte[]` input in formats that can't be sniffed (such as DOCX).

## Platforms

The jar bundles c2pa-rs native libraries for:

- macOS arm64 and x86_64
- Linux x86_64 and arm64 (glibc 2.34+)
- Windows x86_64 and arm64

Alpine (musl) and Amazon Linux 2 are not supported. To use your own build, set `-Dc2pa.native.library=/path/to/libc2pa_c.so`.

## CLI

```sh
./gradlew :cli:installDist
cli/build/install/c2pa-inspect/bin/c2pa-inspect photo.jpg more-files/
cli/build/install/c2pa-inspect/bin/c2pa-inspect --fragment init.mp4 segment.m4s
```

Flags: `--official-trust-only`, `--no-trust`, `--network`, `--remote`, `--no-metadata-scan`, `--json`.

## Changes in 0.3.0

Breaking:

- New verdicts `VERIFIED_CAPTURE` and `NO_AI_SIGNAL_UNTRUSTED`. A valid manifest from an untrusted signer that records no AI now returns `NO_AI_SIGNAL_UNTRUSTED` instead of `NO_AI_SIGNAL`.
- `C2paResult` has a new `evidence` component. `AiSignal` has new `source`, `disclosure`, `changesJson` and `score` components, `manifestLabel` is now `Optional<String>`, and `Kind` has a new `ENHANCED` value. `C2paOptions` has new `scanUnsignedMetadata` and `detectors` components.
- Files with no manifest but with AI metadata now return `AI_GENERATED` or `AI_EDITED` with `UNSIGNED_METADATA` evidence instead of `NO_MANIFEST`.
- `inputTo` ingredients (prompts and reference images) no longer produce `AI_EDITED`.

Added: AI labels on ingredients without a manifest, `c2pa.ai-disclosure` model details, AI-modified regions, a broader AI-generation rule (any `trainedAlgorithmicMedia` inception action, not only `c2pa.created`), unsigned metadata scanning, the `AiDetector` hook, fragmented MP4, audio and document format detection, and macOS x86_64 and Windows builds.

## Releasing

1. Bump `libraryVersion` in `gradle.properties` and commit.
2. Push a matching tag, e.g. `git tag v0.2.1 && git push origin v0.2.1`.
3. The release workflow builds, signs and uploads the bundle to the Central Portal. Review the deployment at [central.sonatype.com](https://central.sonatype.com/publishing/deployments) and click Publish.

## License

MIT. See [LICENSE](LICENSE).

The bundled native libraries are from [c2pa-rs](https://github.com/contentauth/c2pa-rs), licensed under MIT or Apache-2.0. The bundled trust lists come from the [C2PA conformance program](https://github.com/c2pa-org/conformance-public) and the [Content Authenticity Initiative](https://github.com/contentauth/verify-site).
