# comment-length-enforcer-maven-plugin

A Maven plugin that checks the comments of a project. Its `check` goal
runs in `validate`, and fails the build on a comment that breaks a rule.

## Build and install

There is no shared repository yet. Install the plugin into `~/.m2`:

```
mvn install
```

## Use

```xml
<plugin>
  <groupId>za.co.spies</groupId>
  <artifactId>comment-length-enforcer-maven-plugin</artifactId>
  <version>1.0.0</version>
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
logs a soft break as a warning. It lists each hard break as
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
as `@param`. A file type with no syntax is a hard break. The syntaxes
are `JAVA`, `MARKUP`, `SLASH_STAR`, `HASH`, `POWERSHELL`, `JAVA_TEXT`
and `NONE`.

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
    <yaml>HASH</yaml>
  </syntaxes>
</configuration>
```

The properties `comment-length-enforcer.skip` and
`comment-length-enforcer.failOnViolation` set the last two from the
command line.

## Tests

`mvn verify` runs the unit tests, and then runs the goal on the sample
projects in `src/it` with `maven-invoker-plugin`. Each sample has a
`verify.groovy` that reads its `build.log`.
