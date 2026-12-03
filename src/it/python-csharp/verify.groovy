// The check reads Python and C# files, and fails on their hard breaks.
def log = new File(basedir, 'build.log').text
assert log.contains('[WARNING] app/build.py:5 has 5 sentences; the soft limit is 4.')
assert log.contains('[ERROR] app/build.py:8 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] src/Hero.cs:3 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] src/Hero.cs:13 describes old code: "no longer".')
assert !log.contains('Hero.cs:8')
assert !log.contains('not a comment')
assert log.contains('Comment breaks over a hard limit: 3. Each is listed above.')
