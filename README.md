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

Set `-Dcomment-length-enforcer.skip=true` to skip the check.
