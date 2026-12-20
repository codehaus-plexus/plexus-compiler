# Plexus Compiler

[![Maven Central](https://img.shields.io/maven-central/v/org.codehaus.plexus/plexus-compiler-api.svg?label=Maven%20Central)](https://central.sonatype.com/artifact/org.codehaus.plexus/plexus-compiler-api)
[![GitHub CI](https://github.com/codehaus-plexus/plexus-compiler/actions/workflows/maven.yml/badge.svg?branch=master)](https://github.com/codehaus-plexus/plexus-compiler/actions/workflows/maven.yml?query=branch%3Amaster)
[![Reproducible Builds](https://img.shields.io/endpoint?url=https://raw.githubusercontent.com/jvm-repo-rebuild/reproducible-central/master/content/org/codehaus/plexus/plexus-compiler/badge.json)](https://github.com/jvm-repo-rebuild/reproducible-central/blob/master/content/org/codehaus/plexus/plexus-compiler/README.md)

One API over several Java compilers, so a build tool can switch between them without knowing how each is
invoked. This is what `maven-compiler-plugin` uses: its `<compilerId>` selects one of the implementations
below.

## Modules

|              Artifact              |                                       What it is                                        |
|------------------------------------|-----------------------------------------------------------------------------------------|
| `plexus-compiler-api`              | The `Compiler` interface and its configuration. Depend on this to write against the API |
| `plexus-compiler-manager`          | Looks up an implementation by id                                                        |
| `plexus-compiler-javac`            | The JDK compiler — the default                                                          |
| `plexus-compiler-eclipse`          | The Eclipse batch compiler (ECJ)                                                        |
| `plexus-compiler-javac-errorprone` | javac with [Error Prone](https://errorprone.info/)                                      |
| `plexus-compiler-aspectj`          | AspectJ                                                                                 |
| `plexus-compiler-csharp`           | C#                                                                                      |

## Status

Maintained. `maven-compiler-plugin` depends on this, so public API is kept compatible.

## Using it

To write against the API:

```xml
<dependency>
  <groupId>org.codehaus.plexus</groupId>
  <artifactId>plexus-compiler-api</artifactId>
</dependency>
```

Check the badge above for the current version.

To *use* a non-default compiler in a build, you normally do not depend on these directly — you set
`<compilerId>` on `maven-compiler-plugin` and add the matching implementation to that plugin's
dependencies. See the
[Maven documentation](https://maven.apache.org/plugins/maven-compiler-plugin/non-javac-compilers.html).

### Error Prone

See the [Error Prone installation guide](https://errorprone.info/docs/installation#maven), or the
[integration test](plexus-compiler-its/src/main/it/error-prone-compiler/pom.xml) in this repository for a
working example.

### Groovy-Eclipse

The Groovy-Eclipse compiler (`<compilerId>groovy-eclipse-compiler</compilerId>`) is maintained by the
[Groovy-Eclipse project](https://github.com/groovy/groovy-eclipse), not here. With plexus-compiler 2.19.0 or
later it needs `groovy-eclipse-compiler` 3.9.2 or later; older versions fail with a `NoSuchMethodError` on
`getLogger()`. Releases after 3.7.0 are published only to the Groovy Artifactory, not to Maven Central, so add
it as a plugin repository:

```xml
<pluginRepositories>
  <pluginRepository>
    <id>groovy-plugins-release</id>
    <url>https://groovy.jfrog.io/artifactory/plugins-release-local</url>
  </pluginRepository>
</pluginRepositories>
```

That repository publishes only SHA-256 checksums, which Maven 4 does not check by default. With Maven 4, add
this line to `.mvn/maven.config`; it applies to that repository only:

```
-Daether.checksums.algorithms.groovy-plugins-release=SHA-256
```

A build that resolves only from Maven Central can keep `groovy-eclipse-compiler` 3.7.0 by adding
`plexus-compiler-api` 2.18.1 to the `maven-compiler-plugin` dependencies.

## Requirements

Java 8 or later for the API, manager, javac and C# compilers. The Eclipse and AspectJ compilers require
JDK 17+ and Maven 3.9.6+; the Error Prone compiler requires JDK 21+. Building this project requires JDK 17 or newer; the Error Prone
compiler module and its integration tests are built only on JDK 21 or newer, and so is a release.

## Documentation

- [Project site](https://codehaus-plexus.github.io/plexus-compiler/)
- [Javadoc](https://javadoc.io/doc/org.codehaus.plexus/plexus-compiler-api)
- [Release notes](https://github.com/codehaus-plexus/plexus-compiler/releases)

## Contributing

See [CONTRIBUTING.md](https://github.com/codehaus-plexus/.github/blob/master/CONTRIBUTING.md) and
[AGENTS.md](AGENTS.md). In short: `mvn verify` builds, and run `mvn spotless:apply` before pushing or CI
will fail on formatting.

Please report security vulnerabilities privately — see
[SECURITY.md](https://github.com/codehaus-plexus/.github/blob/master/SECURITY.md), not a public issue.
