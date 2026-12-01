# Contributing to TDoc

First off, thank you for considering contributing to TDoc! It's people like you that make TDoc such a great tool for the Android community.

## Code of Conduct

By participating in this project, you agree to abide by our Code of Conduct.

## How Can I Contribute?

### Reporting Bugs

- **Check if the bug has already been reported** by searching on GitHub under [Issues](https://github.com/oluwatosin/TDoc/issues).
- If you can't find an open issue addressing the problem, [open a new one](https://github.com/oluwatosin/TDoc/issues/new).
- Include a **clear title and description**, as much relevant information as possible, and a **code sample** or an **executable test case** demonstrating the expected behavior that is not occurring.

### Suggesting Enhancements

- **Check if the enhancement has already been suggested**.
- [Open a new issue](https://github.com/oluwatosin/TDoc/issues/new) which clearly describes the enhancement.

### Pull Requests

1. **Fork the repository**.
2. **Create a new branch** (`git checkout -b feature/your-feature-name`).
3. **Make your changes**.
4. **Add tests** for your changes.
5. **Ensure the test suite passes**.
6. **Commit your changes** (`git commit -am 'Add some feature'`).
7. **Push to the branch** (`git push origin feature/your-feature-name`).
8. **Create a new Pull Request**.

## Style Guide

- Follow the [Kotlin Style Guide](https://kotlinlang.org/docs/coding-conventions.html).
- Use meaningful variable and function names.
- Write clear, concise comments where necessary.
- Ensure all public APIs are documented.

## Parser conformance corpus maintenance

The self-generated DOCX/ODT corpus lives in
`app/src/test/resources/conformance/`; `SOURCES.md` records each file's origin,
generator version and SHA-256, and `manifest.json` is verified on every test
run. When adding or changing parser behaviour:

1. Add or extend a fixture in `DocxRoundTripFixtureFactory` /
   `OdtRoundTripFixtureFactory` (or the in-memory hostile cases in
   `ConformanceRunner`) — never download third-party documents.
2. Regenerate corpus files with
   `TDOC_WRITE_CONFORMANCE_FIXTURES=true ./gradlew :app:testDebugUnitTest --tests '*ConformanceFixtureGeneratorTest'`
   and review the resulting hash changes.
3. Regenerate expected summaries with
   `-Dtdoc.updateConformance=true` (or `TDOC_UPDATE_CONFORMANCE=true`) and
   commit the reviewed JSON diffs together with the code change.
4. Keep the known-limitation registries in the fidelity matrices small; remove
   an entry when a loss is fixed so the list keeps shrinking.

## Licensing

By contributing to TDoc, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
