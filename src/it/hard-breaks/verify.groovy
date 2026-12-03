// Each hard break is listed as a file, a line and why, and the build fails.
def log = new File(basedir, 'build.log').text
assert log.contains('[ERROR] notes.toml has a file type with no syntax. Set one in <syntaxes>.')
assert log.contains('[ERROR] src/main/java/Long.java:1 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] src/main/java/Long.java:4 describes old code: "no longer".')
assert log.contains('Comment breaks over a hard limit: 3. Each is listed above.')
