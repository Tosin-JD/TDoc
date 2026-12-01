# TDoc — Supported formats and format-related notes

[Back to the README](../README.md)

<a id="extending-tdoc"></a>[Extending TDoc](getting-started.md#extending-tdoc)

## Features

### 📄 Multi-Format Support
- **DOCX** (.docx) - In-house pure-Kotlin parser with advanced extraction
- **ODT** (.odt) - XML-based extraction using odfdom library
- Extensible factory pattern for adding new formats (PDF, RTF, etc.)

### 🏗️ Structured Element Extraction
Parses documents into **12 element types** with full metadata preservation:

- **Content**: Paragraphs, Tables, Images
- **Structure**: Section headers, Sections, Page breaks
- **Metadata**: Styles, Colors, Fonts, Alignment
- **Annotations**: Notes, Comments, Bookmarks, Fields
- **Advanced**: Headers/Footers, Drawings, Embedded objects

### ✨ Rich Formatting Support
- Text spans with bold, italic, underline, strikethrough
- Font families and sizes
- Text colors and highlights
- Superscript/subscript
- Character spacing and language tags
- Hyperlinks with metadata

### 📊 Table Handling
- Cell-level metadata (borders, shading, margins)
- Merged cells detection
- Column spans and row spans
- Header row identification

### 🖼️ Image & Media Support
- Embedded image extraction
- Image URI references
- Alt text and captions
- Drawing and shape extraction

### ⚡ Performance Features
- Asynchronous parsing with Kotlin Coroutines (`suspend fun`)
- Off-main-thread execution (`Dispatchers.IO`)
- Result-based error handling (no exceptions thrown)
- Memory-efficient stream processing

### 🏛️ Enterprise Architecture
- **Strategy Pattern**: Format-agnostic parsing interface
- **Plugin Architecture**: Extractor-based specialization
- **Type-Safe**: Sealed classes for compile-time safety
- **Dependency Injection**: Hilt integration for DI
- **Comprehensive Serialization**: Full metadata captured

---

## Performance

| Operation | DOCX | ODT |
|-----------|------|-----|
| Parse time | O(n) where n=elements | O(n) where n=XML nodes |
| Memory usage | ~2-3x file size | ~1.5x file size |
| Max file size tested | 50+ MB | 30+ MB |
| Typical parse time | 200-800ms | 100-400ms |

**Note**: Times vary based on hardware (tested on Snapdragon 870+). Parse runs on `Dispatchers.IO`.

---

## Troubleshooting

### Out of Memory

**Issue**: Large files cause OOM

**Solution**: Process in chunks or use streaming (future enhancement). Currently, full parsing required.

### Encoding Issues

**Issue**: Text appears garbled

**Solution**: Check file encoding. TDoc normalizes to UTF-8. Invalid sequences are logged.

---

## Dependencies

| Library | Version | Purpose |
|---------|---------|---------|
| odfdom | 0.12.0 | ODT parsing |
| Kotlin Coroutines | 1.8.1 | Async operations |
| Hilt | 2.50 | Dependency injection |
| Jetpack Compose | 1.3.0 | UI rendering (optional) |
| JUnit | 4.13.2 | Testing |

---

## Funding & Support

TDoc is developed and maintained by volunteers. If you find it useful, consider:

- ⭐ **Star** this repository on GitHub
- 🔗 **Share** with colleagues and communities
- 📢 **Mention** in your projects
- 💬 **Provide feedback** via issues and discussions

### Support the Project

If you'd like to support the development:

- **Report bugs** with reproducible test cases
- **Suggest features** via GitHub Issues
- **Contribute code** via Pull Requests
- **Improve documentation** with examples
- **Share your use cases** to help prioritize features

---

## FAQ

**Q: Can I use TDoc in a closed-source application?**  
A: Yes, but if you modify TDoc, you must share your modified source code under GPL-3.0. Alternatively, contact the maintainer for dual licensing.

**Q: Does TDoc support RTF or PDF?**  
A: Not yet, but the architecture supports adding new formats. See [Extending TDoc](#extending-tdoc).

**Q: What's the minimum Android version?**  
A: API 26 (Android 8.0). Lower versions require backporting coroutines and Compose libraries.

**Q: How do I handle very large files (100+ MB)?**  
A: Implement streaming/chunking in a custom parser. Current implementation loads the entire file into memory.

**Q: Can I use TDoc in a Flutter app?**  
A: Only on Android via platform channels. For cross-platform, consider extracting core parsing logic to a Kotlin Multiplatform library.

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for version history and release notes.

---

## Related Projects

- **odfdom** — ODF document API
- **Jetpack Compose** — Modern Android UI toolkit
- **Kotlin Coroutines** — Structured concurrency

---

## Contact & Support

- **Issues**: [GitHub Issues](https://github.com/oluwatosin/TDoc/issues)
- **Discussions**: [GitHub Discussions](https://github.com/oluwatosin/TDoc/discussions)
- **Email**: maintainer@example.com

---
