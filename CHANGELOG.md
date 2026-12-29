# Release log

What changed in each version of Teethree, newest first. APKs are on the
[releases page](https://github.com/vorcigernix/teethree/releases).

## 1.3 (29 December 2026)

Everything since 1.2. [Release notes with screenshots](docs/releases/1.3.md).

- Pictures in a conversation show as pictures. A screenshot or QR code the agent points at on
  its machine loads through a link the server signs, as on the desktop, and so do pictures on
  the web or written into the message. Tap one to see it full screen and zoom in. Pictures you
  attached show as thumbnails rather than their file names. Before, a picture was only its
  words, such as "[Image: QR code]". A picture that can't load says why, such as when its file
  is gone, and a tap tries again.
- Agent alerts now work without T3 Connect push. The app raises them itself from its own
  connection: approvals, questions, finished work and failures. The old rules still hold: no
  alert for the chat on screen, and with "Only when a thread needs you" on, no alert for
  finished work. Leave the app while an agent works on the machine you're connected to, and
  Teethree stays connected until the work is done, with the live agent card showing meanwhile.
  Before, alerts came only as pushes from T3's relay, which builds without its Firebase config
  never receive.
- A chat's header, its composer and the tabletop screen of a half-folded foldable name the
  model as the model switch does, such as "GPT-5.5". Before, they showed its id, such as
  "gpt-5.5". New task uses the same short name too: "Opus 4.6" rather than "Claude Opus 4.6".
- On the tabletop screen, the line over the agent's reply says "Needs your OK" while a request
  waits on you, or "Subagent needs you", as the chat header does. Before, it said "Working…".

## 1.2 (21 December 2026)

Everything since 1.1. [Release notes with screenshots](docs/releases/1.2.md).

### Light

- A new light for live surfaces, from the latest design. A card or sheet is a fine lattice
  of dots over a dark middle. Light gathers at its edges, a slow sweep runs through the dots
  and one bright arc circles the rim. A short, soft halo spills from the rim onto the screen
  behind. Before, three lights circled each card and threw large clouds of colour across the
  screen.
- Running chats in the chat list are quieter: a dark card with faint dots and no halo, so a
  request waiting on you stands out.
- The light follows the work. It surges ahead each time the agent moves on to a new step or
  starts or finishes a reply, brightens with your voice while you talk, and turns as a card
  moves when you scroll. When the action ends the surface dims and goes still over about a
  second instead of switching off.

### Redesigned screens

- Settings, Usage, Notifications & widgets, Shared drafts, Workspace tools, History & queue,
  Find in chat, New task, Status & agents, the pairing screen and the approval sheet follow
  the new design. Settings shows each value beside its row: whether T3 Connect is signed in,
  whether notifications are on, how much of each subscription is left and how many shared
  drafts are waiting.
- **New task** asks what the agent should do and puts the choices in sight: starters for
  common tasks, and pills for the project, the access mode and whether to work in a
  worktree. Above the message box, other providers' default models are one tap away. Task
  settings and templates are in the ⋯ menu.
- **Status & agents** opens as a sheet with the chat's state at the top and Settle, Snooze
  and Move host one tap away. It shows how many turns are saved and how many messages are
  queued before you open History.
- Usage lists each subscription limit with how much is left and when it resets. Refresh is
  in the top bar.
- In Workspace tools the project picker shows the branch you're on, or the repository on
  Pull requests. Folders in your home folder read as `~/…`, and Create branch opens a sheet.
- History & queue shows each checkpoint as a card with its turn, the files it changed, and
  Review diff, Fork and Restore. Times read as clock times instead of raw timestamps.
- Find in chat no longer fails with "Failed requirement." in long chats, and Git no longer
  says "No repository found" while it is still loading.

### Voice

- Tap to talk waits for you to finish. A sentence that sounds finished sends after about two
  seconds of quiet. One that trails off ("…and the", "um") waits about five, so you can find
  the next word. Before, it sent at the first breath. Hands-free listens the same way.
- Scrolling no longer makes the voice dock shrink and grow. It fades to see-through while the
  list moves and comes back once you stop.
- On the tabletop console a long reply keeps its lines close as it shrinks to fit the top
  half, so it stays larger and easier to read. Before, the smaller text kept full-size gaps
  between its lines.

### Connecting

- A machine that has to approve new devices no longer locks you out. Teethree shows the code
  to approve, with a button that copies the approval command. It keeps trying for about ten
  minutes and connects as soon as you approve. Before, pairing just failed.
- Pairing links from recent desktops renew themselves. The pairing is tied to a key kept on
  this phone and is refreshed before it runs out. It lasts as long as you keep using it; the
  desktop ends pairings that go unused for 30 days. Older desktops pair as before.
- Reconnecting costs less. After a dropped connection Teethree asks only for what changed
  since it last heard: in the chat list, in the open conversation and in the desktop's
  settings. Before, it loaded all of them again.

### Requests

- Requests that needed the desktop can be answered here: entering a secret, giving feedback,
  linking a machine and moving a conversation to another machine.
- You can move a conversation to another machine yourself, on machines linked to each other:
  **Move host** in Status & agents. It moves with its history once the current turn ends. A
  banner shows it waiting, moving or why it failed; **Keep here** or **Dismiss** calls it off.
- A conversation that moved to another machine says so in its header and can no longer be
  written to here. In place of the message box, **Fork here** copies it into a new chat on
  this machine and **Open on …** opens it where it went, when you're connected there.

### Conversations

- Pick the model before you talk. Between turns the voice dock leads with the chat's model and
  its effort, such as "GPT-5.5 · high". Tap it to pick another model of the same provider or
  another effort, or tap a chip beside it to switch in one go; the model you just left stays
  there to go back to. Your next message goes to the model you picked, and the agent keeps
  its context. While the agent works, the sheet shows only what it is doing. Other
  providers' models aren't offered, because a chat keeps the provider it started with, as on
  the desktop.
- You can pick several chats at once. Long-press a chat, or choose **Select chats** in the ⋯
  menu. You can then settle, snooze or wake, pin, mark unread, archive or delete them in one
  go. Settling and archiving can be undone from the snackbar; deleting asks first. Only chats
  on the machine you're connected to can be picked.
- Thread groups, on machines that have them turned on (Threads → Thread groups in the
  environment's settings). Chats in a group list together under its name in Earlier, in
  Settled and in search results, across projects. Tap a group's heading to fold it away;
  groups of settled or snoozed chats start folded. Add chats to a group from the selection
  menu or from a conversation's settings. The heading's menu renames a group or ungroups it.
- The attach button can take a photo. **Take photo** opens your camera app; the photo is sent
  at most 2000 px on a side and without the place it was taken, and isn't kept on the phone.
  Images you pick are shrunk to the same size when they're bigger, as the desktop does,
  because Claude turns away large images once a conversation holds many.
- Thread links copied from T3 Code (`https://app.t3.codes/threads/…`) open the chat here,
  whether you tap one or share it to Teethree. Android sends them to your browser until you
  allow it: Settings → **Open T3 Code links** takes you there. A link that carries a prompt
  puts it in the chat's draft for you to read; nothing is sent. If the draft already says
  something else, Teethree asks before replacing it. Hidden characters are taken out of the
  prompt, and you're warned when there were any.
- When the agent finishes, the empty message box can show what you'd probably ask next, on
  machines with **Suggest next prompt** turned on (under Threads in the environment's
  settings, here or on the desktop). Type a space (or Tab on a keyboard) or tap **Space to
  use** to put it in the box; in the voice dock, tap it. You can edit it before you send. It
  goes away once you send anything else.
- The last reply of each finished run has Copy and Share buttons, so you can send the agent's
  answer to another app.
- You can snooze a chat indefinitely, as on the desktop, and one snoozed that way reads
  "Snoozed until you wake it". Before, it showed the date 9999-12-31. Other snoozes say when
  they wake in words, such as "tomorrow 09:00", instead of a raw timestamp.

### Notifications and usage

- New setting: **Only when a thread needs you**. Approvals, questions and failures still
  notify you; finished turns stay quiet.
- When a connected machine runs short of memory or disk space, or its CPU or disk can't keep
  up, an amber notice at the top of the chat list says so, with how much memory the agents use
  or how much disk is left. Tap it to see which agents use the most, each with a bar for its
  share, and open their chats. You can mute it until the problem clears, for an hour, or
  until tomorrow.
- A usage source that reports its own quota accounts shows them and their limits. Before, it
  said "No accounts reported".
- Limits from every provider that reports them, such as Antigravity, show in the home-screen
  widget, Settings and Notifications, not only Codex and Claude. Providers go by the names the
  desktop gives them, and each keeps its own colour.

## 1.1 (13 December 2026)

Everything since 1.0.

### Subagents

- A task that has handed work to subagents reads as running until they finish: in the chat
  list, in the conversation's header and on the tabletop console. Before, it looked done as
  soon as the agent's own run ended.
- The composer sheet lists each subagent with what it is doing and how long it has run. Tap
  one to open its conversation; Back returns to the task.
- When a subagent or a side chat stops to ask you something, its task moves to what needs
  you and says "Subagent needs you". Its row is marked, and the conversation's header opens
  the one to answer.

### A new look

- A quiet near-black interface in which colour marks what is happening: rose for a request
  waiting on you, violet for a running agent or a listening mic.
- While something is going on, the surface flows slowly and soft light travels round its
  edge and onto the screen behind it. It all goes still when the action ends.
- A new composer sheet. It leads with the agent's live step and Stop, and the first pending
  request appears in it with Approve, Deny and a mic to answer by voice.
- A redesigned chat list and conversation, a new typeface (Figtree) and a new app icon.

### Following and reviewing work

- Each turn shows its plan and the files it changed. **Review diff** opens what that turn
  saved, including turns you stopped and turns further back in the conversation.
- Chats are split into **Current** and **Settled**. Swipe a finished chat to settle it or
  bring it back, with Undo.
- **Inbox** gathers requests across environments. **Review in order** walks through them and
  moves on once a chat no longer needs you. **Catch up** groups what is waiting, what is
  running and what finished since you last looked.
- Approve or decline a plain request straight from the chat list.
- Bookmarks, launcher shortcuts for Inbox and New task, and starter prompts for reviewing
  changes, investigating a failure and planning a feature.
- Voice commands for getting around: "Open inbox", "Catch me up", "Next request", "Start a
  new task".
- Pull request changes show per-file counts and fold away as you finish each file.

### Safer and steadier

- Voice approvals accept only explicit phrases, and a broader permission such as "always
  allow" needs a confirmation on screen.
- Replies you give while offline are saved with their conversation and checked against the
  live request before they are sent. You can retry or cancel one that is waiting.
- Editing a queued message keeps its attachments.
- Fast typing and word deletion in the composer behave as in other Android text fields.
- Snoozing follows the desktop: a chat waiting on a question can be snoozed, and it stays
  asleep until its wake time unless a newer question arrives.
- On Android 17 the app asks for local network access when you connect to an environment on
  your network.

### Good to know

- What you say or type while an agent runs is queued by default and heard when the run
  ends, so the talk button says **Talk**. To steer a running agent instead, choose **Steer
  immediately** under "While the agent is running" in settings; the button then says
  **Steer**.

## 1.0 (7 November 2026)

First release of Teethree, a native, voice-first Android version of
[T3 Code](https://github.com/pingdotgg/t3code) by Theo Browne and T3 Tools.

- Chats grouped by what needs you, what's running and what's done, with inline approvals
  and questions.
- Voice first: tap to talk, hold for push-to-talk, or hands-free with replies read aloud.
- Opens instantly on the screen you left and reconnects in the background; what you send
  meanwhile goes out once connected.
- New tasks by voice or text, a terminal, browser and device previews, and pull request
  review.
- Phone, tablet and foldable layouts, including a tabletop voice console.
