# Product specification

## Audience and scope

Foco is a self-managed Android app for reducing impulsive use. The device owner chooses the apps and rules. The initial release runs locally, requires no account, and is tested through direct installation.

## Daily budgets

Each selected app can have a daily allowance for Monday through Friday and a separate allowance for Saturday and Sunday. Budgets reset at midnight in the device's local time. Use Android's existing usage records, including usage earlier on the day a rule is configured. Count foreground time while the screen is interactive. Background audio does not consume the budget. Usage during a temporary release still contributes to the daily total.

## Focus schedules

Each schedule defines its start days, one or more daily intervals, and blocked apps. For example, a work schedule can run 09:30–12:00 and 14:00–17:30. A separate Pomodoro action starts a 25-minute focus session immediately and blocks the apps selected for that session. A schedule that crosses midnight belongs to its start day. Enforce every active rule when a selected app opens and when a rule starts applying while it is already open. Show both reasons if a focus schedule and an exhausted budget apply.

## Deliberate release

Allow one pending release request at a time. Replacing it cancels the previous request and starts a new five-minute wait. The user may leave the screen during the wait. After five minutes, the user has another five minutes to confirm. Confirmation releases only the requested app for ten minutes. Remaining rules resume after release expires. If all applicable rules end during the wait, access resumes without confirmation.

Apply the same wait and confirmation window to changes that relax an active block, including raising an exhausted budget or pausing an active schedule. Changes that affect only future blocks can take effect immediately.

## Daily dashboard

Show usage and remaining daily budget per selected app, distractions avoided today, and consecutive healthy days.

Count one avoided distraction for an interrupted attempt that ends without a release. Dismissing the blocker without requesting release counts once. A pending request counts when canceled or expired. Confirmation adds nothing to the counter. Repeated taps during one intervention are one attempt. If the underlying rule ends during the wait, count the attempt only if the user already left the blocker.

A healthy day requires staying within daily allowances, respecting focus periods, and keeping protection active. Reaching the budget and stopping, or leaving after the blocker intervenes, preserves the streak. Using a release during focus or beyond the budget breaks it. Show a clear inactive state when required permission is missing and explain how to restore it.

## Delivery milestones

1. Confirm usage accounting on a physical Android device. Cover foreground use, usage earlier today, screen-off time, and permission revocation.
2. Validate enforcement on a physical device when blocking is added. Cover reaching a budget with the app open and overnight focus.
3. Implement daily budgets and focus schedules with tests for local midnight, weekend boundaries, and overlapping rules.
4. Add deliberate release and apply the same confirmation rules to weakening an active block.
5. Add the daily dashboard and validate counters across day boundaries, abandoned requests, and temporary releases.

Weekly, monthly, and yearly charts follow the first release. Decide Play Store distribution after device validation.
