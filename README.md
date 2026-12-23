# Aperture Application Runtime

See the [roadmap](TODO.md) for planned work.

Aperture Host runs [A Mini](https://github.com/inari-codes/a-mini) applications
on Android. Platform packages stay under `dev.aperture`.

## App library

Build `assemble:app:debug` in CodeAssist and open **Aperture Host**.
The library starts with a copy of the Counter sample. Use **Run** to launch an
app, **Edit** to open its source, or **Delete** to remove its source and data.
Deleting an app asks for confirmation.

**Create app** adds a starter program. **Install from files** opens Android's
document picker and copies the selected source into the library. Select one
`.mini` file for a single-file app. For a multi-file app, select `main.mini`
and its modules together. Module names must be simple names such as
`math.mini`. An installed copy is independent of the original document.

The host uses app-private storage. The system picker lets the user select
documents without requesting broad storage access. There is currently no
custom per-app permission manager.

## Editor

The editor supports plain-text A Mini source. **Save** writes the current
file, **Run** saves it and launches the app's `main.mini`, and **Files**
opens another source file or creates a module. **Revert** discards the current
file's unsaved changes. Non-entry modules can be deleted from the editor.

Drafts are saved while typing and restored when the file is reopened. Back
offers Save, Discard and Cancel for a changed file. When an app finishes or
Back is pressed during execution, the host returns to the library or editor.

## A Mini source

Apps use line-oriented A Mini syntax. For example, a module named
`math.mini` can contain

```mini
function twice(value)
    return value * 2
end
```

The entry file can import it

```mini
import "math.mini" as math
say math.twice(21)
```

The host also provides native GUI calls such as `gui_window`,
`gui_widget`, `gui_next_event` and `gui_close`. See
[the A Mini documentation](https://github.com/inari-codes/a-mini/tree/main/docs)
and the bundled `app/src/main/assets/apps/counter.mini` example.

## Storage

Each installed app has its own directory under the host's private files
directory, containing a name, `src`, `data` and optional `drafts` folders.
A Mini file operations such as `open` use that app's `data` directory.
Data remains across runs until the app is deleted or the host's app data is
cleared. Source modules are flat files in `src`. Imported documents are
copied, so later edits to the original do not change the installed copy.

## Architecture

- `engine` is the Java 8 lifecycle facade. `LanguageBackend` defines execution
  and `ApertureRuntime` handles errors.
- `dev.aperture.core` contains the source compiler adapter and JSON support.
- `dev.aperture.runtime` contains the bytecode VM and Android backend.
- `dev.aperture.api` defines host services and limits.
- `dev.aperture.modules` loads installed source modules.
- `dev.aperture.std` contains built-ins.
- `dev.aperture.storage` manages the library, source, drafts and app data.
- `dev.aperture.ui` provides native views and back navigation.
- `dev.aperture.tools` contains smoke checks.

The Kotlin VM and Android adapter were adapted from
[inari-codes/a-mini](https://github.com/inari-codes/a-mini) at `7de83be`.
The compiler source and bootstrapped bytecode are in
`app/src/main/assets/runtime/compiler.mini` and `compiler.amb`.
The compiler runs on the device to compile source. Compilation can take
noticeable time on a phone, so execution runs on a worker thread.

## Refresh the compiler seed

On a development machine, install A Mini from its checkout with Python 3.14
or newer. From that checkout, run

```bash
amini --compile compiler.amb selfhost/compiler.mini
```

Copy the matching source and bytecode to the runtime assets directory. Run
the checks after updating the VM or compiler.

## Verification

In CodeAssist, run `run_program` on the `engine` module for the Java lifecycle
smoke test, then build `assemble:app:debug`. The optional
`AMiniChecks.verify(seed, counterSource)` checks compilation and simulated
counter events on a JVM. `StorageChecks.verify(context)` checks installed
modules and draft storage on an Android worker thread. It creates and removes
a temporary test app.

On a device, check installation, editing, draft recovery, Run, Back, deletion
and rotation. Native UI behavior has not yet been verified on a device.
Running apps stop on activity recreation. Multi-file installation currently
accepts flat `.mini` files.

## License

Licensed under the [MIT License](LICENSE).
