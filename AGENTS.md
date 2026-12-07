# Instructions for AI coding agents

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [DESIGN.md](DESIGN.md) before you change code. The rules in CONTRIBUTING.md apply to you.

This is a fork of Cubism with its own versions and features. It does not follow the upstream rules on which changes are accepted.

## Rules

- Ask the user before you add a dependency. This includes libraries, test frameworks, Gradle plugins and Maven repositories. A mod that you add support for needs no question.
- Keep a change to what its purpose needs. Do not change the formatting or the names in other code.
- Match the style of the file that you edit. Comments tell why, not what.
- Write commit messages as plain sentences that tell what changed and why.
- When you port code that someone else wrote, keep their credit in the commit.
- If your change makes a statement in README.md, DESIGN.md or CONTRIBUTING.md wrong, correct it in the same commit.

## Before you open a pull request

1. Changes that affect gameplay, generation, or anything visible must be tested in game.
2. In the pull request, write what was tested and not tested.
