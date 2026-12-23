# fml-lsp — the FML language server

A language server (LSP) for FML: it analyses the FML units of the folders an editor opens and publishes their diagnostics (syntax errors,
unresolved types, validation issues). Editors start it as a separate process: VS Code through the extension of `openflexo-vscode`, Emacs
(eglot), Neovim, IntelliJ (LSP4IJ) or Eclipse (LSP4E) with a command line.

## Building it

From `openflexo-dev`:

    ./gradlew :openflexo-core:fml-lsp:installDist    # build/install/fml-lsp: bin/, lib/, fml-lsp.json
    ./gradlew :openflexo-core:fml-lsp:distZip        # build/distributions/fml-lsp-<version>.zip, the same content

The zip is published on Artifactory with the jar, with the classifier `dist` (`fml-lsp-<version>-dist.zip` there), by the Jenkins job of
openflexo-core. Its root folder is `fml-lsp-<version>/`.

## Launch contract

| What | Value |
|---|---|
| Main class | `org.openflexo.foundation.lsp.FMLLanguageServerLauncher` |
| Java | 17 or later |
| JVM options | those of `fml-lsp.json` (`-Xmx512m -Djava.awt.headless=true`) |
| `--stdio` (default) | the protocol on the standard input and output; nothing else is written on the standard output |
| `--port <n>` | listens on port `n` of the loopback interface and serves one client |
| `--version` | prints `fml-lsp <version>` on the standard output and ends |
| Exit code | 0 after `shutdown` then `exit`; 1 for `exit` alone, a client that goes away, a port in use or a server that cannot start; 2 for a wrong argument |
| Log | on the standard error (`java.util.logging`), the technology adapters found listed at startup |

The start scripts `bin/fml-lsp` and `bin/fml-lsp.bat` take the JVM options of the manifest, and add to their classpath the one of the
environment variable `FML_LSP_CLASSPATH`. A client that builds the command itself runs
`java <jvmOptions> -cp <lib/*>:<extra jars> org.openflexo.foundation.lsp.FMLLanguageServerLauncher`.

## The manifest `fml-lsp.json`

At the root of the distribution, written by the build plugin (`lspServer { }` block of `build.gradle`):

    {
      "name": "fml-lsp", "version": "3.0-SNAPSHOT", "openflexoVersion": "3.0-SNAPSHOT",
      "mainClass": "org.openflexo.foundation.lsp.FMLLanguageServerLauncher",
      "jvmOptions": ["-Xmx512m", "-Djava.awt.headless=true"],
      "classpathVariable": "FML_LSP_CLASSPATH",
      "jars": [ { "file": "lib/...jar", "coordinates": "group:name:version", "sha256": "..." }, ... ]
    }

## Colouring and editing

`editor/` of the distribution holds `fml.tmLanguage.json` (TextMate grammar, sources in `src/main/editor`) and
`language-configuration.json` (brackets, comments, indentation), used by the clients (VS Code, Eclipse). The grammar was generated from
the keywords of `FMLKeywords` and the tokens of `fml.sablecc`: regenerate the rule `keywords` when they change (the other rules are
written by hand).

## Workspace folders

Each folder of the client is a resource center; folders added and removed later are followed (`workspace/didChangeWorkspaceFolders`).
The units needed by the open documents are loaded first, so these are analysed before the rest of the workspace is loaded; a document that
refers to something unknown is analysed once everything is.
Hidden folders (`.git`) and `node_modules` are not loaded, nor are the output folders of the build tools: those of a `.classpath`, `build/` beside a Gradle build file, `target/` beside a
`pom.xml`.

## Technology adapters

Only the core adapters (FML, FML-RT) are in the distribution. Another adapter is supported when its jars are on the classpath of the server
JVM, from the start: they cannot be added later. Each adapter module (`*-ta`) publishes a bundle of these jars, classifier `lsp-bundle`
(`BUILD-F-10` in openflexo-buildplugin): a zip of `lib/*.jar` (the jars of the adapter that the core runtime does not have) and a
`bundle.json` in the same format (its `name` is the module, `json-ta`; `reference` names the core runtime it was computed against). To
use one with the start script:

    FML_LSP_CLASSPATH="$(ls <bundle>/lib/*.jar | paste -sd: -)" bin/fml-lsp

(no `:` at the end of the variable: the JVM would read the empty entry as the current directory). The jars of the variable come after
those of the server, which win when a library is in both.

A unit that uses an adapter absent from the classpath still loads: its roles, behaviours and types of that technology are reported as
unresolved.

## Known limits

- A unit changed outside the editor is only seen if the client reports it (`workspace/didChangeWatchedFiles`).

- Each folder opened by the editor becomes a resource center, which writes `.metadata` files next to the units (`CORE-D-107`).
- The validation warnings of the integrated editor are published too, some of them noisy (`CORE-D-108`).

Records: `CORE-F-34` (launcher), `CORE-F-35` (analysis), `CORE-F-36` (`LSPService`, transports), `CORE-F-37` (adapters), `CORE-F-38`
(distribution) in `openflexo-core/BACKLOG.md`.
