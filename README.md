# comment-length-enforcer-maven-plugin

[![Build](https://github.com/vrooyenjs/comment-length-enforcer-plugin/actions/workflows/build.yml/badge.svg)](https://github.com/vrooyenjs/comment-length-enforcer-plugin/actions/workflows/build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.vrooyenjs/comment-length-enforcer-maven-plugin)](https://central.sonatype.com/artifact/io.github.vrooyenjs/comment-length-enforcer-maven-plugin)

A Maven plugin that checks the comments of a project. Its `check` goal
runs in `validate`, and fails the build on a comment that breaks a rule.

## Use

The plugin is on
[Maven Central](https://central.sonatype.com/artifact/io.github.vrooyenjs/comment-length-enforcer-maven-plugin).
It needs Java 21 and Maven 3.2.3, or newer. Add it to the `plugins` of
your POM:

```xml
<plugin>
  <groupId>io.github.vrooyenjs</groupId>
  <artifactId>comment-length-enforcer-maven-plugin</artifactId>
  <version>1.0.1</version>
  <executions>
    <execution>
      <goals>
        <goal>check</goal>
      </goals>
    </execution>
  </executions>
</plugin>
```

The goal reads each file that the root `.gitignore` does not ignore. It
does not follow links, so it reads no file outside the project. It
reads a file as UTF-8, or as ISO-8859-1 if the file is not valid UTF-8.
Windows and Unix line ends give the same results, and a byte order mark
is skipped. It logs a soft break as a warning. It lists each hard break as
`file:line why`, and then fails the build.

## Settings

Each setting is optional. A limit that is not set keeps its default.
If you set only a soft limit, the hard limit goes up to it when needed.
If you set only a hard limit, the soft limit goes down to it when needed.

| Setting | Default | What it does |
|---------|---------|--------------|
| `typeDoc` | sentences 4 / 6, words 100 / 150 | Limits of the doc comment of a type or a package. |
| `memberDoc` | sentences 4 / 6, words 60 / 90 | Limits of the doc comment of a member. |
| `other` | sentences 4 / 6, no word limit | Limits of every other comment. |
| `fileTypes` | none | Limits of other comments in one file type, over `other`. |
| `sourceNotes` | `FAIL` | Words that name where a rule came from. |
| `historyWords` | `FAIL` | Words that describe old code. |
| `syntaxes` | see `Syntax.DEFAULTS` | The comment syntax of a file type. |
| `failOnViolation` | `true` | `false` logs a hard break as a warning. |
| `skip` | `false` | `true` skips the check. |
| `root` | `${project.basedir}` | The folder to check. |

The limits count only a doc comment's text before its first tag, such
as `@param`. A file type with no syntax is a hard break, unless the file
is binary or empty. The syntaxes
are `JAVA`, `MARKUP`, `SLASH_STAR`, `HASH`, `POWERSHELL`, `SHELL`,
`TYPESCRIPT`, `PYTHON`, `CSHARP`, `YAML`, `JAVA_TEXT`, `JSONC`, `HCL`,
`BICEP`, `CLOUDFORMATION` and `NONE`. See [Languages](#languages).

```xml
<configuration>
  <typeDoc>
    <softSentences>4</softSentences>
    <hardSentences>4</hardSentences>
    <softWords>100</softWords>
    <hardWords>100</hardWords>
  </typeDoc>
  <fileTypes>
    <fileType>
      <type>xml</type>
      <hardSentences>8</hardSentences>
    </fileType>
  </fileTypes>
  <historyWords>
    <severity>WARN</severity>
    <!-- A regular expression; leave it out to keep the default words. -->
    <pattern>\bno longer\b</pattern>
  </historyWords>
  <syntaxes>
    <rb>HASH</rb>
  </syntaxes>
</configuration>
```

The properties `comment-length-enforcer.skip` and
`comment-length-enforcer.failOnViolation` set the last two from the
command line.

## Languages

Each syntax below skips strings, so a `#` or `//` inside a string is
not read as a comment. Some comments count as docs, so the `typeDoc`
and `memberDoc` limits apply to them, as they do in Java.

| Syntax | File types | Type doc | Member doc |
|--------|------------|----------|------------|
| `TYPESCRIPT` | `ts`, `tsx`, `mts`, `cts`, `js`, `jsx`, `mjs`, `cjs` | `/** */` before a class, interface, enum, type alias or namespace, before the imports, or with `@packageDocumentation` | `/** */` before anything else, such as a method, property or function |
| `POWERSHELL` | `ps1`, `psm1`, `psd1` | A script's comment-based help | A function's help: above it, or at the top or bottom of its body |
| `SHELL` | `sh`, `bash`, `zsh`, `ksh` | The comment that opens the script, after `#!` | The comment on the lines right above a function |
| `PYTHON` | `py`, `pyi`, `pyw` | The docstring of a module or a class | The docstring of a function or method |
| `CSHARP` | `cs`, `csx` | `///` or `/** */` before a class, struct, interface, enum, record, delegate or namespace | `///` or `/** */` before anything else, such as a method, property or field |

- **Java.** A `/** */` counts as a doc only on a package, module, type or
  member. Anywhere else, such as inside a method, it is another comment,
  and so is a `/***` banner.
- **XML and HTML.** `MARKUP` reads `<!-- -->` comments. Quoted attribute
  values and CDATA sections hold no comments.
- **TypeScript and Angular.** Decorators such as `@Component(...)` and
  `@Input()` between a doc and its declaration are skipped. HTML
  comments in a component's inline `template` and CSS comments in its
  inline `styles` are read as other comments. Template literals and
  regular expressions hold no comments. `/// <reference>` lines are
  skipped. An Angular template file (`.html`) is read as `MARKUP`, and a
  `.scss` or `.less` file as `JAVA_TEXT`. In a `.tsx`, `.jsx` or `.js`
  file, the text of a JSX element holds no comments, but the code in its
  braces may, as in `{/* ... */}`.
- **PowerShell.** In help, the limits count only `.SYNOPSIS` and
  `.DESCRIPTION`. Each other section, such as `.PARAMETER` or
  `.EXAMPLE`, counts as a tag. Here-strings, `#requires`, `#region` and
  the signature block are skipped.
- **Shell.** In a function's comment, a section such as `Arguments:` or
  `Returns:`, as in the Google shell style guide, counts as a tag.
  Here-docs, `$#`, `${#name}` and `shellcheck` directives are skipped.
- **Python.** A docstring is the string that comes first in a module, or
  first in the body of a class or function. In a docstring, a Google
  section such as `Args:`, a NumPy section such as `Parameters` over a
  line of dashes, a Sphinx field such as `:param name:` and a `>>>`
  doctest each count as a tag. Strings, f-strings, the `#!` line, the
  encoding line and directives such as `# noqa`, `# type:` and
  `# pylint:` are skipped.
- **C#.** In an XML doc, the limits count only `<summary>` and
  `<remarks>`. Each other element, such as `<param>`, `<returns>` or
  `<exception>`, counts as a tag, and a `<code>` block is not counted.
  A `<see cref="..."/>` counts as one word. Attributes such as
  `[Serializable]` between a doc and its declaration are skipped.
  Regular, verbatim, interpolated and raw strings, character literals
  and preprocessor lines such as `#region` hold no comments.
- **YAML** (`yaml`, `yml`). A `#` starts a comment only at the start of
  a line or after a space. Quoted strings and `|` or `>` block scalars,
  such as the script of a CI step, hold no comments. Every YAML comment
  is another comment. A `yaml-language-server` directive is skipped.
  A quote after a tag or an anchor, as in CloudFormation's
  `!Sub "${AWS::StackName} #1"`, still opens a string.
- **JSON and Azure ARM** (`json`, `jsonc`). `JSONC` reads `//` and
  `/* */` comments, as an ARM template may hold, and skips strings.
  Plain JSON has no comments, so none are found in it.
- **Terraform and HCL** (`tf`, `tfvars`, `hcl`, `tofu`, which covers
  `.tftest.hcl` and `.pkr.hcl`). `HCL` reads `#`, `//` and `/* */`
  comments. Strings with their `${}` and `%{}` templates, and `<<EOT` or
  `<<-EOT` heredocs, such as a `user_data` script, hold no comments.
  Directives of `tflint`, `tfsec`, `trivy`, `checkov` and `kics` are
  skipped. A `.tf.json` file is read as `JSONC`.
- **Azure Bicep** (`bicep`, `bicepparam`). `BICEP` reads `//` and
  `/* */` comments. `'...'` strings with their `${}` templates and
  `'''...'''` strings hold no comments. A `#` line, such as
  `#disable-next-line`, is a directive, not a comment.
- **AWS CloudFormation**. A template named `.yaml` or `.yml` is read as
  `YAML`, and one named `.json` as `JSONC`. `CLOUDFORMATION`
  (`template`) reads a template as JSON if it starts with `{`, and as
  YAML if not. JSON templates cannot hold comments.
- **Groovy, Jenkinsfiles, CSS, SCSS and Less.** `JAVA_TEXT` (`groovy`,
  `gradle`, `jsh`, `scss`, `less`, and a file named `Jenkinsfile` or
  ending in `.jenkinsfile`) reads `//` and `/* */` comments, and
  `SLASH_STAR` (`css`) reads only `/* */`. Both skip `'...'` and `"..."`
  strings, `'''...'''` and `"""..."""` strings such as the script of a
  `sh` step, Groovy's `$/.../$` strings and an unquoted `url(...)`, so
  the `/*` in `'target/*.jar'` is not a comment.

- **Project files.** These need no setting:
  - `MARKUP` reads `.csproj`, `.vcxproj`, `.sqlproj`, `.slnx`, `.props`
    and `.targets` files.
  - `HASH` reads the lines that start with `#` in `.toml`, `.cfg`,
    `.ini`, `.cmake`, `.mk`, `.properties`, `.config` and `.pl` files,
    in a `Makefile`, `Dockerfile` or R `NAMESPACE`, and in
    `.gitignore`, `.gitattributes`, `.gitmodules`, `.dockerignore`,
    `.editorconfig`, `.npmrc` and `.npmignore`.
  - `JAVA_TEXT` reads `.gradle` and `.kts` files.
  - `NONE` skips files that a tool writes: `.sln`, `.filters`, `.lock`,
    `.iml`, `.MF`, `.Rproj`, `mvnw` and `gradlew`. It also skips `.txt`
    (so `CMakeLists.txt` too), `.md`, `.cmd`, `.bat`, `.in`, `.typed`
    and `.Rbuildignore` files, and `LICENSE`, `NOTICE` and `DESCRIPTION`.

A line comment after code on the same line is a comment of its own. It
does not join a run of line comments.

## Build from source

To install the current source into `~/.m2`:

```
./mvnw install
```

The build needs Java 21 or newer. The Maven Wrapper (`mvnw`, or
`mvnw.cmd` on Windows) downloads the Maven version that the build uses,
so you don't need to install Maven.

The build is reproducible: the same source builds a byte-identical jar.
To check it, build twice and compare:

```
./mvnw clean install
./mvnw clean verify artifact:compare
```

The build runs the OWASP dependency check, which reads known
vulnerabilities from the NVD and from Sonatype OSS Index. It needs two
free keys in environment variables:

- `NVD_API_KEY`: an NVD API key, from
  https://nvd.nist.gov/developers/request-an-api-key.
- `OSS_INDEX_TOKEN`: a Sonatype Guide personal access token. Sign up at
  https://guide.sonatype.com/register, then create one under Settings,
  Personal Access Tokens.

Without either one, the build stops at its start and says so. The first
run downloads the NVD data into `~/.m2`, which takes some minutes; later
runs fetch only the changes. A dependency with a CVSS score of 7 or more
fails the build.

The check needs the network. To build without it, such as offline with
`-o`, pass `-Ddependency-check.skip`.

The build also scans every commit, and changes to tracked files that are
not committed yet, for secrets with
[gitleaks](https://github.com/gitleaks/gitleaks). A secret fails the
build. The first run downloads gitleaks into `~/.m2` and checks its
SHA-256. The scan needs `git` and a full clone. To build without it,
such as from a source archive, pass `-Dgitleaks.skip`.

## Tests

`mvn verify` runs the unit tests, and then runs the goal on the sample
projects in `src/it` with `maven-invoker-plugin`. Each sample has a
`verify.groovy` that reads its `build.log`.

## Security

To report a vulnerability, see [SECURITY.md](SECURITY.md). Please don't
open a public issue for one.
