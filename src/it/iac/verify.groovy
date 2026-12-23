// The check reads Terraform, ARM, Bicep and CloudFormation files, but not inside their strings.
def log = new File(basedir, 'build.log').text
assert log.contains('[ERROR] infra/main.tf:1 has 7 sentences; the hard limit is 6.')
assert log.contains('[WARNING] infra/azuredeploy.json:4 has 5 sentences; the soft limit is 4.')
assert log.contains('[ERROR] infra/main.bicep:4 has 7 sentences; the hard limit is 6.')
assert log.contains('[ERROR] infra/stack.template:2 has 7 sentences; the hard limit is 6.')
assert !log.contains('Not a comment')
assert !log.contains('tflint')
assert log.contains('Comment breaks over a hard limit: 3. Each is listed above.')
