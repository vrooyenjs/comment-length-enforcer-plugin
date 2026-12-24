// The settings turn each break into a warning, and the build passes.
def log = new File(basedir, 'build.log').text
assert log.contains('[WARNING] pom.xml:42 has 2 sentences; the soft limit is 1.')
assert log.contains('[WARNING] src/main/java/Wordy.java:1 has 7 sentences; the soft limit is 4.')
assert log.contains('[WARNING] src/main/java/Wordy.java:4 describes old code: "no longer".')
assert log.contains('Checked comment blocks: 5. Soft breaks: 3. Hard breaks: 0.')
assert log.contains('BUILD SUCCESS')
