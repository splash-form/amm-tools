# Objective

Deliver the SPLASH workbenches (the archetype workbench, AWB GUI, and the BMM workbench, BMMWB) as
a standalone installation for most users on **macOS and Windows** (Linux kept working): one
installer per platform that needs no Java, Gradle or git, and builds a controlled **workspace**
holding everything the tools need to run: the BMM models, the terminology and units repositories,
and the archetype libraries, checked out from GitHub and recorded in the tools' config on first run.

The tools will be open source.

## Decisions taken

* All content repos are readable by the users who need them, with **no tokens or authentication in
  the app**: the app only ever reads anonymously over HTTPS.
* Most users only read the content. All changes to content go through Git and GitHub, outside the
  app. The app therefore needs to **check out** and **update** content, but never to commit or push.
* Code signing (Apple Developer ID, Windows certificate): still to be investigated by the user, see
  Phase 4.
* The config files live in **the usual place for each OS** (see Config), not in the workspace.
* Builds and releases by **GitHub Actions on GitHub Enterprise** (route A below), which the
  organisation has people to build and maintain, for now; Conveyor (route B) remains a decision
  point (see Build route decision).
* Users are offered **new versions of the app** when released (see App updates).
* The GitHub URLs of the content repos: to be provided by the user.

## The workspace

```
<root>/                         default ~/SPLASH (macOS), %USERPROFILE%\SPLASH (Windows)
  splash-workspace.json         the manifest (see below)
  splash/
    splashlang-bmm/
    terminology/
    units/
    archetypes-reference/
    archetypes-adl2-tpl-demo/
  openehr/
    openehr-bmm/
    openEHR-CKM/                optional
  karolinska/
    karolinska-models/          optional (~270 MB)
```

### Manifest

`splash-workspace.json` lists the content of the workspace. Each entry has:

* `name`: the key, also used as the library name or the reference model name in the config;
* `url`: the GitHub HTTPS URL;
* `ref`: a tag, a branch or a commit;
* `dir`: the target directory, relative to `<root>` (e.g. `splash/terminology`);
* `role`: `bmm`, `terminology`, `units` or `library`;
* `required`: if false, the user chooses whether to check it out.

Each app release embeds the manifest it was tested with, so a given app version gets content it is
known to work with. Later, a newer manifest may be fetched from a known URL (not in the first cut).

### Config

(Done since: all the SPLASH tools now share one config file, `splash-wb.cfg.json`, located and
laid out by `SplashConfig` in grammar-tools' `grammarUtils`, made from `bmmwb.cfg.json` and
`awb.cfg.json` on the app's first start. The OS-specific location below is to be set there, in one
place.)

The config files (`awb.cfg.json`, `bmmwb.cfg.json`) are generated from the manifest on first run,
then kept by the tools as now (windows, outputs, settings). They live in the usual config directory
of each OS:

| OS      | Config directory                                  |
|---------|---------------------------------------------------|
| macOS   | `~/Library/Application Support/SPLASH/`           |
| Windows | `%APPDATA%\SPLASH\` (roaming)                     |
| Linux   | `$XDG_CONFIG_HOME/splash/`, default `~/.config/splash/` (as now) |

Logs and caches go in the matching places: `~/Library/Logs/SPLASH` and `~/Library/Caches/SPLASH` on
macOS, `%LOCALAPPDATA%\SPLASH` on Windows, `$XDG_STATE_HOME`/`$XDG_CACHE_HOME` on Linux. The
config records the workspace `<root>`. Existing `~/.config/splash` files on macOS or Windows are
used (or copied across) if the new location has none. Changes:

* Paths in the config may be **relative to `<root>`**, so that a workspace can be moved or copied
  (e.g. to a shared drive). Absolute paths stay valid, so existing developer configs keep working.
* The terminology and units directories are taken from the config (the `terminology`/`units`
  members `TerminologyEnv` already reads), written from the manifest's `terminology`/`units`
  entries. The hard-coded defaults (`~/Splash/splashlang/...`) are used only if the config has none.
* `BmmEnv`, `ArchetypeEnv` and `TerminologyEnv` find their config files through one lookup of the
  OS config directory (above; `--cfg`/`--bmm-cfg` still override it), and resolve relative paths
  against the workspace `<root>`, found in this order:
  1. a `--workspace <root>` argument;
  2. the `SPLASH_HOME` environment variable;
  3. the `workspace` member of the config;
  4. otherwise (no workspace, and no absolute paths configured): the setup wizard.

## First run and updates

### Setup wizard

Shown when no workspace is found:

1. choose `<root>` (default as above; the directory must be empty or an existing workspace);
2. tick the optional content (e.g. CKM mirror, Karolinska models), with their sizes;
3. check out each repo at its `ref`, with progress and the ability to cancel;
4. write the manifest copy and the config, then open the start screen.

### Checkout

* By **JGit** (Eclipse JGit, pure Java), embedded in the app, because most Windows users and many
  Mac users have no git installed. JGit does not apply `core.autocrlf` unless configured to, so the
  files keep their line endings.
* Shallow clones (depth 1) by default, to keep the download small.
* If a repo can't be cloned (e.g. a proxy blocks git over HTTPS), fall back to downloading the
  GitHub zip archive of the `ref`. That copy is not a git working tree, so later updates replace
  it as a whole.
* Users who edit content use their own git clients on the same working trees. The app does not
  get in their way.

### Workspace menu

* **Status**: each repo, its ref, its local commit, whether it has local changes, and whether the
  remote has newer commits.
* **Update**: fetch, then fast-forward only. A repo with local changes or a diverged branch is left
  as it is, and the app says why.
* **Add content...**: check out an optional repo of the manifest that isn't there yet.
* **Open in file system**.

After an update, the affected models, libraries or terminology are reloaded (the existing reload
paths).

## Packaging

* Compose Desktop `nativeDistributions` (jpackage), already declared for both apps: **DMG**
  (macOS arm64 and x64) and **MSI** (Windows x64), and **Deb** for Linux. A trimmed Java runtime is
  bundled (`modules(...)`, checked with `suggestRuntimeModules`).
* JVM options: `-XX:MaxRAMPercentage=50` (the CKM library needs several GB), plus the existing
  options.
* The **`awb` CLI** ships in the same bundle as a second launcher, for batch export, conversion and
  reporting.
* Icons: macOS `.icns` and Windows `.ico` from the SPLASH logo (Linux already has a PNG).
* Versioning: one product version for the bundle, shown in Help > About, and recorded in the
  workspace on setup and update.

### Builds

jpackage builds only for the platform it runs on, so there are two routes:

* **A. GitHub Actions matrix (chosen)**: on GitHub Enterprise, macOS arm64, macOS x64 and Windows
  x64 runners (hosted, or self-hosted if the Enterprise instance has no hosted macOS runners), and
  Linux for the Deb. Each runs the test suites, then builds, signs (and on macOS notarizes) the
  installer. A tag `vX.Y.Z` triggers a release: the workflow creates a GitHub Release with the
  installers, a `SHA256SUMS` file, the release notes and the release's workspace manifest.
* B. Hydraulic Conveyor: builds the signed Mac, Windows and Linux packages from one machine, with
  built-in auto-update. Not chosen for now; see Build route decision.

The composite builds (amm-tools including `../bmm-tools` and `../grammar-tools`) mean the workflow
checks out the three repos side by side, at matching refs (recorded in the release).

Either way, the CI test runs on macOS and Windows are needed, to catch:

* case-insensitive file systems (ids or files differing only in case);
* Windows' 260-character path limit (the Karolinska repository's deep paths), handled by
  `core.longpaths` in JGit and the long-path setting of the launcher's manifest;
* hard-coded `/` separators or Linux-only assumptions in paths;
* the default font and rendering differences of Skia on each platform.

### Build route decision

Route A (GitHub Actions + jpackage) is the current choice. Route B (GitHub Actions running
Hydraulic Conveyor) is to be decided before Phase 4. The details of Conveyor below are to be
checked against its documentation.

What Conveyor would make easier:

1. **No macOS build runners**: it builds, signs and notarizes the Mac packages (arm64 and x64) and
   the Windows packages from one Linux machine (open question 4 would no longer matter for
   building).
2. **Signing and notarization**: it signs Mac apps itself and calls Apple's notary service with an
   API key; on Windows it supports certificate files, cloud HSMs and Azure Trusted Signing. No
   keychain or `signtool` scripting on runners. The certificates still have to be obtained.
3. **App updates built in**, replacing most of Phase 5: Sparkle on macOS (background, delta
   updates), MSIX or Conveyor's update engine on Windows, apt repositories on Linux, with a setting
   to check at every launch. The in-app release check, download, checksum and installer hand-over,
   and the MSI `upgradeUuid`/version constraints, would not be needed.
4. **Compose Desktop support**: a Gradle plugin exports the app's config to Conveyor; it also makes
   a download page.
5. **Publishing to GitHub Releases** is supported.

What it does not change:

* Tests on macOS and Windows still need runners of those types (to catch case sensitivity, path
  lengths, separators), though they could run less often (nightly or before a release).
* Obtaining the signing certificates.
* Checking out the three repos side by side for the composite build.

Caveats:

1. **Licence**: free for open-source apps, probably only with a public source repo. If the source
   stays on a private GitHub Enterprise instance, a paid licence may be needed.
2. **Windows package format**: Conveyor makes MSIX (plus a small EXE installer), not MSI. Hospital
   and corporate IT departments that deploy software centrally often prefer MSI, and some restrict
   MSIX.
3. **Update feed**: wherever it is published, user machines must read it without logging in (as
   open question 3, but a hard requirement).
4. **Vendor dependency**: a small company's tool, with its config in HOCON.

Deciding questions:

* Will the source repos be public (Conveyor's free licence)?
* Does the users' IT accept MSIX, or do they need MSI for central deployment?

If both answers favour it, route B saves the macOS build runners, the signing scripts and most of
Phase 5. Phases 1-3 are the same either way.

### App updates

(Route A. With route B, Conveyor's updates replace this, except the workspace update offered after
an upgrade.)

The app checks for a newer release of itself and offers to upgrade the installation.

* **When**: at start-up, at most once a day (the time of the last check kept in the config), in the
  background, never delaying the start; and on demand from **Help > Check for updates...**. A
  setting turns the start-up check off.
* **How**: the GitHub Releases API of the app's release repo, `GET /repos/<owner>/<repo>/releases/latest`
  (on GitHub Enterprise: `https://<host>/api/v3/repos/...`), the URL in the app's build config, not
  hard-coded in the code. Drafts and pre-releases are ignored (a setting may include pre-releases
  for testers). The release's tag (`vX.Y.Z`) is compared with the app's version (semantic version).
  The system proxy settings are used (`java.net.useSystemProxies`). With no network, or any error,
  the check fails silently (on demand: it says so).
* **Offer**: if newer, a dialog with the version, the release notes, and **Upgrade now** / **Later**
  / **Skip this version** (the skipped version kept in the config; a later one is offered again).
* **Upgrade**:
  1. download the installer of this platform and architecture from the release's assets (by name:
     `splash-workbench-X.Y.Z-macos-arm64.dmg`, `...-macos-x64.dmg`, `...-windows-x64.msi`), with
     progress, to the cache directory;
  2. check its SHA-256 against `SHA256SUMS`;
  3. ask to save the user's work, then hand over to the platform's installer and quit:
     * Windows: run `msiexec /i <file>.msi` after the app exits. The MSI upgrades the installed
       version in place: this needs a fixed `upgradeUuid` in `nativeDistributions.windows` and a
       version that always increases (MSI versions are `MAJOR.MINOR.BUILD`, at most
       255.255.65535);
     * macOS: open the DMG, and the user drags the app onto Applications, replacing the old one
       (later, possibly: replace the `.app` in place from a zip and restart);
     * Linux: no download; the dialog links to the release.
* **Content**: if the new release's workspace manifest has newer refs than the workspace, the first
  start of the new version offers to update the workspace (Workspace > Update, to those refs).
  Content updates between app releases stay manual (Workspace > Update).
* **Signing** matters here too: an unsigned installer downloaded by the app triggers the same
  Gatekeeper and SmartScreen warnings.

### Signing (to be investigated)

* **macOS**: an Apple Developer Program membership (USD 99/year, as an organisation: Ars Semantica)
  for a Developer ID Application certificate, and **notarization** of each build. Without it,
  Gatekeeper blocks the app (users would have to right-click > Open, or run `xattr`).
* **Windows**: a code-signing certificate. Options: Azure Trusted Signing (lowest cost, a monthly
  subscription, needs the organisation to be verified), or an OV certificate from a CA (now issued
  on a hardware token or cloud HSM). Without it, SmartScreen warns on install.
* Certificates are kept as GitHub Actions secrets (or in the Enterprise's signing service), never
  in a repo.

## Combining the two workbenches

(Decided, and taken further in Task22: one app, the SPLASH WorkBench, Splash-WB, in the repo
splash-wb, with Model, Library and Knowledge Resources windows.)

Ship **one app, the SPLASH Workbench**, with two kinds of window, and keep the code modules
separate:

* a **Model window** (today's BMMWB) and a **Library window** (today's AWB), opened from a shared
  **start screen** that lists the reference models and the libraries of the workspace;
* shared: the workspace and config, the language and Id-coding settings, the Workspace and Help
  menus, the knowledge resources (`terminologyUi`), and the loaded BMM models;
* cross-navigation, e.g. an RM class in a definition tree opening its class page in a Model
  window;
* a new app module in amm-tools (which already includes bmm-tools as a composite build), so bmm-tools
  does not depend on amm-tools; `bmmWorkbench` stays runnable on its own for BMM-only use.

Benefits: one installer, one signature, one update channel and one config. Cost: one JVM holds both
tools, and the two window states (`WorkbenchState`, `LibraryState`) need a common window manager
and start-up.

## Phases

1. **Workspace groundwork**: the workspace lookup, relative paths in the config, terminology and
   units directories from the config, and the CI test runs on macOS and Windows (fixing what they
   find).
2. **Manifest and setup**: `splash-workspace.json`, the setup wizard, JGit checkout with the zip
   fallback, and the Workspace menu.
3. **Combined app**: the SPLASH WorkBench (Splash-WB), in the new repo splash-wb: Task22
   (splash-wb `.claude/Task22.md`).
4. **Release**: the GitHub Actions release workflow, the installers, signing and notarization, the
   `awb` launcher.
5. **App updates**: the release check, the upgrade dialog, download and hand-over to the installer,
   and the workspace update offered after an upgrade.

## Open questions

1. Signing: the organisation's Apple Developer and Windows certificate accounts (user to
   investigate). Until then, unsigned builds for testers, with instructions.
2. The GitHub URLs of the content repos (user to provide), and the refs (tags) of the first
   release's manifest.
3. The repo the app is released from, and whether its releases can be read anonymously. If the
   GitHub Enterprise instance requires a login, the update check needs another public endpoint
   (e.g. a small `latest.json` on a public site) or the releases mirrored to a public repo.
4. Whether GitHub Enterprise has hosted macOS runners, or self-hosted Macs are needed.
5. Route A or B (see Build route decision): will the source repos be public, and does the users'
   IT accept MSIX?
