## 1. Annotation and builder

- [x] 1.1 Add `ApiDoc` and `ApiSection` to the `api` package as in design.md decisions 1 and 3; verify
  `mvn -q compile` passes
- [x] 1.2 Add `ApiReferenceService` to `api.service` with `buildReference(List<Class<?>> apiClasses)` that renders
  the text of the first class and, for every class, its entries: signatures (decision 5), overloads in one entry,
  `GENERAL` entries first, sections in enum order, entries by name (decisions 4 and 6); verify with the tests of 1.4
- [x] 1.3 Add the "Types" part to `ApiReferenceService`: types reached through signatures, lists, arrays and record
  components, listed by name with the record and enum layout of decision 6; verify with the tests of 1.4
- [x] 1.4 Add `ApiReferenceServiceTest` with small annotated fixture classes that covers: argument names and types,
  result type, no result for `void`, `| None` for a `@Nullable` result, argument and component, two overloads in one
  entry, order of sections and of names, a multi-line text under its list item, a record with a described and an
  undescribed component, an enum, a type reached only through a list and through a component, equal text of two
  builds; verify `mvn -Dtest=ApiReferenceServiceTest test` passes

## 2. Facts the descriptions depend on

- [x] 2.1 Add `@Nullable` to the arguments listed in design.md decision 5 after reading that each method handles
  `null`; verify `mvn -q compile` shows no new NullAway warnings
- [x] 2.2 Add a case to `JepInterpreterTest` in which Python code passes a function to a Java method that takes a
  `Callable` and gets its result back; verify the test passes, or, when Jep rejects the function, make the case
  assert the rejection; note the outcome for the descriptions of `withLock` and `withUndo` in 3.1

## 3. Descriptions

- [x] 3.1 Annotate `Api`: the type with the general rules of design.md decision 7 (from the current
  `api-reference.md` sections "GeoHammer script API", "Rules", "Arrays" and the import line of "Types"), and every
  public method with its text and section (decisions 2, 3, 10, 11); verify with the coverage test of 3.5
- [x] 3.2 Annotate `FileApi`: the type and every public method; verify with the coverage test of 3.5
- [x] 3.3 Annotate `SeriesApi` and `ScriptApi`: the types and every public method; verify with the coverage test
  of 3.5
- [x] 3.4 Annotate the types of `api.domain`: every type, the components and enum constants whose name does not tell
  the meaning, unit or bounds, and the public methods that are not accessors; replace the comments that state the
  same fact; verify with the coverage test of 3.5
- [x] 3.5 Add the coverage test over the real classes in the `api` test package with the checks of design.md
  decision 9, writing the built reference to `target/api-reference.md`; keep the list of API classes as one constant
  of `Api` that both `getApiReference` and the test use; verify the test passes

## 4. Switch over

- [x] 4.1 Inject `ApiReferenceService` into `Api` and make `getApiReference` return its result for the API classes;
  remove `API_REFERENCE_PATH`, the resource reading and the `IOException` of the method; verify `mvn -q compile`
  passes and `GetApiReference` needs no change
- [x] 4.2 Read `target/api-reference.md` as a whole against the current `api-reference.md` and the table of
  design.md decision 10: every fact of both is present, the writing rules of decision 11 hold, nothing is said
  twice; fix the annotations and report the size of the document in lines and bytes next to the 147 lines of the
  old one
- [x] 4.3 Remove `src/main/resources/api-reference.md`; verify a search for `api-reference.md` finds it only in
  `target/` and in the coverage test
- [x] 4.4 Check that the description of the `get_api_reference` tool still says what the reference holds and change
  its wording only where it does not; verify the MCP tests pass

## 5. Project specs

- [x] 5.1 Update `spec/overview.md`: the API section (the reference is built by `ApiReferenceService` from
  `@ApiDoc`, not read from a resource; `ApiReferenceService` in the list of `api.service`) and the "Add an API
  operation" recipe (describe the operation with `@ApiDoc` and a section instead of editing `api-reference.md`);
  verify no mention of the resource is left in `spec/`

## 6. Verify

- [x] 6.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 6.2 Invoke the `code-review` skill (not the `code-review:code-review` plugin) on the uncommitted changes with
  this change's proposal and specs as the completeness reference, fix critical and major issues, and report the
  scores and any issues left open

## 7. Descriptions in the structure of a numpy docstring

- [x] 7.1 Extend `ApiDoc` with `details`, `returns`, `raises` (`ApiDoc.Raises`) and the `PARAMETER` target as in
  design.md decision 1, and give `ApiSection.GENERAL` a heading; verify `mvn -q compile` passes
- [x] 7.2 Add a case to `JepInterpreterTest` that shows which Python exception embedded code gets for
  `IllegalArgumentException`, `IndexOutOfBoundsException`, `IOException` and `IllegalStateException`; verify the test
  passes and use its outcome for decision 6a
- [x] 7.3 Rework `ApiReferenceService` to the layout of design.md decision 6: an entry per operation under its name
  with signatures, sentence, details, `Parameters`, `Returns` and `Raises`; records with `Parameters` and `Methods`,
  enums with `Values`; names of Python exceptions (decision 6a); joined lines of wrapped texts; update
  `ApiReferenceServiceTest` to it; verify `mvn -Dtest=ApiReferenceServiceTest test` passes
- [x] 7.4 Rewrite the `@ApiDoc` of `Api`, `FileApi`, `SeriesApi`, `ScriptApi` and of all their public methods to the
  rules of design.md decision 11: a sentence, details, a text per argument, the result and the failures, each fact
  checked against the code it describes; verify with the coverage test of 7.6
- [x] 7.5 Describe every record component and every enum constant of `api.domain`, and give the types a sentence and
  details; verify with the coverage test of 7.6
- [x] 7.6 Extend the coverage test with the checks of design.md decision 9 on arguments, results, failures, fields,
  the one-sentence start and the longest overload; verify `mvn -Dtest='ApiReference*Test' test` passes
- [x] 7.7 Read `target/api-reference.md` as a whole and report its size in lines and bytes
- [x] 7.8 Update `spec/overview.md` for the attributes of `@ApiDoc` and what an API operation has to describe; verify
  it names no layout that the builder no longer writes

## 8. Verify again

- [x] 8.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 8.2 Invoke the `code-review` skill (not the `code-review:code-review` plugin) on the uncommitted changes with
  this change's proposal and specs as the completeness reference, fix critical and major issues, and report the
  scores and any issues left open

## 9. Flat annotations

- [x] 9.1 Split the annotation as in design.md decision 1: `ApiDoc` with a single text, repeatable `ApiParam`,
  `ApiReturn`, and `ApiSection` as an annotation with the nested enum `Section`; verify `mvn -q compile` passes
- [x] 9.2 Rework `ApiReferenceService` and `ApiReferenceServiceTest` to the layout of design.md decision 6: the text
  of `@ApiDoc`, `Parameters` with the arguments that have an `@ApiParam`, `Returns` only with an `@ApiReturn`, no
  failures part; verify `mvn -Dtest=ApiReferenceServiceTest test` passes
- [x] 9.3 Rewrite the annotations of `Api`, `FileApi`, `SeriesApi`, `ScriptApi` and their public methods to the
  rules of design.md decision 11, with the signatures back as they were and the failures in the descriptions; merge
  the sentence and the details of the `api.domain` types into one text; verify with the coverage test of 9.4
- [x] 9.4 Change the coverage test to the checks of design.md decision 9; verify
  `mvn -Dtest='ApiReference*Test' test` passes
- [x] 9.5 Read `target/api-reference.md` as a whole and report its size in lines and bytes
- [x] 9.6 Update `spec/overview.md` for the four annotations and what an API operation has to describe

## 10. Knowledge of the MCP tool descriptions

- [x] 10.1 Compare every MCP tool description, argument description and the server instructions with
  `target/api-reference.md`, check each missing fact against the code and add it to the texts as listed in design.md
  decision 10; verify `mvn -Dtest='ApiReference*Test' test` passes

## 11. Verify again

- [x] 11.1 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings
- [x] 11.2 Invoke the `code-review` skill (not the `code-review:code-review` plugin) on the uncommitted changes with
  this change's proposal and specs as the completeness reference, fix critical and major issues, and report the
  scores and any issues left open

## 12. Plain list of methods

- [x] 12.1 Rework `ApiReferenceService` to the layout of design.md decision 6: every type a section of the first
  level, the methods of a type a plain list by name with an entry per overload, and the inner class `Markdown` that
  writes sections, lists and blocks
- [x] 12.2 Remove `ApiSection` and every `@ApiSection` of `Api` (design.md decision 3); verify `mvn -q compile` passes
- [x] 12.3 Change `ApiReferenceServiceTest` and the coverage test to the layout of 12.1; verify
  `mvn -Dtest='ApiReference*Test' test` passes
- [x] 12.4 Update `spec/overview.md`, the proposal, the delta spec and design.md for the three annotations and the
  plain list
- [x] 12.5 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings

## 13. Script texts follow the script runtime

- [x] 13.1 Bring the texts of `Api`, `runScriptCode`, `ScriptApi`, `ScriptApi.run` and `ScriptParameter.defaultValue`
  in line with the runtime: no `sources()` and no `stepwise_undo`, `source-path`, a run per file with its undo steps,
  a `LINE_INDEX` script gets the whole file, typed values of `params`, a run is a task the user can cancel
- [x] 13.2 Name records and enums in the import rule of `Api` instead of the "Types" section
- [x] 13.3 Update `spec/overview.md`, the delta spec and design.md; verify `mvn -Dtest='ApiReference*Test' test`
  passes

## 14. Times as numbers

- [x] 14.1 Change `FileSampling.startTime` and `endTime` to `double`, seconds since 1970-01-01 UTC, so that no result
  of the API is a `java.time` object; `McpAssemblers.fileSampling` writes them as ISO 8601 text in UTC
- [x] 14.2 Update `FileSamplingTest` and `AssemblersTest`, add a case to `McpAssemblersTest`; verify `mvn test` passes

## 15. Every overload is described

- [x] 15.1 Add an `@ApiDoc` to the seven overloads of `Api`, `FileApi` and `SeriesApi` that had none: one sentence and
  a reference to the overload with the most arguments; drop "when omitted" from the texts of the full overloads
- [x] 15.2 Change the coverage test to require an `@ApiDoc` on every public method of the API classes and of the
  domain types; verify `mvn -Dtest='ApiReference*Test' test` passes
- [x] 15.3 Update `spec/overview.md`, the delta spec and design.md

## 16. Reference for embedded code only

- [x] 16.1 Add cases to `JepInterpreterTest` for what the reference says about Python values: a list, a dict, a
  returned list and map, a `byte[]` as bytes, a numpy array as a copy, globals of a run
- [x] 16.2 Add `embedded` to `ScriptSchema` and `bounds` to `GridSummary`, with `Assemblers`, `McpAssemblers` and
  their tests; `displayName` of `ScriptSchema` is `@Nullable`
- [x] 16.3 Fix the texts a reader had to guess at: `estimateGridParams`, series of a GPR file, `ScriptSchema`,
  `withUndo`, chained filters, which series have a chart, `getGridImage` after `buildGrid`, line indices; say
  "independently" and "clamped"
- [x] 16.4 Add to the text of `Api` the rules for lists, dicts and functions, stale lines and ranges, the package of
  the types, text values and images, the "Runs" block and the "Examples" block; the CSV format to `exportCsv` and
  `importCsv`, the dtype and the copy to `toNdArray`, the names of roles, palettes and spectrums to their `list*`
  calls, with a case of `ApiReferenceTest` that keeps the lists in step with the code
- [x] 16.5 Remove the contract of command-line scripts from the texts of `ScriptApi`, `ScriptApi.run`,
  `createScript` and `ScriptParameter` and from the descriptions of `create_script`, `run_script` and `list_scripts`;
  `create_script` stores an embedded script
- [x] 16.6 Update `spec/overview.md`, the proposal, the delta specs of `app-api` and `mcp-tools` and design.md
- [x] 16.7 Run `mvn clean package` and fix new compilation errors and Error Prone/NullAway warnings

## 17. Series count and requirements of a stored script

- [x] 17.1 `FileSummary.numSeries` counts the series of every file; no text states a number of series for a GPR file
- [x] 17.2 `ScriptService.createScript` removes the requirements file of the script it stores, through
  `ScriptDependencies.removeRequirements`
- [x] 17.3 Update the delta spec and design.md; run `mvn clean package`

## 18. Wording follows the code names

- [x] 18.1 Name things in the texts as the code does: schema (not description) of a script, semantic (not role) of a
  series, locked (not held) files, attributes of a record, members of an enum, image (not picture)
- [x] 18.2 Shorten the text of `withUndo` to what its snapshot and its undo frame are
- [x] 18.3 `splitLine` is rejected for a file without a Line series; the rules of `Api` say which line edits need one
  and which file a shared file name addresses
- [x] 18.4 Add an example of `createScript` with the positional arguments of `ScriptParameter` and `ScriptSchema`,
  pinned by a case of `JepInterpreterTest`
- [x] 18.5 Update `spec/overview.md`, the delta spec and design.md; run `mvn clean package`

## 19. Compact wording

- [x] 19.1 Shorten the sentences of the texts of `Api`, `FileApi`, `SeriesApi`, `ScriptApi` and the domain types
  without dropping a fact; state once what two texts repeated (the series of a GPR file, the suffixes of the filters,
  the fixed template names, the legacy format)
- [x] 19.2 Run `mvn clean package`

## 20. Texts cut to what a caller cannot derive

- [x] 20.1 Cut the opening rules of `Api`: no examples section, no rule that an operation or a type states itself
- [x] 20.2 Drop the texts of arguments and results that say no more than the name and the type, the lists of what a
  returned type holds, internals and purpose hints; shorten the references of overloads
- [x] 20.3 Move the Python types of parameter values to `ScriptParameter`, the suffixes of the filters to `filter`,
  the meanings of the palettes to `listPalettes`
- [x] 20.4 Say "undo frame" in the texts; describe the origin as an id unique to the caller
- [x] 20.5 `isFileOpen` takes a file name or an absolute path, as the other calls do (taken back in 22.2)
- [x] 20.6 Bring `ApiReferenceTest` and `ApiReferenceServiceTest` in line with the method headings of the generator
- [x] 20.7 Update `spec/overview.md`, the delta spec and design.md; run `mvn clean package`

## 21. Review of the cut texts

- [x] 21.1 `createScript` says to set `embedded` of the schema
- [x] 21.2 The rules of `Api` say that lines, ranges and mark indices are stale after a call that removes values or
  renumbers lines
- [x] 21.3 The MCP tool descriptions say "undo frame"
- [x] 21.4 Run `mvn clean package`

## 22. Code review

- [x] 22.1 The rules of `Api` and `build_grid` say that `createSeries` and `buildGrid` make no sense on a GPR file
- [x] 22.2 `isFileOpen` takes an absolute path again
- [x] 22.3 Say "undo frame" in the delta spec, design.md, proposal.md and `spec/overview.md`
- [x] 22.4 Delete `ApiReferenceServiceTest` and `ApiReferenceTest`; `spec/overview.md` and design.md decision 9 say
  that the texts are not tested
- [x] 22.5 Run `mvn clean package`

## 23. Script runs in the specs

- [x] 23.1 Check every requirement of `script-execution` and the script requirements of `app-api` against the
  runtime code (`ScriptRunner`, the two executors, `JepInterpreter`, `ScriptDependencies`, `PythonEnvironment`,
  `ScriptService`, `ScriptExecutionTool`)
- [x] 23.2 Add the delta spec of `script-execution`: 3 added, 10 modified and 4 removed requirements
- [x] 23.3 In the `app-api` delta change "Script run returns the outcome of the script" and "Data changes can be
  undone in the app", and add "Python code is run without being stored"
- [x] 23.4 Name `script-execution` in proposal.md and the dropped behavior in design.md; verify
  `openspec validate generate-api-reference --strict`
- [x] 23.5 Add the delta spec of `uxo-anomaly-marker`: a run is two undo frames
