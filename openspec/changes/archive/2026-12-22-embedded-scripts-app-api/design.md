# Design

## Context

`Api` is a facade with file, series and script handles that take and return strings, numbers, lists and `api.domain`
records. Embedded scripts run on the `jep` thread, get a `ScriptContext` and are run by `ScriptRunner`, which takes one
snapshot per file and pushes one undo frame per run.

## Goals / Non-Goals

**Goals:** one API for MCP tools and embedded scripts.

**Non-Goals:** see proposal.md.

## Decisions

1. **Numpy arrays go through `Api` as `jep.NDArray`, in methods with their own names:** `getNumbers`, `setNumbers`,
   `getMarkIndices`, `addMarks`, `removeMarkIndices`. `Assemblers` converts arrays to the lists that the services
   take, NaN to an empty value and back. Alternatives: overloads of `setValues` and `addMarks`; rejected, Jep 4.4.0 does
   not tell `List` from `NDArray` and calls the overload it finds first. Conversion in each script; rejected, every
   script would repeat it.
2. **Undo is left as it is.** Each data change through `Api` pushes its own frame and `ScriptRunner` pushes the frame of
   the run on top of them. The first Undo restores the file as it was before the run.
3. **`ObjectProvider<Api>` in `EmbeddedScriptExecutor`.** `Api` depends on `ScriptService` and `ScriptRunner`, so the
   API is resolved when a script starts.
4. **`getMarkIndices` reads on the FX thread**, where marks are edited.

Threads: each API call of a script waits for its FX work (`Tasks.submitOnFxAndAwait`); a chart shows a change when the
call returns.

## Risks / Trade-offs

- Every changing call snapshots the file and reloads the chart -> scripts write whole series, not single values.
- The frames of the single calls stay under the frame of the run -> further Undo steps go through states inside the run.
