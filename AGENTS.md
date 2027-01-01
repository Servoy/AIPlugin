# Servoy AI Plugin — AGENTS.md

## Project Overview

This is a **Servoy runtime plugin** (`plugins.ai`) that exposes AI capabilities to Servoy Solutions. It provides a scripting API for chat completions, embeddings, vector stores, and tool use (including MCP) — backed by multiple LLM providers.

- **Package**: `com.servoy.extensions.aiplugin` (Maven artifact `com.servoy:servoy-aiplugin`)
- **Packaging**: OSGi bundle (Apache Felix `maven-bundle-plugin`)
- **Java**: 21
- **Build**: Maven via the wrapper (`./mvnw package` produces the bundle JAR plus provider-specific ZIP assemblies)
- **Test framework**: JUnit 5 + Mockito
- **Coverage**: JaCoCo (`target/site/jacoco/jacoco.xml`), uploaded to the combined Servoy coverage job on Jenkins by the GitHub workflow
- **Primary dependency**: [LangChain4j](https://github.com/langchain4j/langchain4j) (version in the `langchain4j.version` property of `pom.xml`)
- **Servoy SDK**: `2026.3.x` (`servoy.version` property)

## Repository Layout

The git root is the opencode project root; the plugin itself is in a subdirectory.

```
.                                       — git root = opencode project = Eclipse project "servoy-aiplugin"
├── AGENTS.md, opencode.json            — this file and the opencode config
├── docs/                               — specs (*.spec.md)
├── .opencode/                          — commands, plugins, sdd project-context, skills
├── .github/workflows/maven.yml         — CI build, pre-release and coverage upload
├── Example_AI_Plugin/                  — example Servoy solution
└── com.servoy.extensions.runtime.aiplugin/   — the plugin (pom.xml, src/, mvnw) = Eclipse project "com.servoy.extensions.runtime.aiplugin"
```

`servoy_base`, `servoy_shared`, `org.eclipse.dltk.javascript.rhino` and `target` in the root are generated or unpacked by the build; do not edit or commit them.

## Supported AI Providers

| Provider | Chat Builder | Chat Delegate | LangChain4j Module |
|-----------|---------------------|----------------------|-------------------------------|
| OpenAI | `OpenAiChatBuilder` | `OpenAiChatDelegate` | `langchain4j-open-ai` / `langchain4j-open-ai-official` |
| Anthropic | `AnthropicChatBuilder` | `AnthropicChatDelegate` | `langchain4j-anthropic` |
| Google Gemini | `GeminiChatBuilder` | `GeminiChatDelegate` | `langchain4j-google-ai-gemini` |
| AWS Bedrock | `BedrockChatBuilder` | `BedrockChatDelegate` | `langchain4j-bedrock` |

## Architecture

### Package Structure

```
com.servoy.extensions.aiplugin
├── AIPlugin.java              — Servoy IClientPlugin entry point
├── AIProvider.java            — Scripting API exposed as plugins.ai (IScriptObject)
├── AiPluginService.java       — Interface for server-side service
├── ProviderLoader.java        — Dynamic provider loading
├── chat/
│   ├── Assistant.java         — LangChain4j AiService interface
│   ├── BaseChatBuilder.java   — Abstract builder with shared config (tools, MCP, memory)
│   ├── *ChatBuilder.java      — Provider-specific builders (fluent API, @JSFunction)
│   ├── *ChatDelegate.java     — Provider-specific model wiring (internal)
│   ├── ChatClient.java        — Wrapper returned to Servoy scripting
│   ├── ChatResponse.java      — Response wrapper for scripting
│   ├── MCPClientBuilder.java  — MCP tool integration builder
│   └── ToolBuilder.java       — Custom tool definition builder
├── embedding/
│   ├── EmbeddingModel.java            — Scripting API for embeddings
│   ├── EmbeddingStore.java            — Scripting API for vector store operations
│   ├── ServoyEmbeddingStore*.java     — Servoy-integrated vector store (PostgreSQL/pgvector)
│   ├── *EmbeddingModelBuilder.java    — Provider-specific embedding model builders
│   ├── *EmbeddingModelDelegate.java   — Provider-specific embedding wiring
│   ├── SearchResult.java              — Embedding search result wrapper
│   ├── MetaDataKey.java               — Metadata column definitions
│   ├── EmbeddingMetaDataColumnAdder.java — Dynamic metadata column support
│   └── pdf/ApachePdfBoxDocumentParser.java — PDF document parsing
├── database/
│   ├── DatabaseHandler.java           — Database operations + DatabasedProduct enum
│   └── postgres/                      — PostgreSQL-specific (pgvector, indexes)
├── server/
│   ├── AiServerPlugin.java            — Servoy IServerPlugin entry point
│   ├── AiPluginServiceImpl.java       — Server-side service implementation
│   ├── ServoyEmbeddingStoreServerImpl.java — Server-side embedding store
│   └── TableModel.java                — Table structure definitions
└── tools/
    └── builtin/ServoyBuiltInTools.java — Built-in Servoy tools for AI agents
```

### Design Pattern

The plugin follows a **Builder → Delegate → Client** pattern per provider:
1. **Builder** (`*ChatBuilder`): Fluent API exposed to Servoy scripting via `@JSFunction` annotations
2. **Delegate** (`*ChatDelegate`): Internal class that wires the LangChain4j model with the configured options
3. **Client** (`ChatClient`): The runtime wrapper returned to the Servoy solution for `chat()` / `chatSync()` calls

All builders extend `BaseChatBuilder` which handles shared concerns: tools, MCP clients, memory tokens, and the `AiServices` setup.

## Build & Test

Run Maven from the plugin subdirectory `com.servoy.extensions.runtime.aiplugin/` (that is where `pom.xml` and `mvnw` live; the git root has no `pom.xml`):

```bash
cd com.servoy.extensions.runtime.aiplugin

# Build (produces bundle JAR + provider ZIP assemblies in target/)
./mvnw package

# Run tests (also writes the JaCoCo report to target/site/jacoco/jacoco.xml)
./mvnw test

# Clean build
./mvnw clean package
```

The build fails when line coverage drops below 75% (JaCoCo `check`, bound to the `test` phase). When you run only a subset of the tests (`-Dtest=...`) add `-Djacoco.skip=true` (quote it in PowerShell: `'-Djacoco.skip=true'`), otherwise the check fails on the partial coverage.

Tests live in `src/test/java`, in the same package as the class under test. Surefire hands every class to JUnit (`<include>**/*.java</include>`), which runs what carries `@Test` / `@ParameterizedTest`: the class name selects nothing, so do not add includes or excludes for a test. The XML report uses the physical class names (`package.Class$Nested`), so Jenkins groups the tests by package and class. Reflection only as the last resort: make the member package-private (with a comment) and use it from the test; the full rules are in the `sdd-java-plain` skill and `.opencode/sdd/project-context.md`.

CI (`.github/workflows/maven.yml`) runs `xvfb-run ./mvnw -U -B package` in that directory. On `master` it then uploads `target/site/jacoco/jacoco.xml` through the shared `Servoy/servoy-eclipse/.github/actions/upload-coverage` action (needs the `JENKINS_COVERAGE_URL` variable and `JENKINS_COVERAGE_TOKEN` secret).

The build produces:
- Main bundle JAR (OSGi)
- `zip-core` — core dependencies
- `zip-provider-openai` / `zip-provider-anthropic` / `zip-provider-gemini` / `zip-provider-bedrock` — per-provider dependency ZIPs

## Tooling Instructions

Eclipse MCP tool rules (Code Mode via `execute`, studying Java with the JDT tools, `eclipse-coder` for writes, compile and quick-fix loop, `eclipse-git` usage, build/log/console, running tests, navigation): `servoy-eclipse/opencode_instructions/eclipse-tools.md`, loaded via `/install-skills`; read it if it is not in your instructions. What follows is specific to this repo.

There are two Eclipse projects in this checkout. Pass the right one as the `projectName` parameter for every Eclipse MCP tool call:

- `com.servoy.extensions.runtime.aiplugin` — the plugin. Use it for `pom.xml`, `src/` and everything else under the plugin directory (Java compile, quick fix, refactoring and JUnit tools only work here).
- `servoy-aiplugin` — the git root. Use it for root-level files: `AGENTS.md`, `opencode.json`, `docs/`, `.opencode/`, `.github/`, `README.md`.

### Exceptions — Bash is fine for:

- **Maven commands**: `./mvnw package`, `./mvnw test`, `./mvnw clean`, `./mvnw versions:display-dependency-updates`, etc. (run from `com.servoy.extensions.runtime.aiplugin/`)
- **System commands**: checking environment, running scripts

For vague "where does X live" questions use the semantic index tools (`codebase_context`, `codebase_search`, `implementation_lookup`, `find_similar`); for exact Java facts use the Eclipse tools.

## Code Conventions

- All scripting-facing methods are annotated with `@JSFunction`
- Javadoc on public API methods includes `@sample` blocks for Servoy scripting documentation
- Builder methods return `this` for fluent chaining
- Delegate classes are package-private
- Tests use JUnit 5 nested classes to group test scenarios (e.g., `@Nested class Build`, `@Nested class FluentApi`)
- No comments unless they document behavior, intent, or expected outcomes
