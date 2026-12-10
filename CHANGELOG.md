# Changelog

All notable changes to this project are documented in this file. Entries are grouped
following the [Keep a Changelog](https://keepachangelog.com/) convention (Added / Changed
/ Fixed), summarized from the commit history for readability.

## [Unreleased]

Nothing has been released yet (`0.1-SNAPSHOT`): the entries below sum up everything done since
the first commit (2026-10-14).

### Added
- `CopyConfig`, the command line tool: it copies the configuration of an Elkron MP-508 panel from
  a Hi-Connect backup file (or standard input) or from a live panel, to one or more outputs in a
  single run, and it can be started from the jar or from an IDE
- Outputs: a Hi-Connect backup file, a pretty-printed JSON file, a properties file for the
  elkromm emulator, and a plain-text dump of the configuration objects (`toString()`); `-` as file
  name writes to standard output, at most once per run
- `--debug` option, to log the packets read from and written to the panels
- Plant code, PIN and port of the source panel can be given on the command line; the PIN can also
  come from the environment variable `ELKROMM_PIN` or from the console
- Writing to a live panel with `--dst-host` (and `--dst-port`, `--dst-plant-code`,
  `--dst-tech-pin`, the PIN of the destination also from `ELKROMM_DST_PIN`): `PanelWriter`
  restores the whole configuration, one block at a time. Guards: it checks that the destination
  has the same expansions, keypads and readers (and addresses) as the source and that no partition
  is armed, saves a backup of the panel (`~/.elkromm/backups` or `--backup-dir`, readable only by
  the owner), asks for confirmation (unless `--overwrite-without-asking`), and compares the block
  checksums of the panel before and after every block, stopping at the first mismatch. Tested
  only against the elkromm emulator
- `ModelWriter.verify()`, to let a writer check the destination before `write()`; empty by
  default
- Pluggable media: `Medium`, `ModelReader`/`ModelWriter` and `ModelActionFactory`, to add formats
  without touching the tool
- GitHub CI workflow, README and Javadocs

### Changed
- `PropertiesWriter` now covers the whole configuration, not only the number of units
  and the inputs and outputs
- The first four digits of the plant code are taken from the backup file when it was not given
- Follows the changes of `elkromm` up to 0.6: scalar partition defaults, enum values for the entry
  and exit delays, `keyboards` renamed to `keypads`, `Command.ObjectType` default; depends on the
  released `elkromm` 0.6
- Resources (streams and connections) opened by `CopyConfig` are closed by whoever opens them
- Options rationalized, with the defaults for plant code, PIN and port taken from the emulator
  `Config`, and plant code and PIN parsing made stricter
- `slf4j-simple` has `runtime` scope

### Fixed
- Several bugs found in the code reviews of the first days, and the assembly of the release
  archives
