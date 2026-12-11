# Changelog

All notable changes to this project are documented in this file, following the
[Keep a Changelog](https://keepachangelog.com/) convention.

## [Unreleased]

First version, not released yet (`0.1-SNAPSHOT`).

### Added
- `CopyConfig`, the command line tool: it copies the configuration of an Elkron MP-508 panel
  from a Hi-Connect export file (or standard input) or from a live panel to one or more outputs
  in a single run, and it can be started from the jar or from an IDE
- Outputs: a Hi-Connect export file, a pretty-printed JSON file, a properties file for the
  elkromm emulator, and a plain-text dump of the configuration objects (`toString()`); `-` as file
  name writes to standard output, at most once per run
- Plant code, PIN and port of the source panel can be given on the command line; the PIN can also
  come from the environment variable `ELKROMM_PIN` or from the console
- `--debug` option, to log the packets read from and written to the panels
- Writing to a live panel with `--dst-host` (and `--dst-port`, `--dst-plant-code`,
  `--dst-tech-pin`, the PIN also from `ELKROMM_DST_PIN`): the whole configuration is restored, one
  block at a time. Guards: the destination must have the same expansions, keypads and readers (and
  addresses) as the source and no partition armed; its configuration is saved first
  (`~/.elkromm/backups` or `--backup-dir`, readable only by the owner); the user is asked to
  confirm (unless `--overwrite-without-asking`); the block checksums of the panel are compared
  before and after every block, stopping at the first mismatch. Tested only against the elkromm
  emulator
- Connection options for the source and destination panels (-o, -O): connection and read timeouts,
  keep alive
- Pluggable media (`Medium`, `ModelReader`/`ModelWriter`, `ModelActionFactory`), to add formats
  without touching the tool