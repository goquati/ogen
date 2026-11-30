# Contributing to ogen

Thanks for your interest in contributing! Bug reports, feature requests and pull requests are welcome.

## Reporting issues

Open an issue on [GitHub](https://github.com/goquati/ogen/issues). For a bug, include:

- the smallest OpenAPI spec (or excerpt) that shows the problem,
- the `ogen { … }` configuration you use,
- what ogen generates or reports, and what you expected instead,
- the versions of ogen, Kotlin and Gradle.

## Repository layout

The repository holds three independent Gradle builds, each with its own wrapper:

| Directory | Content                                                                                                                                                                                                  |
|-----------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `plugin/` | The Gradle plugin (`de.quati.ogen`): spec loading, migration and bundling, the validator, and the code generators. Unit tests live in `plugin/src/test`.                                                  |
| `lib/`    | The runtime libraries used by generated code: `core`, `client-ktor` and `server-spring`.                                                                                                                 |
| `tests/`  | Integration test projects. They apply the plugin and the libraries from source (`includeBuild("../plugin")`, `includeBuild("../lib")`), generate code from the specs next to them and test that code. |

Further documentation for users lives in [`README.md`](README.md) and [`docs/`](docs).

## Prerequisites

- JDK 25 (the version CI uses). The builds pick their toolchains via the Foojay resolver.
- macOS on Apple Silicon only if you want to run the Kotlin/Native tests locally (see below).

## Building and testing

```shell
# Plugin: compile and run the unit tests
cd plugin && ./gradlew build

# Integration tests, without Kotlin/Native
cd tests && ./gradlew check -x :models-kmp:macosArm64Test

# Kotlin/Native tests (macOS only)
cd tests && ./gradlew --no-parallel :models-kmp:macosArm64Test :models-kmp:compileKotlinIosArm64
```

These are the same commands the [Check workflow](.github/workflows/check.yml) runs on every pull request. Since
`tests/` builds the plugin and the libraries from source, a change in `plugin/` or `lib/` is picked up there
without publishing anything.

The plugin is compiled with `explicitApi()` and `allWarningsAsErrors`, so a new warning fails the build.

## Writing tests

- **Plugin logic** (loading, migration, validator rules, naming, generation details): add a unit test in
  `plugin/src/test/kotlin`, usually next to the existing `Test<Topic>.kt` for that area.
- **Generated code** (does it compile, serialize and behave correctly at runtime): extend one of the projects in
  `tests/` (e.g. `models-v31`, `server-client`) by adding to its spec and writing a test against the generated code.
  Add a new project only if none of the existing ones fits.
- The plugin's unit tests also load every spec of the `tests/` projects, so a spec you add there must stay valid.

Every bug fix should come with a test that fails without the fix.

## Making changes

- **Breaking changes are fine.** ogen is pre-1.0; when the DSL or the generated code needs to change, change it
  directly instead of keeping deprecated options around. Mark such changes as breaking in the commit message.
- **Keep the docs in sync.** If a change affects users (DSL options, generated code, validator rules or their
  default severities), update `README.md` or the matching file in `docs/` in the same pull request.
- Keep pull requests focused on one issue or feature.

## Commits and pull requests

Commit messages and PR titles follow [Conventional Commits](https://www.conventionalcommits.org/):

```
fix: make optional request bodies optional in Spring and the Ktor client (#135)
feat: support the QUERY method of OpenAPI 3.2 (#119)
feat!: classes keep additional properties in a map (#108)
```

- Common types: `feat`, `fix`, `docs`, `refactor`, `ci`, `build`.
- Append `!` after the type for a breaking change.
- Reference the issue the change addresses in parentheses.

In the PR description, link the issue (`Fixes #123`), summarize what changed and why, and mention the tests you
added. Pull requests are squash-merged once the Check workflow passes and the change has been reviewed.

## Releases

Releases are made by the maintainers. Publishing a GitHub release with a tag `X.Y.Z` on `main` runs the
[Publish workflow](.github/workflows/publish.yml): it runs all checks, publishes the libraries to Maven Central and
the plugin to the Gradle Plugin Portal, and updates the version numbers in the README.

## License

By contributing, you agree that your contributions are licensed under the [MIT License](LICENSE).
