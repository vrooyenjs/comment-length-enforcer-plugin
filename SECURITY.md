# Security policy

## Supported versions

Security fixes go into the latest release only. Until the first release,
they go into the `main` branch.

## Report a vulnerability

Please don't open a public issue, pull request or discussion for a
vulnerability. Report it in private through GitHub:

1. Open the
   [report form](https://github.com/vrooyenjs/comment-length-enforcer-plugin/security/advisories/new).
   It needs a GitHub account.
2. Describe the problem and what an attacker can do with it.
3. Add the plugin, Maven and Java versions, and the smallest file or POM
   that shows the problem.

If the form does not open, open an issue that asks for a private contact,
and leave the details out of it.

## What happens next

One person maintains this project in their spare time, so these times are
goals:

- Within 7 days: a first reply.
- Within 14 days: an answer on whether the report is accepted, and why.
- Within 90 days: a fix and a public advisory. If a fix needs more time,
  we agree on a new date.

Please keep the details private until the advisory is out. The advisory
names the affected and fixed versions, and credits you unless you ask it
not to.

## What counts

The plugin reads the files of a project during its build. It writes no
files, runs no code from them and makes no network connections. These are
vulnerabilities:

- A file in the project makes the plugin run code, write a file or
  connect to a network.
- The plugin puts text from a file outside the project into the build
  log.
- A small file makes the build hang or run out of memory.
- A dependency has a vulnerability that the plugin exposes.

These are bugs, so please open a normal issue for them:

- The plugin misses a comment, or reports one that is fine.
- A tool that only the project's own build uses has a vulnerability that
  does not reach users of the plugin.
