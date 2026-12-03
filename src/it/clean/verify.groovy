// A clean project passes, with no warning.
def log = new File(basedir, 'build.log').text
assert log.contains('Checked comment blocks: 2. Soft breaks: 0. Hard breaks: 0.')
assert log.contains('BUILD SUCCESS')
