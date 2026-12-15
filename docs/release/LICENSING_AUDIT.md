# Licensing audit

**Zaman 1.0.0 (code 4).** This preparation uses the dependency, font and audio inventory from the earlier audit.

## Project license

The official Apache-2.0 text is in the repository root. It permits use, modification and commercial redistribution, includes an express contributor patent grant, and requires preservation of applicable notices and identification of modified files. Existing third-party components keep their original terms. The launcher and listing artwork are tracked separately below. [Root license](../../LICENSE) · [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)

## Libraries and build tools

The release runtime graph was resolved from the tag and checked against its Maven POMs, including parents where needed. The count includes BOMs, metadata modules and platform-specific variants. It counts coordinates, not 143 distinct shipped libraries. [Full inventory with evidence for each coordinate](../release-runtime-licenses.tsv)

| Component | Finding |
| --- | --- |
| AndroidX, Kotlin, coroutines, Okio and other runtime modules | 141 POMs declare Apache-2.0 directly. These include AndroidX Graphics Path and DataStore, which supply native libraries. |
| Guava `listenablefuture:1.0` | Inherits Apache-2.0 from `guava-parent:26.0-android`. The build uses this small library from Maven Central. |
| `androidx.datastore:datastore-preferences-external-protobuf:1.1.7` | Declares BSD-3-Clause. Binary redistribution requires the copyright notice, conditions and disclaimer. |
| Build and test | Across the reviewed configurations, the dependency audit counted 155 coordinates beyond the release runtime graph. Room's compiler and KSP run at build time. JUnit 4.13.2 (EPL-1.0), Hamcrest (BSD) and coroutine test utilities serve the test suite. Compose UI Tooling is a debug dependency. |
| Wrapper and plugins | The wrapper JAR matches Gradle's official 9.4.1 checksum. AGP, the Kotlin Compose plugin and KSP are Apache-licensed build tools. F-Droid builds with its own checksum-verifying wrapper. |

## Fonts, sounds and artwork

| Item | Evidence and disposition |
| --- | --- |
| Cantarell 0.301, regular and bold | Copyright of the Cantarell authors, OFL-1.1. |
| Comfortaa 3.105, regular and semibold | Copyright of the Comfortaa project authors, OFL-1.1, reserved font name Comfortaa. |
| Liberation Mono 2.1.5, regular and bold | Copyright notices for Google and Red Hat, OFL-1.1, reserved names listed in the supplied license. |
| STIX Two Text 2.13 b171, regular, medium and semibold | Copyright of the STIX Fonts Project Authors, OFL-1.1. Preserve the supplied reserved-name and trademark notices. |
| `bell_soft.wav` and `chime_gentle.wav` | The original project command from 29 November 2026 at 03:17 UTC synthesizes both mono, 16-bit, 22,050 Hz files from sine waves and envelopes using Python's standard library. A replay produced byte-identical files. They need no third-party samples or recording license. The project’s Apache-2.0 grant covers these original tones. [Recovered generator](../assets/generate_alert_tones.py) |
| Three phone screenshots | The repository screenshots show Zaman's timer, clock and example study data. Their Fastlane copies match byte-for-byte. They show no imported photo or personal notes. Include the project's permission to redistribute the screenshots with the public listing. |
| Built-in clock backgrounds and system sounds | Preset backgrounds are drawn by the app. The system alert choice refers to Android's sound. Photos and sounds imported by users stay outside the distributed APK. |

All nine font files match installed Fedora font distribution files byte-for-byte. Their OpenType name tables identify the authors and OFL-1.1 but contain abbreviated licensing text. Full copyright notices and OFL terms are retained in the repository. [Font notices](../../LICENSES) · [SIL Open Font License](https://openfontlicense.org/open-font-license-official-text/)

### Reproduce the sound evidence

Run the recovered synthesis in an empty temporary directory and compare to the exact files shipped in the Android resources. The generator accepts the output directory as its only argument.

```sh
tone_dir=$(mktemp -d)
python3 docs/assets/generate_alert_tones.py "$tone_dir"
cmp "$tone_dir/bell_soft.wav" app/src/main/res/raw/bell_soft.wav
cmp "$tone_dir/chime_gentle.wav" app/src/main/res/raw/chime_gentle.wav
```

| Asset | SHA-256 |
| --- | --- |
| Soft bell | `d3af2c1556f3ec5f844950c600e19496d77e5b78838186f67c916b28f8b9465a` |
| Gentle chime | `ff6a5b0cb8d141a889e22e38ed7db5c35ca0db10ddf9ba4ff7bdbfc575e2a361` |

### Final artwork

For Zaman 1.1.0, the project owner supplied the frameless watch drawing as an SVG and a transparent PNG. The Android foreground adds transparent padding for adaptive-icon masks. The 512 × 512 listing icon places the same drawing on Zaman’s near-black background. Zaman distributes its original artwork under Apache-2.0. [SVG](../assets/zaman-logo.svg) · [PNG](../assets/zaman-logo.png) · [Android foreground](../../app/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.png) · [Listing icon](../../fastlane/metadata/android/en-US/images/icon.png) · [License](../../LICENSE)

## Notices in the binary

The tagged unsigned APK contained six loose AndroidX Apache license files. An inspection of release artifacts found 56 AndroidX license entries in the library inputs and no separate `META-INF/NOTICE*` among those inputs. The tagged APK did not package the four standalone OFL texts or the protobuf BSD text. A clean release rebuild verified all seven notice files byte-for-byte inside the APK. The prepared source adds the four original OFL texts, the Apache license, the upstream protobuf license and an attribution index under `app/src/main/assets/licenses/`. The AndroidX release commit repackages `protobuf-javalite:4.28.2`, so the bundled BSD text comes from protobuf tag `v28.2`. [AndroidX version catalog](https://android.googlesource.com/platform/frameworks/support/+/420da5f291449f11801e378c6789a328a06ec6cb/gradle/libs.versions.toml) · [Upstream BSD text](https://github.com/protocolbuffers/protobuf/blob/v28.2/LICENSE) · [Packaged notices](../../app/src/main/assets/licenses) [Release checklist](RELEASE_CHECKLIST.md)

<details>
<summary>Build and test dependency inventory</summary>

### Compile-Only Delta (`releaseCompileClasspath` minus `releaseRuntimeClasspath` — 1 artifact)
| Coordinate | Version | SPDX | Inspected POM License Evidence |
|---|---|---|---|
| `androidx.annotation:annotation-experimental` | `1.4.1` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |

### Debug-Only Delta (`debugRuntimeClasspath` minus `releaseRuntimeClasspath` — 6 artifacts)

| Coordinate | Version | SPDX | Inspected POM License Evidence |
|---|---|---|---|
| `androidx.compose.material:material-android` | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `androidx.compose.material:material` | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `androidx.compose.ui:ui-tooling-android` | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `androidx.compose.ui:ui-tooling-data-android` | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `androidx.compose.ui:ui-tooling-data` | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `androidx.compose.ui:ui-tooling` **(direct)** | `1.10.6` | **Apache-2.0** | The Apache Software License, Version 2.0 (`http://www.apache.org/licenses/LICENSE-2.0.txt`) |

### Unit Test Delta (`debugUnitTestRuntimeClasspath` minus `debugRuntimeClasspath` — 4 artifacts)
Added by `testImplementation` (`junit`, `kotlinx-coroutines-test`). Never packaged into any APK.

| Coordinate | Version | SPDX | Inspected POM License Evidence |
|---|---|---|---|
| `junit:junit` **(direct)** | `4.13.2` | **EPL-1.0** | Eclipse Public License 1.0 (`http://www.eclipse.org/legal/epl-v10.html`) |
| `org.hamcrest:hamcrest-core` | `1.3` | **BSD-3-Clause (New BSD)** | New BSD License [inherited from `org.hamcrest:hamcrest-parent:1.3`] (`http://www.opensource.org/licenses/bsd-license.php`) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test-jvm` | `1.10.2` | **Apache-2.0** | Apache-2.0 (`https://www.apache.org/licenses/LICENSE-2.0.txt`) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` **(direct)** | `1.10.2` | **Apache-2.0** | Apache-2.0 (`https://www.apache.org/licenses/LICENSE-2.0.txt`) |

### KSP Code Generation Delta (`kspReleaseKotlin` minus `releaseRuntimeClasspath` — 30 artifacts)
Build-time Room annotation processor (`ksp(libs.androidx.room.compiler)`). None of these JARs ship in the APK.

| SPDX License | Count | Inspected Coordinates |
|---|---:|---|
| **Apache-2.0** | 28 | `androidx.room:room-compiler-processing:2.8.5`, `androidx.room:room-compiler:2.8.5` **(direct)**, `androidx.room:room-migration-jvm:2.8.5`, `androidx.room:room-migration:2.8.5`, `com.google.auto.value:auto-value-annotations:1.6.3`, `com.google.auto:auto-common:1.2.1`, `com.google.code.findbugs:jsr305:3.0.2`, `com.google.devtools.ksp:symbol-processing-api:2.0.10-1.0.24`, `com.google.errorprone:error_prone_annotations:2.26.1`, `com.google.guava:failureaccess:1.0.2`, `com.google.guava:guava:33.2.1-jre`, `com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava`, `com.intellij:annotations:12.0`, `com.squareup:javapoet:1.13.0`, `com.squareup:kotlinpoet-javapoet:2.0.0`, `com.squareup:kotlinpoet-jvm:2.0.0`, `com.squareup:kotlinpoet:2.0.0`, `commons-codec:commons-codec:1.15`, `org.jetbrains.kotlin:kotlin-metadata-jvm:2.2.0`, `org.jetbrains.kotlin:kotlin-reflect:2.0.10`, `org.jetbrains.kotlin:kotlin-stdlib:2.2.0`, `org.jetbrains.kotlinx:kotlinx-serialization-bom:1.8.1`, `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1`, `org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1`, `org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.8.1`, `org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1`, `org.jetbrains:annotations:13.0`, `org.xerial:sqlite-jdbc:3.41.2.2` |
| **BSD-3-Clause** | 1 | `androidx.room:room-external-antlr:2.8.5` |
| **MIT** | 1 | `org.checkerframework:checker-qual:3.42.0` |

### Gradle Buildscript Plugins (`:buildEnvironment` — 119 artifacts, 3 direct plugins)
Direct plugins in `gradle/libs.versions.toml`:
- `com.android.application:com.android.application.gradle.plugin:9.1.1` (**Apache-2.0**)
- `org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.2.10` (**Apache-2.0**)
- `com.google.devtools.ksp:com.google.devtools.ksp.gradle.plugin:2.3.6` (**Apache-2.0**)

All 119 resolved buildscript artifacts run strictly on the build host and never ship in the APK:

| SPDX License | Count | Inspected Coordinates |
|---|---:|---|
| **Apache-2.0** | 94 | `androidx.databinding:databinding-common:9.1.1`, `androidx.databinding:databinding-compiler-common:9.1.1`, `com.android.application:com.android.application.gradle.plugin:9.1.1` **(direct)**, `com.android.databinding:baseLibrary:9.1.1`, `com.android.tools.analytics-library:crash:32.1.1`, `com.android.tools.analytics-library:protos:32.1.1`, `com.android.tools.analytics-library:shared:32.1.1`, `com.android.tools.analytics-library:tracker:32.1.1`, `com.android.tools.build.jetifier:jetifier-core:1.0.0-beta10`, `com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10`, `com.android.tools.build:aapt2-proto:9.1.1-14792394`, `com.android.tools.build:aaptcompiler:9.1.1`, `com.android.tools.build:apksig:9.1.1`, `com.android.tools.build:apkzlib:9.1.1`, `com.android.tools.build:builder-model:9.1.1`, `com.android.tools.build:builder-test-api:9.1.1`, `com.android.tools.build:builder:9.1.1`, `com.android.tools.build:bundletool:1.18.3`, `com.android.tools.build:gradle-api:9.1.1`, `com.android.tools.build:gradle-common-api:9.1.1`, `com.android.tools.build:gradle-settings-api:9.1.1`, `com.android.tools.build:gradle:9.1.1`, `com.android.tools.build:manifest-merger:32.1.1`, `com.android.tools.ddms:ddmlib:32.1.1`, `com.android.tools.layoutlib:layoutlib-api:32.1.1`, `com.android.tools.lint:lint-model:32.1.1`, `com.android.tools.lint:lint-typedef-remover:32.1.1`, `com.android.tools.utp:gradle-work-action-api:32.1.1`, `com.android.tools:annotations:32.1.1`, `com.android.tools:common:32.1.1`, `com.android.tools:dvlib:32.1.1`, `com.android.tools:repository:32.1.1`, `com.android.tools:sdk-common:32.1.1`, `com.android.tools:sdklib:32.1.1`, `com.android:signflinger:9.1.1`, `com.android:zipflinger:9.1.1`, `com.google.auto.value:auto-value-annotations:1.6.2`, `com.google.code.findbugs:jsr305:3.0.2`, `com.google.code.gson:gson:2.11.0`, `com.google.crypto.tink:tink:1.7.0`, `com.google.dagger:dagger:2.28.3`, `com.google.devtools.ksp:com.google.devtools.ksp.gradle.plugin:2.3.6` **(direct)**, `com.google.devtools.ksp:symbol-processing-api:2.3.6`, `com.google.devtools.ksp:symbol-processing-common-deps:2.3.6`, `com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.6`, `com.google.errorprone:error_prone_annotations:2.28.0`, `com.google.flatbuffers:flatbuffers-java:1.12.0`, `com.google.guava:failureaccess:1.0.2`, `com.google.guava:guava:33.3.1-jre`, `com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava`, `com.google.j2objc:j2objc-annotations:3.0.0`, `com.google.jimfs:jimfs:1.1`, `com.squareup:javapoet:1.13.0`, `com.squareup:javawriter:2.5.0`, `commons-codec:commons-codec:1.17.1`, `commons-io:commons-io:2.16.1`, `commons-logging:commons-logging:1.2`, `javax.inject:javax.inject:1`, `org.apache.commons:commons-compress:1.27.1`, `org.apache.commons:commons-lang3:3.16.0`, `org.apache.httpcomponents:httpclient:4.5.14`, `org.apache.httpcomponents:httpcore:4.4.16`, `org.apache.httpcomponents:httpmime:4.5.6`, `org.bitbucket.b_c:jose4j:0.9.5`, `org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.2.10` **(direct)**, `org.jetbrains.kotlin:abi-tools-api:2.2.10`, `org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.2.10`, `org.jetbrains.kotlin:fus-statistics-gradle-plugin:2.2.10`, `org.jetbrains.kotlin:kotlin-build-statistics:2.2.10`, `org.jetbrains.kotlin:kotlin-build-tools-api:2.2.10`, `org.jetbrains.kotlin:kotlin-compiler-runner:2.2.10`, `org.jetbrains.kotlin:kotlin-daemon-client:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin-annotations:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin-api:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin-idea-proto:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin-idea:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin-model:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.10`, `org.jetbrains.kotlin:kotlin-gradle-plugins-bom:2.2.10`, `org.jetbrains.kotlin:kotlin-klib-commonizer-api:2.2.10`, `org.jetbrains.kotlin:kotlin-native-utils:2.2.10`, `org.jetbrains.kotlin:kotlin-reflect:2.3.0`, `org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.2.10`, `org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.2.10`, `org.jetbrains.kotlin:kotlin-stdlib:2.3.0`, `org.jetbrains.kotlin:kotlin-tooling-core:2.2.10`, `org.jetbrains.kotlin:kotlin-util-io:2.2.10`, `org.jetbrains.kotlin:kotlin-util-klib-metadata:2.2.10`, `org.jetbrains.kotlin:kotlin-util-klib:2.2.10`, `org.jetbrains.kotlinx:kotlinx-coroutines-bom:1.9.0`, `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.9.0`, `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0`, `org.jetbrains:annotations:13.0`, `org.tensorflow:tensorflow-lite-metadata:0.2.0` |
| **BSD-3-Clause** | 7 | `com.google.protobuf:protobuf-java-util:3.25.5`, `com.google.protobuf:protobuf-java:3.25.5`, `org.ow2.asm:asm-analysis:9.9`, `org.ow2.asm:asm-commons:9.9`, `org.ow2.asm:asm-tree:9.9`, `org.ow2.asm:asm-util:9.9`, `org.ow2.asm:asm:9.9` |
| **EDL-1.0** | 6 | `com.sun.istack:istack-commons-runtime:3.0.8`, `jakarta.activation:jakarta.activation-api:1.2.1`, `jakarta.xml.bind:jakarta.xml.bind-api:2.3.2`, `org.glassfish.jaxb:jaxb-runtime:2.3.2`, `org.glassfish.jaxb:txw2:2.3.2`, `org.jvnet.staxex:stax-ex:1.8.1` |
| **MIT** | 3 | `net.sf.jopt-simple:jopt-simple:4.9`, `org.checkerframework:checker-qual:3.43.0`, `org.slf4j:slf4j-api:1.7.30` |
| **MIT-like (Bouncy Castle Licence)** | 3 | `org.bouncycastle:bcpkix-jdk18on:1.79`, `org.bouncycastle:bcprov-jdk18on:1.79`, `org.bouncycastle:bcutil-jdk18on:1.79` |
| **LGPL-2.1 OR Apache-2.0** | 2 | `net.java.dev.jna:jna-platform:5.6.0`, `net.java.dev.jna:jna:5.6.0` |
| **Apache-2.0 OR EDL-1.0** | 1 | `com.sun.xml.fastinfoset:FastInfoset:1.2.16` |
| **Apache-like (JDOM)** | 1 | `org.jdom:jdom2:2.0.6` |
| **BSD-style OR Public Domain** | 1 | `net.sf.kxml:kxml2:2.3.0` |
| **MPL-1.1** | 1 | `com.googlecode.juniversalchardet:juniversalchardet:1.0.3` |

</details>
