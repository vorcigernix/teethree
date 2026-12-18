# Release log

What changed in each version of Teethree, newest first. APKs are on the
[releases page](https://github.com/vorcigernix/teethree/releases).

## Unreleased

### Voice

- Tap to talk waits for you to finish. A sentence that sounds finished sends after about two
  seconds of quiet. One that trails off ("…and the", "um") waits about five, so you can find
  the next word. Before, it sent at the first breath. Hands-free listens the same way.
- Scrolling no longer makes the voice dock shrink and grow. It fades to see-through while the
  list moves and comes back once you stop.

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
