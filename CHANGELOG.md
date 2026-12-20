# Release log

What changed in each version of Teethree, newest first. APKs are on the
[releases page](https://github.com/vorcigernix/teethree/releases).

## Unreleased

### Light

- Live surfaces light up more calmly. When something starts, light blooms out from the middle
  of its card and settles on the glass rim, where a single wedge of light glides round the
  edge. Before, three lights circled each card and threw large clouds of colour across the
  screen; the halo behind a card is now shorter and softer.
- The light follows the work. It surges ahead each time the agent moves on to a new step or
  starts or finishes a reply, brightens with your voice while you talk, and rolls round a
  running chat's card as you scroll. When the action ends it fades out over about a second
  instead of switching off.

### Voice

- Tap to talk waits for you to finish. A sentence that sounds finished sends after about two
  seconds of quiet. One that trails off ("…and the", "um") waits about five, so you can find
  the next word. Before, it sent at the first breath. Hands-free listens the same way.
- Scrolling no longer makes the voice dock shrink and grow. It fades to see-through while the
  list moves and comes back once you stop.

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
- A conversation that moved to another machine says so at the top and can no longer be
  written to here.

### Conversations

- You can pick several chats at once. Long-press a chat, or choose **Select chats** in the ⋯
  menu. You can then settle, snooze or wake, pin, mark unread, archive or delete them in one
  go. Settling and archiving can be undone from the snackbar; deleting asks first. Only chats
  on the machine you're connected to can be picked.
- Thread groups, on machines that have them turned on (Settings → Threads → Thread groups).
  Chats in a group list together under its name in Earlier, in Settled and in search results,
  across projects. Tap a group's heading to fold it away; groups of settled or snoozed chats
  start folded. Add chats to a group from the selection menu or from a conversation's
  settings. The heading's menu renames a group or ungroups it.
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
  machines with **Suggest next prompt** turned on (Settings → Threads, here or on the desktop).
  Type a space (or Tab on a keyboard) or tap **Space to use** to put it in the box; in the
  voice dock, tap it. You can edit it before you send. It goes away once you send anything
  else.
- The last reply of each finished run has Copy and Share buttons, so you can send the agent's
  answer to another app.
- You can snooze a chat indefinitely, as on the desktop, and one snoozed that way reads
  "Snoozed until you wake it". Before, it showed the date 9999-12-31. Other snoozes say when
  they wake in words, such as "tomorrow 09:00", instead of a raw timestamp.

### Notifications and usage

- New setting: **Only when a thread needs you**. Approvals, questions and failures still
  notify you; finished turns stay quiet.
- When a connected machine runs short of memory or disk space, or its CPU or disk can't keep
  up, a notice at the top of the chat list says so. Tap it to see which agents use the most
  and open their chats. You can hide it until the problem clears, for an hour, or until
  tomorrow.
- A usage source that reports its own quota accounts shows them and their limits. Before, it
  said "No accounts reported".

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
