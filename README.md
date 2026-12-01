# TDoc - Document Parser for Android

A production-ready **DOCX and ODT parser** for Android with a focus on extracting structured document elements, metadata preservation, and extensible architecture. Built with Kotlin and Jetpack Compose.

<div align="center">

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL%203.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-26%2B-green)]()
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9%2B-purple)]()
[![Architecture](https://img.shields.io/badge/Architecture-Modular-brightgreen)]()

[Features](#features) • [Installation](#installation) • [Quick Start](#quick-start) • [Architecture](#architecture) • [Contributing](#contributing) • [License](#license)

</div>

---

## Installation

### Prerequisites
- Android SDK 26+ (API level 26)
- Kotlin 1.9+
- Gradle 8.0+

### Add to `build.gradle.kts` (Project-level)

```kotlin
// Top-level build file
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
```

### Add to `build.gradle.kts` (App-level)

```kotlin
dependencies {
    // DI
    implementation("com.google.dagger:hilt-android:2.50")
    ksp("com.google.dagger:hilt-compiler:2.50")
    
    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    
    // Jetpack Compose (optional, for UI rendering)
    implementation("androidx.compose.material3:material3:1.3.0")
}
```

### Packaging Configuration

Add to `android` block in `build.gradle.kts` (app-level):

```kotlin
android {
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }
}
```

---

## Quick Start

### 1. Parse a Document

```kotlin
import com.tosin.docprocessor.data.parser.ParserFactory
import com.tosin.docprocessor.data.common.model.MimeTypes

// Inject the factory
@Inject lateinit var parserFactory: ParserFactory

// Get a parser
val parser = parserFactory.createParser(MimeTypes.DOCX)
    ?: throw IllegalArgumentException("Unsupported format")

// Parse file
val result = parser.parse(fileInputStream)

result.onSuccess { elements ->
    // Handle parsed elements
    elements.forEach { element ->
        when (element) {
            is DocumentElement.Paragraph -> println(element.spans.map { it.text }.joinToString())
            is DocumentElement.Table -> println("Table with ${element.rows.size} rows")
            is DocumentElement.Image -> println("Image: ${element.caption}")
            else -> {}
        }
    }
}.onFailure { error ->
    error.printStackTrace()
}
```

### 2. Access Element Metadata

```kotlin
// Paragraph with formatting
val para = element as DocumentElement.Paragraph
para.spans.forEach { span ->
    println("Text: ${span.text}")
    println("Bold: ${span.isBold}")
    println("Color: ${span.color}")
    println("Font: ${span.fontFamily} (${span.fontSize}pt)")
}

// Hyperlinks
para.hyperlink?.let {
    println("Link: ${it.address}")
    println("Anchor: ${it.anchor}")
}

// Lists
para.listInfo?.let {
    println("List level: ${it.level}")
    println("List ID: ${it.listId}")
}

// Paragraph style
println("Alignment: ${para.style.alignment}")
println("Indentation: ${para.style.indentationStart}/${para.style.indentationEnd}")
```

### 3. Save Parsed Content

```kotlin
// Save back to DOCX
parser.save(outputStream, elements)
    .onSuccess { println("Document saved") }
    .onFailure { it.printStackTrace() }
```

---

## Testing

```bash
# Run unit tests
./gradlew test

# Run instrumented tests
./gradlew connectedAndroidTest

# Run with coverage
./gradlew testDebugUnitTest --coverage
```

### Test Samples
- Sample DOCX files with various formatting
- Sample ODT files
- Edge case documents (corrupted, unusual formatting)
- Large documents (20+ MB)

---

## Contributing

We welcome contributions! Please see [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines.

### Quick Start for Contributors

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/amazing-feature`
3. Make changes and add tests
4. Commit: `git commit -am 'Add amazing feature'`
5. Push: `git push origin feature/amazing-feature`
6. Open a Pull Request

**Important**: By submitting a pull request, you agree to license your contributions under the GPL-3.0 license. If you modify TDoc, your derivative work must also be GPL-3.0 licensed.

---

## License

TDoc is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

**Key terms:**
- ✅ You can use TDoc in commercial and private projects
- ✅ You can modify and redistribute TDoc
- ⚠️ **If you modify and distribute TDoc, you must:**
  - Include the license and copyright notice
  - Disclose your source code
  - Use the same GPL-3.0 license for derivatives

**For details**: See [LICENSE](LICENSE)

### Dual Licensing

If you require a different license (e.g., proprietary), please contact the maintainer.

---

## Code of Conduct

We are committed to providing a welcoming and inspiring community. Please read and adhere to our [Code of Conduct](CODE_OF_CONDUCT.md).

---

## Documentation map

This README keeps the overview, installation, quick start, build and test entry
points. The long-form material moved without any content being removed:

- <a id="features"></a>[Features](docs/supported-formats.md#features) — formats, elements, formatting, media and performance
- <a id="architecture"></a>[Architecture](docs/getting-started.md#architecture) — parser tree, design patterns and preview pipelines
- [Preview mode, usage examples, extending TDoc and project structure](docs/getting-started.md)
- [Troubleshooting, dependencies, funding, FAQ, changelog, related projects and contact](docs/supported-formats.md)
- [Contributing](#contributing), [License](#license) and [Code of Conduct](#code-of-conduct) stay here
- [Architecture overview](docs/architecture/overview.md) · [Testing strategy](docs/testing/test-strategy.md)
- [Parser progress](parser_progress.md) · [Render progress](render_progress.md) · [Feature roadmap](zz_plan/features.md)

<div align="center">

**Made with ❤️ by the TDoc community**

[⬆ Back to top](#tdoc---document-parser-for-android)

</div>
