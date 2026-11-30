# Security Policy

## Supported versions

ogen is pre-1.0. Security fixes are made for the latest release only; please upgrade to it before reporting.

## Reporting a vulnerability

Please do **not** report security vulnerabilities through public issues, discussions or pull requests.

Report them privately via GitHub instead: open the
[Security tab](https://github.com/goquati/ogen/security) of this repository and click **Report a vulnerability**.
Please include:

- the affected component (Gradle plugin or runtime library: `core`, `client-ktor`, `server-spring`) and version,
- a description of the vulnerability and its impact,
- steps to reproduce it, ideally with a minimal OpenAPI spec and `ogen { … }` configuration.

## What to expect

We aim to acknowledge a report within a week. We will keep you informed about the progress, and once a fix is
released we publish a security advisory, crediting you unless you prefer to stay anonymous.

## Scope

In scope are the Gradle plugin and the runtime libraries in this repository, for example:

- generated client or server code that handles input unsafely, such as unencoded path or query parameters, or
  validation that can be bypassed,
- the plugin reading or fetching resources it should not while loading a spec, such as remote references that the
  HTTP allowlist does not allow.

Vulnerabilities in dependencies (such as kotlinx.serialization, Ktor or Spring) should be reported to the respective
project. If such a vulnerability affects ogen in a specific way, you are welcome to report that here too.
