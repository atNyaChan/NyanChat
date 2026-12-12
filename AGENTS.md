# Repository Guidelines

## Project Overview

NyanChat is a native Android LLM chat client that supports switching between different AI providers
for conversations.
Built with Jetpack Compose, Kotlin, and follows Material 3 Expressive (MD3 Expressive) design language.

## Design Language

The UI follows Material 3 Expressive. New and reworked screens should match it rather than the older baseline
Material 3 look (cards with dividers, plain forms).

- The app theme is `MaterialExpressiveTheme` (app/src/main/java/me/rerere/rikkahub/ui/theme/Theme.kt); prefer the
  expressive variants of components, shapes (`MaterialShapes`), emphasized typography (e.g. `titleSmallEmphasized`)
  and motion from `androidx.compose.material3` over hand-rolled equivalents.
- Settings-style and form pages use segmented groups via `CardGroup` (
  app/src/main/java/me/rerere/rikkahub/ui/components/ui/CardGroup.kt) instead of a card with dividers.
- Favor whole-row click targets.

## Unified UI Conventions

The fork consolidates cross-cutting UI behavior into shared components and rules. Reuse them instead
of adding per-screen variants.

- **List items**: reorderable entity lists, favorites, message search results, model pickers,
  network/permission request logs, the sidebar assistant picker and the “copy assistant” list all
  render through the shared `OutlinedItemCard`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/OutlinedItemCard.kt) — full width, outlined,
  16dp corners, whole-card click. List margins and item gaps are 8dp and the card vertical content
  padding is 8dp. Reorderable lists apply the shared `longPressReorder` modifier
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/ReorderableDrag.kt: 0.95 drag scale plus
  haptic feedback) and disable reordering while a search filter is active.
- **Settings and forms**: group options with `CardGroup`; on pages that reuse the settings-home large
  title plus card/list layout, keep 8dp between the title bar and the first item. The gap below the last
  card must match the page’s left/right inset: with the 8dp outer `contentPadding` plus the 8dp item
  padding that means 16dp at the bottom, never half of it (the stats page’s `LazyColumn` follows this).
  A setting with two to four choices renders as a “label + choice buttons” `CardGroup` item via the
  shared `ConnectedChoiceButtons` / `ConnectedChoiceLabel`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/ConnectedChoiceButtons.kt), never
  `SegmentedButton` / `SingleChoiceSegmentedButtonRow`.
  A text input is one `CardGroup` item whose `headlineContent` is the input itself, with the field name in
  the input’s own `label` and the old `description` in `supportingText` — never a `FormItem` that puts the
  title above the input. `FormItem` stays for rows whose content is not a single input (sliders, switches,
  choice rows, chip rows, lists).
- **Bottom sheets**: every bottom sheet must render through the shared `AppBottomSheet` shell
  (`app/src/main/java/me/rerere/rikkahub/ui/components/ui/SheetContent.kt`), and standard sheet content
  must use `BottomSheetColumn`; never write a new `ModalBottomSheet`/`rememberBottomSheetState` or a
  hand-rolled `Column(fillMaxWidth().bottomSheetMaxHeight().padding(...))` wrapper. Override
  `AppBottomSheet` / `BottomSheetColumn` parameters for fixed height fractions, custom padding,
  `imePadding()` or `verticalScroll()`. They already provide `BottomSheetDefaults.DragHandle()` with
  drag-to-dismiss, the `surface` container color, content height up to 95% of the available height,
  and top padding 0dp / bottom 8dp (plus the navigation-bar inset). When the sheet contains a
  `CardGroup`, prefer equal spacing over the uniform bottom gap: the gap below the `CardGroup`
  matches the left/right inset (e.g. 16dp when the sheet uses 16dp horizontal padding). Fixed bottom
  button rows keep 8dp above and 8dp below, and use “Cancel / Confirm” via `common_confirm_action`.
  Titles are horizontally centered and use `MaterialTheme.typography.headlineSmall`, through the
  shared `BottomSheetTitle`.
- **Colors** (`CustomColors`, app/src/main/java/me/rerere/rikkahub/ui/theme/Color.kt): page
  backgrounds, the top bar and all drawers use `surface`; card/list fills use `surfaceContainerLow`
  (`CustomColors.cardColorsOnSurfaceContainer`, `CustomColors.listItemColors`). Every
  `AlertDialog`/`BasicAlertDialog` uses `MaterialTheme.colorScheme.surface`.
- **Shapes**: `OutlinedTextField`s use the theme’s `Shapes.extraSmall` (16dp); search fields use the
  fixed 20dp `SearchFieldShape`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/SearchFieldShape.kt) instead of the
  screen-corner shape. Large containers (`CardGroup`, page cards, dialogs) adapt to the physical
  screen corner via `rememberScreenEdgeCornerShape`
  (app/src/main/java/me/rerere/rikkahub/ui/theme/ScreenCornerShape.kt), falling back to 28dp (the
  「直角」 mode uses 4dp); message bubbles, thinking blocks, shared outlined list cards and file item
  cards keep their own shape.
- **Monospace text / code ligatures**: every piece of monospace text rendered as text (code
  blocks, line numbers, paths, identifiers, logs, JSON, formula source, …) must control ligatures
  from the settings switch `DisplaySetting.enableCodeLigatures` via
  `Boolean.codeFontFeatureSettings`
  (app/src/main/java/me/rerere/rikkahub/ui/theme/FontFeature.kt). Never leave a `FontFamily.Monospace`
  / `JetbrainsMono` style without `fontFeatureSettings = LocalSettings.current.displaySetting
  .enableCodeLigatures.codeFontFeatureSettings`. Markdown is rendered by BetterText
  (`app/src/main/java/me/rerere/rikkahub/ui/components/richtext/MaterialMarkdown.kt`), whose theme has
  no global monospace hook: the chat `MarkdownBlock` rewrites the parsed document through
  `MarkdownDocument.applyDisplaySettings`
  (app/src/main/java/me/rerere/rikkahub/ui/components/richtext/MarkdownDisplaySettings.kt), which also
  applies the bold font weight. Character-cell terminals and the user-chosen chat font are not
  code-ligature targets.
- **Shared components**: loading uses `AppLoadingIndicator`; color picking uses the shared
  `ColorPicker` (ui/src/main/java/me/rerere/ui/common/ColorPicker.kt); custom request Header/Body
  editing uses `CustomRequestProperties`
  (app/src/main/java/me/rerere/rikkahub/ui/pages/assistant/detail/PropertyEditor.kt) in the provider
  drawer, assistant request settings and model advanced settings; whether a request log is an LLM
  call is decided only by `isLlmRequest(log)`
  (app/src/main/java/me/rerere/rikkahub/data/ai/RequestInterceptController.kt); tabbed pages use the
  shared `HorizontalPager` wrapper
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/HorizontalPager.kt), which forwards to the
  foundation pager with `overscrollEffect = null` so swiping between pages never stretches — never
  import `androidx.compose.foundation.pager.HorizontalPager` directly.
- **Text fields**: never use the deprecated value-based `BasicTextField(value = …)` or the
  deprecated `VisualTransformation` / `PasswordVisualTransformation`. Editable fields are state based
  (`BasicTextField(state = …)`, `OutlinedTextField(state = …)`, `TextField(state = …)`): restrict
  input with `InputTransformation`, style or mask displayed text with `OutputTransformation`, and
  set line behavior with `TextFieldLineLimits` (`SingleLine` /
  `MultiLine(minHeightInLines, maxHeightInLines)`) instead of `singleLine` / `minLines` /
  `maxLines`. IME actions use `onKeyboardAction` with
  `androidx.compose.foundation.text.input.KeyboardActionHandler`, never `KeyboardActions`. When a
  screen still holds its value as a `String`, sync it through the shared
  `rememberSyncedTextFieldState(value, onValueChange)`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/SyncedTextFieldState.kt) instead of
  hand-rolling `snapshotFlow` / `setTextAndPlaceCursorAtEnd`; it waits before writing an external
  value back, so an asynchronously persisted settings value cannot overwrite what is being typed.
  Read-only display fields that need selection use `BasicTextField(state = …, readOnly = true)`.
- **Secret fields**: password / API key / private key inputs go through the shared `SecretTextField`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/SecretTextField.kt), which provides the
  reveal toggle so call sites stay uniform. Its single-line form is `OutlinedSecureTextField` with
  `TextObfuscationMode`; secure text fields are single-line only, so inputs that must wrap
  (provider API keys, PEM private keys, MCP header values) pass `singleLine = false` and are masked
  by `ObscureTextOutputTransformation`. Never mask with a hand-written `VisualTransformation` and
  never render a secret as plain text.
- **File sizes**: whenever a file/content size is displayed (UI text, dialogs, logs, tool output),
  use binary units (`B`, `KiB`, `MiB`, `GiB`, `TiB`) — never decimal `KB` / `MB` / `GB`. Dynamic
  sizes go through the shared `Long.fileSizeToString()`
  (app/src/main/java/me/rerere/rikkahub/utils/StringUtils.kt), which already divides by 1024 and
  picks the precision; fixed limits/constants render as a whole binary number (e.g. `48KiB`,
  `20 MiB`) instead of a decimal `KB` / `MB` string. Do not hand-format a size with a decimal
  divisor.
- **Feedback**: `LocalToaster` errors open a scrollable, selectable, copyable dialog; success,
  warning and short messages use the Android system Toast. Do not add the old custom colored in-app
  banner.
- **Delete dialogs**: every delete confirmation goes through the shared `DeleteConfirmDialog`
  (app/src/main/java/me/rerere/rikkahub/ui/components/ui/DeleteConfirmDialog.kt) — do not rebuild the
  title or message at the call site. The title is always `delete_dialog_title` (“Delete {type}” /
  「删除{类型}」), the buttons are always `common_cancel` / `common_delete`, and the body is one of
  `delete_dialog_message_named` / `delete_dialog_message_unnamed` / `delete_dialog_message_batch`.
  Pass a localized `delete_type_*` string as the type plus an optional `name` (`count` + `pluralType`
  for batch); any extra paragraph goes through the `extra` slot. Simplified and Traditional Chinese quotes
  use 「」, with 『』 for nested quotes; `media_creation_*` delete dialogs keep their own copy.
- All scrollable pages (including the chat message list) use the platform stretch overscroll effect.

## Chat Attachments (Content-Addressed Storage, CAS)

Chat attachments are stored content-addressed. **Any code that creates, reads, moves, lists, deletes,
counts, or backs up attachment files must go through the CAS layer** — never treat `filesDir/upload`
as an ordinary folder, and never invent a uuid/filename-keyed path for an attachment.

- **Entities are content-addressed.** Bytes live at `filesDir/upload/<sha256>` (lowercase 64-hex),
  identical content is stored once, and the on-disk name is always the content hash. The only place a
  `uuid.ext` name still exists is the legacy RikkaHub-compatible ZIP export.
- **Registration and references.** One Room row per sha256 (`ManagedFileCasEntity`, table
  `managed_files_cas`) holds MIME/size and a `usages` JSON list of `FileUsage`
  (`message` / `assistant_avatar` / `assistant_background` / `user_avatar` / `none`). Content is
  referenced when any non-`none` usage exists; a lone `none` records on-disk time and the last display
  name.
- **Stored vs runtime form.** In-memory `UIMessage`/`Settings` always hold absolute `file://` urls; the
  database and DataStore only store paths relative to `filesDir` (`upload/<sha256>`). The conversion is
  `data/files/LocalFileUrls` (`withStoredLocalUrls` / `withRuntimeLocalUrls`), applied at
  `ConversationRepository`’s read/write boundary. Never persist a package-qualified absolute path, and
  never parse a sha out of a url by hand — use `attachmentShaFromUrl` / `tempAttachmentNameFromUrl`.
- **Drafts are not CAS.** Composer/queue attachments live under `cacheDir/upload_tmp`
  (`FileFolders.UPLOAD_TEMP`) with display name/MIME/sha only in an in-process map; they are neither
  registered nor content-addressed. Before a conversation is persisted, call
  `FilesManager.commitConversationFiles`: it streams each temp file to its `upload/<sha256>` entity
  (reusing an existing one) and returns `ConversationCommitResult` — replace the in-memory conversation
  with its `conversation` and pass its `infos` to `updateAttachmentIndex`.
  `stripUncommittedTemporaryAttachments` is the guard: if a temp url would still be written, it drops
  the attachment and logs a warning — never silently repair or store a temp path.
- **Content-dedup on add.** New composer attachments go through `dedupeTempAttachments`, and
  `commitTempAttachment` reuses an already-committed entity for the same content.
- **Deletion is reference-counted.** Delete through `FilesManager.deleteChatFiles` (optionally with a
  `removedUsage`) or `deleteUploadEntity`; after removing a usage the remaining usages are re-checked
  and the entity + row are only deleted when nothing else references the content. Never delete
  `upload/<sha256>` directly. Deleting a conversation/assistant must first drop its usages
  (`removeConversationFromAttachmentIndex` / `updateSettingsAttachmentUsages`).
- **Every attachment-bearing field counts.** `UIMessagePart.Image/Video/Audio/Document`, nested
  tool-result parts, and assistant avatar/background + user avatar. When adding a new attachment field
  or part type, extend `collectAttachmentRefs` / `mapLocalUrl` / `applyCommittedTempUrls`,
  `Settings.attachmentUrls()` and the settings-usages rebuild together.
- **Byte-level work goes through `AttachmentCas`.** Use `writeTemporary` / `commitTemporary` (hash
  computed while writing), `sha256`, `isSha256Name`, and `isTemporary` / `deleteStaleTemporaryFiles`
  for `upload-*.tmp` residue. Any listing, sizing, counting, startup sync
  (`FilesManager.syncManagedFiles`) or backup must skip `AttachmentCas.isTemporary` files so a
  half-written temp file never leaks into the UI, stats or an archive.
- **Backup/restore is CAS-aware.** Archives declare a schema version. Current `.tar` backups are always
  CAS (`>= CAS_SCHEMA_VERSION`); a pre-CAS (100) `.tar` is rejected. Only legacy RikkaHub-compatible
  `.zip` archives at or above `MIN_SUPPORTED_SCHEMA_VERSION` (30 / 31 / 32, the upstream schema versions)
  are migrated (`ManagedFilesArchive.normalizeUploadDir` renames `upload` to sha256 and
  `convertLegacyDatabase` converts the old `managed_files` table); older archives are rejected. Never
  re-normalize an archive that is already CAS, and never copy upstream files over our CAS layout.
- **`FilesManager` is the single entry point** (`data/files/FilesManager.kt`). UI/service/repository
  code must use its APIs rather than opening `upload` files directly, so registration, usages and
  cleanup stay consistent.

## Build, Test, and Development Commands

```bash
gradle assembleDebug          # Build Debug APK
gradle test                   # Run all JVM tests
gradle lint                   # Run Android Lint
gradle spotlessApply          # Format all Kotlin files with ktlint (-PspotlessRatchet=<ref> limits to files changed since that ref)
gradle spotlessCheck          # Check formatting without modifying files
git apply ./app/baselineprofile/mock-provider.patch && gradle :app:generateReleaseBaselineProfile && git apply-reverse ./app/baselineprofile/mock-provider.patch # Generate Profile
```

Build configuration is unified across the project: JDK 25 for the project, the Gradle daemon,
toolchain declarations and CI; `compileSdk` 37.2 (Android SDK Platform 37) and `targetSdk` 37,
`minSdk` 28; Java and Kotlin `jvmTarget` 25; Build-Tools pinned to 37.0.0. Library modules get this
from the `rikkahub.android.library` / `rikkahub.android.library.compose` convention plugins in the
`build-logic` included build; app-level keep rules live in `app/src/main/keepRules/rikkahub.keep`.
Do not raise `minSdk` or change the Java/Kotlin target per module.

## Database Schema and Backup Compatibility

The fork’s `AppDatabase` version and upstream RikkaHub’s schema version are independent: the fork is
currently at `105`, upstream is at `35`. Both must be kept in sync when a new schema lands.

When adding a new schema version (fork target `N`, matching upstream version `U`):

1. Bump `AppDatabase.version` to `N` and let Room export the new schema JSON.
   The schema JSON’s `identityHash` is computed by Room when the project is compiled; do not try to
   derive it by hand. Copy the previous version’s JSON, adjust the version/createSql/fields, and leave
   the hash for the compile to regenerate.
2. Add `Migration(previousForkVersion, N)` for the fork’s own databases (for example `104 -> 105`).
3. Add `Migration(previousUpstreamVersion, U)` for upstream archives (for example `34 -> 35`).
4. Add `Migration(U, N)` bridging the upstream schema to the fork schema (for example `35 -> 105`).
   Keep it idempotent: legacy ZIP archives may already have been partially converted by
   `ManagedFilesArchive` before Room runs. Attachment URL rewrites and `upload` renames stay in
   `ManagedFilesArchive.convertLegacyDatabase`, never in a SQL-only migration.
5. Register fork migrations (`100 -> 101`, `101 -> 102`, `102 -> 103`, `103 -> 104`, `104 -> 105`, ...) unconditionally in `AppDatabaseFactory`;
   register the upstream chain (`30 -> 31`, `31 -> 32`, `32 -> 33`, `33 -> 34`, `34 -> 35`, `35 -> N`) only under `allowLegacyMigration`,
   which `BackupManager` enables only for legacy `.zip` restores, so the app itself still refuses to
   open an old upstream database in place and old TAR backups are rejected.
   A `.tar` backup must already use the fork’s CAS schema (`>= 100`); no upstream migration chain runs
   for TAR, though the fork’s own migrations (`100 -> 101 -> ...`) still apply.
6. Update `ManagedFilesArchive.LEGACY_SCHEMA_VERSION` to `U`: the compatible ZIP export must declare
   the same schema version upstream writes. Export converts `managed_files_cas` back to
   `managed_files`, writes `PRAGMA user_version = U`, and drops `room_master_table`.
7. Do not rewrite older migrations’ comments when adding a version. Comments in `AppDatabase`,
   `AppDatabaseFactory`, `ManagedFilesArchive`, `BackupManager` and existing migration files must
   describe the migration mechanism itself or their own fixed transition, never the newest schema
   endpoint. Only `docs/NyanwChanges.md` records the current version details.

Example — adding upstream `35` to the fork at `105` requires `LEGACY_SCHEMA_VERSION = 35` plus the
`34 -> 35`, `35 -> 105`, and `104 -> 105` migrations. Upstream restore chains are
`30 -> 31 -> 32 -> 33 -> 34 -> 35 -> 105` (or `31 -> 32 -> 33 -> 34 -> 35 -> 105` /
`32 -> 33 -> 34 -> 35 -> 105` / `33 -> 34 -> 35 -> 105` / `34 -> 35 -> 105` / `35 -> 105`), while the
fork’s own databases use `100 -> 101 -> 102 -> 103 -> 104 -> 105`.

## Agent Change Workflow

- After any code, resource, or configuration change, read `docs/NyanwChanges.md` **FULLY** (never just
  grep it) and record the change in the appropriate place in the document — do not keep appending to
  the end. The user also edits this file at any time: if an entry you expect there is reworded,
  reverted or missing, the user did it on purpose — never re-apply it or add it back.
- After making changes, scan the repository for unwanted code or locale strings and delete them if
  found. `python3 tools/scan_deadcode.py` is the static scanner for this: it reports unreferenced Kotlin
  declarations and whole files, unused imports, unreferenced `strings.xml` keys (all locales are
  checked against `values/`), orphan `res/` files and values entries, dead enum entries, and
  `web-ui` modules that no other module imports. It prints one section per check, exits `1` when it
  finds anything and `0` when clean, and `--only <check,...>` limits the run (valid names:
  `declarations`, `files`, `imports`, `strings`, `res`, `enums`, `web`). Review every finding before
  deleting it: the script already filters IDE `@Preview`s, `@SerialName`/`@Serializable` DTO members,
  Room `@TypeConverter`/`@Entity` members and iterated enums, but a public library API or an entry
  point may still be intentionally unused. Re-run the script after the cleanup until only
  intentional items remain.
- The agent must NOT run Gradle, Android Studio, `pnpm`, or any other build, test, or Lint commands on its own. After
  completing changes and static checks, leave compilation and runtime verification to the user.
- Do NOT commit anything until the user has manually compiled and verified the changes; never commit
  before user confirmation.
- Never run `git add` / `git stage` (including `git add -A`) unless the user has explicitly approved it.
  Leave changes in the working tree for the user to stage.

## Upstream Sync Policy (IMPORTANT)
This repo is a **hard fork** (~30k lines diverged). We record upstream
merges in git history, but NEVER let git auto-merge file contents.

### Absolute rules
- The ONLY allowed merge command is:
  `git merge -s ours upstream/master --no-commit --no-ff`
  (`-s ours` keeps our tree untouched; it only records ancestry.)
- NEVER use default `git merge`, `git rebase`, `git cherry-pick`, `git pull`.
- NEVER resolve conflict markers (`<<<<<<<`). With `-s ours` they cannot appear; if you see any,
  abort immediately and stop.
- NEVER copy upstream files wholesale over ours *without checking it*.
- **NEVER run `git commit` yourself — under any circumstances, including for an upstream sync,
  a cleanup, or after a “done” instruction.** Leaving the ported changes staged (or the merge in
  progress) and handing over is the agent’s final step of a sync; the user reviews, builds and
  commits. If the user seems to want the commit done, ask instead of running it.
- The same ban covers anything that creates a commit behind the user’s back: `git commit`,
  `git merge` *without* `--no-commit`, `git merge --continue`, `git cherry-pick` (applies and
  commits), `git revert`, `git rebase --continue`, and `git stash pop` variants that auto-commit.
  `git stash` / `git reset` / `git checkout` that only move changes around without committing are
  fine, but undo them so the ported work stays in the working tree.

### Workflow: one sync = one merge commit
1. List unported commits: `git log --oneline HEAD..upstream/master`
2. Start the merge (this changes NO files — verify `git diff HEAD` is empty):
   `git merge -s ours upstream/master --no-commit --no-ff`
3. Now port EACH upstream commit’s changes, oldest first:
   a. `git show <hash>` — read the diff AND the commit message. Understand the *intent*, not just
      the text.
   b. Hand-edit OUR files to re-implement the change. Our code may be renamed, moved, or rewritten —
      locate by behavior, not by path. Adapt the change to our architecture.
   c. “The fork already does this” is NEVER a reason to skip a commit. When an upstream commit
      covers functionality the fork already implemented on its own, still port it: rewrite the
      fork’s implementation so it matches upstream’s design, and do not list the commit as skipped
      in the merge message. That replaces fork-specific behavior the user may rely on, so it must
      be reported as needing re-testing (see step 4).
   d. If you are unsure how to adapt the change — e.g. the relevant code has diverged too much, or
      the upstream change conflicts with a deliberate design choice in this fork — STOP and ask the
      user. Do not guess. Only a change the user agrees cannot be ported may end up as “skipped”.
4. STOP. Do not commit. Leave every ported change in the working tree (staged is fine) and, if the
   merge is still pending, leave it pending (`git merge -s ours ... --no-commit` keeps
   `.git/MERGE_HEAD`, so the user’s commit lands as the merge commit). Before asking the user to
   verify, tell them (1) what user-visible UI changes the sync introduces and (2) what needs to be
   tested after compiling — including every already-existing fork feature whose implementation was
   replaced by upstream’s, which the user must re-verify. Also report what was ported, what was
   skipped, and the exact message the user should commit with — the whole sync is ONE commit:

   merge(upstream): sync to <newest-hash> (skipped: <hash> <subject>, <hash> <subject>)(if any)

   The user runs the commit after building and verifying. Only then is
   `git log HEAD..upstream/master` empty again; if the user asks why the range is still listed,
   explain that the commit (and therefore the recorded ancestry) is theirs to make.

### Do not commit partway through
The entire sync lands as ONE merge commit, and that commit is always made by the user. Never split
the port into agent-made commits to “save progress”. If the range is too large to port safely in
one session, STOP and ask the user before starting.

### NyanwChanges.md
- Only record things that actually differ from upstream in the appropriate place in the document;
  never re-apply entries the user reworded, reverted or removed.
- Do NOT open a separate “sync upstream” section in `docs/NyanwChanges.md`; ported upstream changes
  are recorded only in the merge commit message.

## Module Structure

- **app**: Main application module with UI, ViewModels, and core logic
- **ai**: AI SDK abstraction layer for different providers (OpenAI, Google, Anthropic)
- **common**: Common utilities and extensions
- **document**: Document parsing module for handling PDF, DOCX, PPTX, and EPUB files
- **material3**: Material color utility extensions used by the app UI
- **ui**: Reusable Compose UI components that do not depend on app logic. Markdown parsing/rendering and
  syntax highlighting come from the external [BetterText](https://github.com/re-ovo/bettertext) library
  (`bettertext-markdown` / `bettertext-highlight` / `bettertext-latex`), not from this repository.
- **search**: Search functionality SDK for multiple providers (Exa, Tavily, Zhipu, Bing, Brave, SearXNG, and others)
- **speech**: Speech module for TTS and ASR implementations
- **web**: Embedded web server module that provides Ktor server startup function and hosts static frontend build files (
  built from web-ui/ React project)
- **workspace**: Per-workspace file system and shell execution environment exposed to the AI as tools. A `WorkspaceBackend`
  abstracts local PRoot Rootfs (`LocalWorkspaceBackend`) and remote SSH hosts (`SshWorkspaceBackend`); `WorkspaceEntity.type`
  declares capabilities (rootfs/terminal/localFiles/fileWriteTools).
- **terminal**: Terminal emulator core taken from termux-app’s `terminal-emulator` (package `com.termux.terminal`, kept
  binary compatible with the `terminal-view` aar). `TerminalSession` runs over a `TerminalTransport`: local PRoot
  terminals use `LocalPtyTransport`, SSH workspaces use the app’s `SshTerminalTransport`. Origin and local changes are
  listed in terminal/README.md.
- **mediagen**: Media (image/video) generation SDK with a provider abstraction and built-in providers.
- **oauth**: OAuth 2.0 authorization helpers (loopback callback server, callback foreground service) used by providers.
- **build-logic**: Included Gradle build that supplies the shared `rikkahub.android.library` and
  `rikkahub.android.library.compose` convention plugins to the library modules.
- **app:baselineprofile**: Baseline profile generator for the app.

## Concepts

- **Assistant**: An assistant configuration with system prompts, model parameters, and conversation isolation. Each
  assistant maintains its own settings including temperature, context size, custom headers, tools, memory options, regex
  transformations, and prompt injections (mode/lorebook). Assistants provide isolated chat environments with specific
  behaviors and capabilities. (app/src/main/java/me/rerere/rikkahub/data/model/Assistant.kt)

- **Conversation**: A persistent conversation thread between the user and an assistant. Each conversation maintains a
  list of MessageNodes in a tree structure to support message branching, along with metadata like title, creation time,
  update time, pin status, chat suggestions, optional conversation-level system prompt, and prompt injection bindings.
  Once a conversation is persisted it also holds a `ConversationConfig` snapshot (chat model, reasoning level, search,
  MCP servers, workspace, skills) taken from the assistant; from then on chat-page changes to those settings stay on
  the conversation, and code should read them through `Settings.getAssistantOf(conversation)` /
  `Settings.getChatModelOf(conversation)` instead of the assistant directly. A fork-only `followAssistant` flag on that
  snapshot makes a conversation follow the live assistant settings instead; the assistant’s fork-only
  `conversationSettingsMode` can force all conversations to follow the assistant (`OFF`), force all to stay
  independent (`ON`), or defer to each conversation’s `followAssistant` flag (`PER_CONVERSATION`). (
  app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt,
  app/src/main/java/me/rerere/rikkahub/data/model/ConversationConfig.kt)

- **UIMessage**: A platform-agnostic message abstraction that encapsulates chat messages with different types of content
  parts (text, images, documents, reasoning, tool calls/results, etc.). Each message has a role (USER, ASSISTANT,
  SYSTEM, TOOL), creation timestamp, model ID, token usage information, and optional annotations. UIMessages support
  streaming updates through chunk merging. (ai/src/main/java/me/rerere/ai/ui/Message.kt)

- **MessageNode**: A container holding one or more UIMessages to implement message branching functionality. Each node
  maintains a list of alternative messages and tracks which message is currently selected (selectIndex). This enables
  users to regenerate responses and switch between different conversation branches, creating a tree-like conversation
  structure. (app/src/main/java/me/rerere/rikkahub/data/model/Conversation.kt)

- **Message Transformer**: A pipeline mechanism for transforming messages before sending to AI providers (
  InputMessageTransformer) or after receiving responses (OutputMessageTransformer). Transformers can modify message
  content, add metadata, apply templates, handle special tags, convert formats, and perform OCR. Common transformers
  include:
  - TemplateTransformer: Apply Pebble templates to user messages with variables like time/date
  - ThinkTagTransformer: Extract `<think>` tags and convert to reasoning parts
  - RegexOutputTransformer: Apply regex replacements to assistant responses
  - DocumentAsPromptTransformer: Convert document attachments to text prompts
  - Base64ImageToLocalFileTransformer: Convert base64 images to local file references
  - OcrTransformer: Perform OCR on images to extract text

  Output transformers support `visualTransform()` for UI display during streaming and `onGenerationFinish()` for final
  processing after generation completes.
  (app/src/main/java/me/rerere/rikkahub/data/ai/transformers/Transformer.kt)

## Internationalization

- String resources are usually located in `app/src/main/res/values*/strings.xml`; feature modules such as `search`
  may also maintain their own `values*/strings.xml`
- Use `stringResource(R.string.key_name)` in Compose
- Page-specific strings should use page prefix (e.g., `setting_page_`)
- Repeated action labels are merged into generic resources (`common_cancel`, `common_confirm_action`,
  `common_save`, `common_delete`, `common_close`, `common_ok`, `common_yes`, `common_no`, ...). Do not add
  page-specific duplicates. `common_ok` only acknowledges known information, while
  `common_confirm_action` confirms performing an action.
- Keep every `values-*/strings.xml` aligned to the English `values/strings.xml`: identical keys and the same
  key order/line structure. `values/strings.xml` is grouped into functional sections, each introduced by an
  English XML comment (e.g. `<!-- App -->`, `<!-- Chat page -->`, `<!-- Assistant settings -->`); keys inside a
  section are alphabetical, and a key must sit at the same position in every locale.
- `tools/strings_grouping.py` owns that layout and is the source of truth for it. After editing strings run
  `python3 tools/strings_grouping.py check`; run `python3 tools/strings_grouping.py reorder` to re-sort and
  re-align every locale. New keys must never be appended to the end of the file.
- To add a key, add the English entry and every hand-translated locale entry, then run `reorder`: the script
  places it in the section matching its feature/page and mirrors that position across all locales. If the key
  belongs to a whole new feature/page that fits no section, add a new `("Section", [patterns])` entry to
  `GROUPS` in the script at the logically correct position, then run `reorder` (do not hand-edit section
  comments).
- Always keep `tools/strings_grouping.py` in sync with the resources in the same change: adding, renaming,
  splitting or removing a section, or adding a key that no pattern matches, requires editing `GROUPS`
  accordingly. Run `check` to confirm, and never leave the script stale relative to `strings.xml`.
- Current sections, in order: App; Common actions; Media and attachments; Avatars, emoji and tags; Export and
  formatting utilities; Thinking; Home page; Chat page; Chat history and favorites; Message search; Chat input and
  attachments; Chat message; Chat message tools; Chat charts; Chat queue; Voice mode; Chat history compression;
  Translation; Pickers; Assistant memory; Assistant settings; Prompt extensions; Skills; Workspace; Media
  creation; Image generation; Settings home; Quick start; Display settings; Theme settings; Model settings;
  Provider settings; MCP settings; Search settings; TTS settings; ASR settings; File settings; Media settings;
  Notification settings; Notifications; Backup; Request and permission logs; Permissions; Web view; Web server;
  Statistics; Debug; Errors; Delete dialogs.
- In Simplified and Traditional Chinese, separate adjacent CJK and Latin text with a space; do not add spaces
  around 「」『』 quotes and their contents.
- Use typographic quotation marks in prose, localized strings and source comments: English uses “…” and
  possessive/contraction apostrophes use ’; Simplified and Traditional Chinese use 「…」, with 『…』 for
  nested quotes. Straight `'` / `"` are reserved for code, resource keys, placeholders and literal examples.
  The same quote and apostrophe conventions apply to source comments, including KDoc and commented-out code
  descriptions.
- In Simplified and Traditional Chinese, always write 「其它」, never 「其他」 — this covers localized strings,
  source comments, docs and issue templates; do not reintroduce `其他` anywhere.
- If the user does not explicitly request localization, prioritize implementing functionality without considering
  localization. (e.g `Text("Hello world")`)
- Existing locales: `values-ar`, `values-de`, `values-ja`, `values-ko-rKR`, `values-ru`, `values-zh`,
  `values-zh-rTW`, for `app` as well as `oauth`, `search` and `ui`.

### Adding a New Language

A new locale is a hand-translated, key-for-key change. Never copy an upstream/other fork locale file over
ours and never machine-translate a whole file: our key set and many English texts differ from upstream, so a
copied file is missing our fork-only keys and mistranslates keys whose English we rewrote.

1. For every module that ships translations (`app`, `search`, `oauth`, `ui` — check each
   `*/src/main/res/values/strings.xml`), create `values-<code>/strings.xml` with exactly our key set.
2. Hand-translate every key. An upstream (or other fork) locale file may be used as a first draft for keys
   that exist in both, but first diff the English text of that same key: when our English string differs
   (wording, placeholders, branding such as `NyanChat`, removed or added features) rewrite the translation
   from our English text instead of keeping theirs. Every fork-only key must be translated from scratch.
3. Register the locale everywhere it is listed:
   - `app/build.gradle.kts`: add the code to `androidResources.localeFilters`. Because
     `generateLocaleConfig = true`, this both packages the resources and feeds the generated
     `locale-config`; a locale missing here is never shipped even though the files exist.
   - `tools/strings_grouping.py`: add `values-<code>` to `LOCALES`, then run
     `python3 tools/strings_grouping.py reorder` (mirrors the sections/key order onto the new file) and
     `check`.
   - `AppLanguage` (`app/src/main/java/me/rerere/rikkahub/ui/pages/setting/SettingPreferencesUIPage.kt`):
     append an entry with the locale tag and the language’s own endonym, e.g.
     `GERMAN("de", label = "🇩🇪 Deutsch")`, so the in-app language picker offers it.
4. Keep placeholders, escapes (`\'`, `\"`, `\n`, `\u0020`), markup and formatting identical to the English
   source, and follow that language’s typography and terminology (Chinese spacing/quote rules above; for
   German the glossary in “German (`values-de`) Terminology” below). Keep `SKILL.md`, file names, URLs and
   brand/product names (`NyanChat`, `RikkaHub`, provider names) untranslated.
5. Verify: identical key sets per module, no unescaped `'`/`"`, matching printf placeholders, XML parses, and
   `grep` the repository for other locale lists (`localeFilters`, `LOCALES`) so the new language is
   selectable, packaged and layout-checked.

### German (`values-de`) Terminology

German strings must follow this glossary in `app`, `search`, `oauth` and `ui`; it keeps wording stable across
the whole UI and comes from the upstream German commit.

| English | German |
| --- | --- |
| you (the user) | `du` — informal, never `Sie`; use the matching verb form (`Klicke`, `Wähle`, `Lege`, `Lass`) |
| prompt | `Prompt` (plural `Prompts`), never `Eingabeaufforderung` |
| system prompt | `Systemprompt` |
| context | `Kontext` |
| model | `Modell` |
| provider | `Anbieter` |
| assistant | `Assistent` |
| agent | `Agent` |
| tool | `Tool` |
| reasoning | `Reasoning` |
| thinking | `Denken` |
| workspace | `Arbeitsbereich` |
| skill | `Skill` (plural `Skills`) |
| memory | `Erinnerung` (plural `Erinnerungen`), never `Speicher` |
| dreaming | `Träumen` (name of the background memory-consolidation feature) |
| lorebook | `Lorebook` |
| settings | `Einstellungen` |

- Related fixed wording: chat = `Chat`, conversation = `Unterhaltung`, message = `Nachricht`, folder =
  `Ordner`, extension = `Erweiterung`, mode injection = `Modus-Injektion`, quick message =
  `Schnellnachricht`; `TTS`/`ASR`/`API`/`MCP`/`SSH`/`Rootfs` stay as acronyms/technical terms.
- Tool descriptions start with `Lass die KI …` (mirrors the English “Let AI …” of the tool rows).
- Typography: quotes `„…“`, decimal comma (`0,5–2,0`), binary size units (`MiB`) as everywhere else. Do not
  translate file names, URLs, `SKILL.md` or brand/product names.
- New German keys follow this glossary first; when a neighbouring German string contradicts it, keep the
  neighbour’s wording only if the glossary has no entry for that term.

### Manual Localization Workflow

- Confirm the target module (e.g. `app`), then add or update the English source entry in `values/strings.xml`
  plus the hand-translated entry in every `values-*/strings.xml` (for `app`, run
  `python3 tools/strings_grouping.py reorder` afterwards to place and align them).
- Hand-translate the entry into every existing `values-*/strings.xml` in the module; do not rely on
  fallback English.
- Preserve placeholders, escapes, markup, and formatting exactly across locales.
- Verify every locale has the same key and the XML remains well-formed.
