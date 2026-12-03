// The check reads Angular, PowerShell, Bash and YAML files, and fails on their hard breaks.
def log = new File(basedir, 'build.log').text
assert log.contains('[ERROR] src/app/hero.component.ts:3 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] src/app/hero.component.ts:6 describes old code: "no longer".')
assert log.contains('[WARNING] deploy.ps1:1 has 5 sentences; the soft limit is 4.')
assert log.contains('[ERROR] build.sh:5 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] ci.yml:1 has 7 sentences; the hard limit is 6.')
assert !log.contains('ci.yml:8')
assert !log.contains('not a comment')
assert log.contains('Comment breaks over a hard limit: 4. Each is listed above.')
