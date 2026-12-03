// A clean project passes, with no warning.
def log = new File(basedir, 'build.log').text
assert log.contains('Checked comment blocks: 2. Warnings: 0. Failures: 0.')
assert log.contains('BUILD SUCCESS')
