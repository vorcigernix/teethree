# Teethree

A native Android version of [T3 Code](https://github.com/pingdotgg/t3code), rebuilt in
Kotlin and Jetpack Compose around a voice-first interface.

T3 Code is Theo Browne's minimal GUI for coding agents, built by Theo and the T3 Tools
team. Everything that makes it work, from the agent orchestration to the environments you
connect to, comes from their project. Teethree only replaces the phone app: it connects to
the same T3 Code environment on your desktop or server, so you can follow your coding
agents, answer them, and start new tasks from your phone, mostly by talking to it.

<p align="center">
  <img src="docs/screenshots/chats.png" width="200" alt="Chats: a request you can approve from the list in rose resin, a running agent on a quieter dark card, the rest done, and the composer sheet">
  <img src="docs/screenshots/conversation-working.png" width="200" alt="A conversation while the agent works: the files it changed, and the composer sheet leading with the live step and Stop">
  <img src="docs/screenshots/subagents.png" width="200" alt="A conversation running subagents: the composer sheet lists each one with what it is doing and how long it has run">
  <img src="docs/screenshots/approval-dark.png" width="200" alt="An approval request: a rose resin sheet with Deny, Approve and a mic to answer by voice">
</p>

<p align="center">
  <img src="docs/screenshots/listening.png" width="185" alt="Listening: the transcript and waveform on a violet resin sheet, with the rest of the screen dimmed">
  <img src="docs/screenshots/keyboard-dark.png" width="185" alt="Keyboard composer in dark mode">
  <img src="docs/screenshots/inbox.png" width="185" alt="Inbox: only the chats waiting on you">
  <img src="docs/screenshots/settings.png" width="185" alt="Settings: the active connection, with each row's value beside it, such as how much of each subscription is left">
</p>

These screenshots show the app with demo data. The interface is a quiet near-black, and colour marks what is happening. A request waiting on you is rose resin, a running agent or a listening mic is violet, and the composer sheet you talk to is a deep, still violet. Resin is a fine lattice of dots over a dark middle. While something is going on, light gathers at its edges, a slow sweep runs through the dots and a bright arc circles the rim, surging ahead each time the agent moves on to a new step. A short, soft halo spills onto the screen behind (a runtime shader on Android 13 and later). All of it dims and goes still once the action ends.

## What it does

- **Conversations.** Browse chats grouped by what needs you, what's running and what's
  done. Read agent replies with Markdown and math, reply to or steer a running agent, and
  pick the model for your next message. Each turn shows its plan and the files
  it changed, with the diff a tap away.
- **Subagents.** A task that has handed work to subagents stays running until they finish.
  The conversation lists who is working on what and for how long, and a tap opens a
  subagent's own conversation. When one of them stops to ask you something, its task moves
  to what needs you and points at the one to answer.
- **Approvals and questions.** Answer an agent's questions and approve or decline its
  actions in the chat, or straight from the chat list.
- **Voice first.** Tap to talk, hold for push-to-talk, or go hands-free and have replies
  read aloud. On Android 14 and newer it uses Google's speech service, the engine behind
  Gboard's voice typing.
- **Works while connecting.** The app opens on the screen you left, from a saved copy, and
  reconnects in the background. Messages, approvals and answers you give meanwhile are
  sent once connected. A quiet status line under the title shows the connection; help
  appears only if the desktop can't be reached for 30 seconds.
- **New tasks.** Say what the agent should do or start from a starter, pick the project,
  access mode, worktree and model, and start it with text, voice, files or shared content
  from other apps.
- **Tools.** A terminal (Ghostty), browser and device previews, pull request review, and
  project settings.
- **Awareness.** Push notifications when an agent needs you, and a home-screen widget for
  subscription usage.
- **Adaptive layouts.** Phone, tablet and foldable layouts, including a tabletop voice
  console on a half-folded phone.
- **Several environments.** Pair with multiple T3 Code environments, directly over the
  local network or through T3 Connect, and move a conversation from one machine to another.

## Supervising agents

Open **Inbox** in Chats to see requests across environments. **Review in order** opens
the first chat and advances once that chat no longer needs you: answered, snoozed or
settled. **Skip** leaves the request unanswered. **End review** keeps the current chat open. **Catch up** groups waiting and
running chats with runs that finished after you last viewed their conversations. The
completion group requires both timestamps from the desktop.

Swipe a finished chat to settle it, or use the chat list menu to settle completed,
unpinned chats in the active environment. Search covers both Current and Settled.
Use **Bookmark chat** in the conversation menu to keep a local shortcut. Long-press
the launcher icon for **Inbox** and **New task**. New task offers starters for reviewing
changes, investigating a failure and planning a feature.

In Chats or a conversation, try saying “Open inbox”, “Catch me up”, “Next request”,
“Start a new task” or “Switch to the backend project”. Use a unique project label.
Inside a conversation, “Read the latest response” starts playback. Use **Edit text**
during capture to dictate a command as ordinary text.

For approvals, say “allow once” or “no” when offered. Session and persistent permissions
require an on-screen confirmation. The phone saves queued replies with their original
environment and conversation. On reconnect it checks the live request before sending.
Changed or expired requests are skipped. You can cancel a waiting reply or retry a
failed delivery in the conversation. Tap a queued message to edit it with its attachments
and context intact. Send or clear any current draft first.

**Compact chat list and voice dock** in appearance settings reduces spacing. The dock
also shrinks while browsing or reviewing a request. In pull request changes, use the
per-file addition and deletion counts and collapse files as you finish reviewing them.

## On foldables

<p align="center">
  <img src="docs/screenshots/foldable-tabletop.png" width="400" alt="Tabletop voice console on a half-folded phone">
  <img src="docs/screenshots/foldable-unfolded.png" width="400" alt="Chat list and conversation side by side on an unfolded phone">
</p>

The foldable screenshots above show the app with demo content, laid out at the size of a
foldable's inner screen.

## Releases

[CHANGELOG.md](CHANGELOG.md) lists what changed in each version.

## Requirements

- Android 12 (API 31) or newer. Android 17 asks for local-network access when you connect
  to an environment on your local network.
- A running T3 Code environment to pair with, using that environment's pairing link.

## Build

You need JDK 25, Android SDK 37, NDK `28.2.13676358` and CMake `3.22.1`. Android Studio's
SDK Manager provides the SDK, NDK and CMake. Gradle's daemon toolchain criteria and the
Foojay resolver download JDK 25 if it isn't installed. Gradle itself still needs a JDK to
start: set `JAVA_HOME` (Android Studio's bundled JDK works) and `ANDROID_HOME`, or set the
SDK path in `local.properties`. You can also open this directory in Android Studio.

```sh
./gradlew :app:assembleDebug                      # build the debug APK
./gradlew :app:installDebug                       # build and install on a connected device
./gradlew :app:testDebugUnitTest :app:lintDebug   # unit tests and lint
./gradlew :app:connectedDebugAndroidTest          # Compose UI tests on a device
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
`:app:assembleRelease` builds an optimized APK signed with the debug key, so it installs
over a debug build without losing data. Use a real signing key before publishing it.

Material 3 is pinned to `1.5.0-rc01`, ahead of the Compose BOM, which still resolves an
alpha of 1.5. See `gradle/libs.versions.toml`.

## Configuration

**Application ID.** The app uses T3 Code's Android development package,
`com.t3tools.t3code.dev`, so it installs alongside the published T3 Code app.

**Sign-in (T3 Connect).** Sign-in uses Clerk. Email-code sign-in works entirely inside the
app; use the email already attached to your T3 account. OAuth sign-in returns through
`clerk://com.t3tools.t3code.dev.callback`, which the selected Clerk instance must allow.
The default public key points at T3's hosted instance, and you can't change its callback
allowlist.

**Push notifications.** Set the `T3CODE_ANDROID_GOOGLE_SERVICES_FILE` environment variable
or Gradle property to a Firebase Android configuration file whose client matches
`com.t3tools.t3code.dev`, or place it at `app/google-services.json`, which git ignores.
Without it the app builds normally, but push delivery stays off. Device tokens are created
at runtime; Firebase server credentials belong to the relay deployment.

## Project layout

```
app/src/main/java/com/example/teethree/
  data/        connection, RPC client, repository and tool integrations
  ui/          Compose screens, composer, voice input and theme
  awareness/   notifications and the usage widget
third_party/
  ghostty/     terminal runtime, JNI bridge and fonts
  t3code/      upstream license for ported T3 Code sources
```

## Credits

[T3 Code](https://github.com/pingdotgg/t3code) is created by Theo Browne and T3 Tools. This
app wouldn't exist without it: the protocol, the environments, the agent workflow and much
of the ported client logic are theirs. Thank you, Theo and team, for building it and
releasing it under the MIT license. If you like what Teethree does, go star the original.

Teethree adds the native Android shell and its voice-first interface on top. Problems you
hit in this app are likely ours, not T3 Code's, so please report them here.

## License

Teethree is released under the [MIT License](LICENSE), the same license as T3 Code, kept
as it appears in the original repository (© T3 Tools Inc.). A copy of the upstream notice
also stays with the ported sources in `third_party/t3code/LICENSE`.

The terminal runtime and fonts have their own licenses and provenance, recorded in
`third_party/ghostty`.
