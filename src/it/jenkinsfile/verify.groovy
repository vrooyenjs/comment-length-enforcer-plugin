// The check reads a Jenkinsfile, and skips comment markers inside its strings.
def log = new File(basedir, 'build.log').text
assert log.contains('[ERROR] Jenkinsfile:1 has 7 sentences; the hard limit is 6.')
assert !log.contains('Jenkinsfile:7')
assert !log.contains('Jenkinsfile:9')
assert log.contains('Comment breaks over a hard limit: 1. Each is listed above.')
