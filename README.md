# elkromm-tools

Command line tools built on [elkromm](https://github.com/upaternostro/elkromm), the Java
library that speaks Elkron's alarm protocol. They work on the configuration of an Elkron
MP-508 control panel: they copy it from a Hi-Connect export file or from a live panel to other
formats, or to another live panel.

**Status: work in progress.** Nothing has been released yet (`0.1-SNAPSHOT`), and parts of
the tools are still missing (see the [Roadmap](#roadmap)).

## Disclaimer

Elkron is a trademark of Urmet S.p.A. Hi-Connect is a software product developed
and distributed by Urmet S.p.A. under the Elkron brand.

This project is not endorsed, sponsored, affiliated with, nor approved by Urmet. The
knowledge about the protocol comes from the same independent, interoperability-oriented
analysis described in the [elkromm disclaimer](https://github.com/upaternostro/elkromm#disclaimer),
which also applies here.

These tools are intended for use with alarm systems that the user legitimately owns or
is otherwise authorized to access.

**This software interacts with a physical security system.** It is provided "as is",
without warranty of any kind, as detailed in the EUPL v1.2 (see [License](#license)).
It must not be relied upon as the sole means of protecting life, property, or safety.
Use entirely at your own risk.

The tools can also **write** to a panel, replacing its configuration (see
[Writing to a panel](#writing-to-a-panel)). This is a destructive operation: the tools check the
destination and save a backup of it first, but a failed write can still leave the panel with a
mix of the old and the new configuration. So far writing has been tested only against the
elkromm [emulator](https://github.com/upaternostro/elkromm#emulator), not against a real panel.

## Features

- Copy the configuration of a panel to one or more destinations in a single run, reading it from:
  - a Hi-Connect export file (or standard input)
  - a live panel, over the LAN
- Destinations:
  - a Hi-Connect export file, rebuilt from the decoded configuration
  - a pretty-printed JSON file
  - a properties file for the elkromm [emulator](https://github.com/upaternostro/elkromm#emulator)
  - a plain-text dump of the configuration objects (`toString()`), meant for debugging
  - a live panel, whose configuration is replaced (see [Writing to a panel](#writing-to-a-panel))
- Before writing to a panel the tools check that it matches the configuration to write, save a
  backup of it, ask for confirmation, and verify every block they write
- Readers and writers are pluggable: new formats can be added without touching the tool
  (see [Adding a medium](#adding-a-medium))

## Requirements

- Java 8 or later
- Maven
- [elkromm](https://github.com/upaternostro/elkromm), which in turn uses
  [mock-ipc](https://github.com/upaternostro/mock-ipc)
- An Elkron MP-508 v3 alarm system equipped with a LAN expansion board (only required to
  talk to a real panel)

## License

This software is licensed under EUPL v1.2 or above. See [LICENSE.md](LICENSE.md) for full license text.

## Usage

The tool is `org.paternostro.elkromm.tools.CopyConfig`, the main class of the jar. Unpack a
release archive (`.zip` or `.tar.gz`) and run:

```
java -jar elkromm-tools-<version>.jar -?
```

The `lib` folder, which holds the dependencies, must stay next to the jar. The same works on a
local build (see [Compile](#compile)), straight from the `target` folder:

```
java -jar target/elkromm-tools-<version>.jar -?
```

The same class can also be started from an IDE. In the examples below `CopyConfig` stands for
the command above.

### Options

Exactly one source is required, and at least one output (a file, or a destination panel).

| Option | Description |
|---|---|
| `-?`, `--help` | Print the usage and exit |
| `-f`, `--file <file>` | Source: a Hi-Connect export file; use `-` to read from standard input |
| `-h`, `--host <host>` | Source: IP address or host name of a live panel |
| `-c`, `--plant-code <code>` | Plant code of the source panel (default `55555555`), or the whole code of an export, which holds only its first four digits; see [Plant code and PIN](#plant-code-and-pin) |
| `-p`, `--port <port>` | TCP port of the source panel (default `8030`); only with `--host` |
| `-t`, `--tech-pin <pin>` | Technician user PIN of the source panel; only with `--host` |
| `-o`, `--connection-options <options>` | Connection options of the source panel, see [Connection options](#connection-options); only with `--host` |
| `-X`, `--export <file>` | Output: Hi-Connect export file; use `-` for standard output |
| `-J`, `--json <file>` | Output: JSON file; use `-` for standard output |
| `-E`, `--emulator <file>` | Output: emulator properties file; use `-` for standard output |
| `-S`, `--to-string <file>` | Output: plain-text dump of the configuration objects; use `-` for standard output |
| `-H`, `--dst-host <host>` | Output: IP address or host name of the destination panel, to write to |
| `-P`, `--dst-port <port>` | TCP port of the destination panel (default `8030`); only with `--dst-host` |
| `-C`, `--dst-plant-code <code>` | Plant code of the destination: it replaces the one of the source in every output, and logs in to the destination panel (default for the panel `55555555`); see [Plant code and PIN](#plant-code-and-pin) |
| `-T`, `--dst-tech-pin <pin>` | Technician user PIN of the destination: it is written to the emulator properties, and logs in to the destination panel; see [Plant code and PIN](#plant-code-and-pin) |
| `-O`, `--dst-connection-options <options>` | Connection options of the destination panel, see [Connection options](#connection-options); only with `--dst-host` |
| `--overwrite-without-asking` | Do not ask for confirmation before overwriting the destination panel; only with `--dst-host` |
| `--backup-dir <dir>` | Directory where the backup of the destination panel is saved; only with `--dst-host` |
| `--dry-run` | Check and back up the destination panel, but do not write to it; only with `--dst-host` |
| `-L`, `--level <level>` | Amount of data copied to the outputs. Accepts both a numeric value or symbolic one from the enum: `NO_CREDENTIALS` or `0` leaves out the users and the keys, `CREDENTIALS` or `1` (the default) copies everything; see [Level](#level) |
| `-d`, `--debug [all]` | Log the hex dump of the packets read and written; with `all`, log everything at debug level |

`-f` and `-h` are mutually exclusive, and every file given with `-f` must be a Hi-Connect
export (reading JSON is not implemented yet). Standard output can be used by one output at
most.

### Level

`-L` decides how much of the configuration goes to the outputs, accepting both symbolic or numeric levels:

| Symbolic level | Numeric level | Content |
|---|---|---|
| `NO_CREDENTIALS` | `0` | The configuration without credentials: the users and the keys are left out |
| `CREDENTIALS` | `1` | Everything that is read from the panel, users and keys included (the default) |

At level `0` the users and the keys are not in the export, the JSON, the emulator properties
and the text dump, and a destination panel keeps its own: the blocks of its users and keys are
not written, and the tool checks that nobody changes them while it works. The backup of the
destination panel that is saved before writing is always complete, whatever the level. Level `2`,
which will add the real enablings of the users, is reserved and not implemented yet.

### Plant code and PIN

The plant code is a number between `00000000` and `99999999`, and the technician user PIN one
between `000000` and `999999`. When logging in to a panel and the PIN is missing, it is read from
the environment variable `ELKROMM_PIN` (`ELKROMM_DST_PIN` for the destination panel) and, failing
that, asked on the console; if there is no console either, the default PIN of the emulator is
used. Passing a PIN on the command line leaves it in the shell history and in the process list, so
the variable or the prompt are preferable.

The plant code that ends up in the JSON and in the emulator properties, and in the first four
digits of an export, is decided like this:

1. From a panel it is the code used to log in (`-c`, or its default `55555555`). From an export it
   is the one in the file, but the file holds only the first four digits, and the other four are
   zeroed: `-c` gives the whole code. When it is not given and the output is JSON or properties,
   the tool warns that the code is only partially known.
2. `-C` replaces whatever the previous step found, in every output (an export keeps only the
   first four digits of it, as always). It works with any destination, not only with a panel:
   it is a way to change the plant code on the fly.

The technician user PIN is not part of the configuration of a panel: it is never read from the
panel nor from an export, and the PIN used to log in to the source is never saved. The only
place it can end up in is the emulator properties (`technical.code`), and only if it is given with
`-T`; if it is the default `000000` of the emulator, nothing is written. It is never written to
the JSON.

With a destination panel, `-C` and `-T` are also what the tool logs in with, and the first four
digits of the plant code go in the packets it sends. The configuration written to the panel does
not contain the plant code or the PIN.

### Connection options

`-o` and `-O` take a list of `key=value` pairs separated by commas, for instance
`-o connect_timeout=10,read_timeout=20s`. The keys are:

| Key | Description | Default |
|---|---|---|
| `connect_timeout` | How long to wait for the connection to the panel to be established | `10s` |
| `read_timeout` | How long to wait for the panel to answer | `30s` |
| `keep_alive` | `true` or `false`: turn the TCP keep alive on or off | `false` |

A timeout is a number of seconds, or a number followed by `s` (seconds) or `ms` (milliseconds);
`0` disables it. A key that is not given keeps its default, and an unknown or repeated key, or a
value that is not valid, is an error (exit status 1) reported before connecting to any panel. The
timeouts keep the tool from hanging on a panel that does not answer: when the read timeout
expires the operation fails, and writing to a destination panel stops as described in
[Writing to a panel](#writing-to-a-panel).

On bad arguments the tool prints the usage on standard error and exits with status 1. If the
source cannot be read, or an output cannot be written (a destination panel included), it logs the
error and exits with status 2.

### Examples

Convert an export made with Hi-Connect to JSON and to an emulator properties file:

```
CopyConfig -f export.cfg -J config.json -E emulator.properties
```

Make a backup of a live panel (the PIN is asked on the console):

```
CopyConfig -h 192.168.1.50 -c 55555555 -X panel.cfg
```

Pipe an export into JSON on standard output:

```
CopyConfig -f - -J - < export.cfg
```

Restore an export to a panel (the backup of the panel is saved first, and the PIN and the
confirmation are asked on the console):

```
CopyConfig -f export.cfg -H 192.168.1.60 -C 55555555
```

The same, but only checking that the panel can receive the export and saving its backup, without
writing anything to it:

```
CopyConfig -f export.cfg -H 192.168.1.60 -C 55555555 --dry-run
```

Copy the configuration of a panel to another one, and keep a JSON copy of it:

```
CopyConfig -h 192.168.1.50 -H 192.168.1.60 -J config.json
```

### Writing to a panel

With `--dst-host` the configuration read from the source replaces the one of the destination
panel. The run goes through these steps:

1. If neither `--overwrite-without-asking` nor `--dry-run` is given and there is no console to ask
   the confirmation on, the tool stops before connecting to the panel, with status 1.
2. It connects to the destination panel and checks that it can receive the configuration: it
   must have the same expansions, keypads and readers, at the same addresses, as the source,
   and no partition may be armed. All the differences found are reported together. If the
   configuration leaves out the users or the keys (see [Level](#level)), the tool also warns about
   the users and keys of the panel that are associated to partitions the new configuration does
   not have, unless they are associated to all of them. A warning does not stop the run: it is
   logged, and shown again before the confirmation.
3. It reads the whole configuration of the destination panel and saves it as a backup in
   `~/.elkromm/backups` (or in the directory given with `--backup-dir`), in a file named
   `<host>-before-restore-<yyyyMMdd-HHmmss>.cfg`. The file is readable only by its owner, as it
   holds the whole configuration of the alarm system, and so is the directory when the tool
   creates it. If the backup cannot be saved, nothing is written to the panel. Its path is
   logged.
4. It asks the confirmation (`[y/N]`), unless `--overwrite-without-asking` or `--dry-run` was
   given.
5. It writes the configuration one block at a time: areas and partitions, users, keys,
   expansions, keypads (only if the panel has them), readers (same), phone numbers and sending
   codes, phone parameters, PSTN/GSM, SMS, C200B parameters, time programmer and parameters
   enablings.

Before the first block and after every one the tool reads the checksums kept by the panel and
checks all of them. It stops at the first problem: a block that did not get the checksum it
should have, or a block, written or not, that someone else (for example from a keypad) changed
in the meantime. Nothing is rolled back: the panel keeps the blocks written so far, and the
backup saved at step 3 is the way to restore it. The error tells which block failed.

With `--dry-run` the run stops after step 3: the panel is connected to, checked and backed up (the
backup file stays where it was saved), but the confirmation is not asked and nothing is written to
it. The tool logs "Dry run, no data written to the panel" and exits with status 0 if the check and
the backup went well, and with status 2 if they did not. A successful dry run says that the panel
would not be refused, not that the writing will go well. Outputs to files are written as usual.

The configuration written is the one of the source, plant code and PIN excepted: with a panel
as destination `-C` and `-T` are only used to log in.

### Output formats

- **Export**: the same binary format written by Hi-Connect, a signature followed by the
  protocol packets of every part of the configuration. Only the first four digits of the plant
  code are stored.
- **JSON**: the whole configuration, one object member per part (peripheral units, expansions
  with their inputs and outputs, keypads, readers, time programmer, areas and partitions, phone
  parameters and numbers, C200B parameters, SMS, PSTN/GSM, users, keys, parameters enablings).
- **Properties**: the whole configuration, in the format read by the elkromm emulator. Values
  equal to the emulator defaults are left out, and so are unused inputs and outputs. The plant
  code and, if given with `-T`, the technician user PIN are included. At the moment, it cannot
  be read back by this tool.
- **To string**: the output of the `toString()` method of every part of the configuration. It
  is meant for debugging and has no fixed layout.

## Project structure

- `org.paternostro.elkromm.tools` — the `CopyConfig` tool, and `Medium`, which names the formats
  and places the configuration can be read from or written to
- `org.paternostro.elkromm.tools.model` — `Model`, the in-memory configuration, independent of
  the medium it comes from
- `org.paternostro.elkromm.tools.model.actions` — one reader and/or writer per medium, and
  `ModelActionFactory`, which creates them
- `org.paternostro.elkromm.tools.serializers` — Jackson serializers for the JSON layout of some
  parts of the model

Reading and writing are decoupled from the medium: a `ModelReader` produces a `Model` and a
`ModelWriter` consumes it, so any source can be combined with any output. A reader or writer
never closes the stream or the connection it works on: whoever opened it closes it.

## Adding a medium

A `Medium<R, W>` carries the type of the parameter needed to read from it (`R`) and to write
to it (`W`); a direction that is not supported has type `Unsupported`. The factory ties the
parameter to the medium at compile time, so a medium cannot be given the wrong kind of
parameter.

```java
Medium<InputStream, Unsupported> xml = Medium.readOnly("xml");
ModelActionFactory factory = ModelActionFactory.getFactory();

factory.registerReader(xml, XmlReader::new);        // XmlReader(InputStream) implements ModelReader

ModelReader reader = factory.getReader(xml, inputStream);
Model model = reader.read();
```

Registration is not synchronized: do it at start-up.

## Compile

```
mvn install
```

The build leaves in `target` the jar, a `lib` folder with the runtime dependencies, and the release
archives (`.zip` and `.tar.gz`).

## Documentation

The API is documented with Javadoc. Generate it locally with:

```
mvn javadoc:javadoc
```

The generated HTML is written to an `apidocs` folder under `target` (with the current version of
the Maven Javadoc plugin, `target/reports/apidocs`; the exact location depends on the plugin version).

## Roadmap

* read JSON and properties, and detect the format of the file given with `-f`
* a tool to compare two configurations
* tests

## Credits

* Anthropic Claude for Javadocs and README
