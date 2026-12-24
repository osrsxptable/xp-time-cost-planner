# XP Time & Cost Planner

A RuneLite side panel that shows how long your goals will take and what they will cost.

- **Skills:** hours and GP to 99, 200M or your own target, with one training method or the fastest or cheapest path.
- **Your own rate:** XP per hour this session, which you can plan with.
- **Slayer:** how many are left on your task, and about how long at your own pace.
- **Bosses:** kill times, kills per hour, loot, food and potions used, what is left after them, and hours to a kill-count goal.
- **Activity:** your finished Grand Exchange offers, loot, deaths, alchemy, shop trades and coins picked up, with GP in and out this session.
- **Discord (optional):** posts the events you choose to your own Discord webhook.

Breaks are left out: 10 minutes without XP or a Slayer kill, or 30 minutes without a boss kill.
A potion costs one dose. Ammunition, runes and charges are not counted. Items without a price are named, not counted.
Activity totals count coins only, after GE tax, so loot counts once you sell it. Trades with players are left out.
Loot from chests and clues needs RuneLite's Loot Tracker switched on.
Up to 400 events per account and your webhook address are kept in your RuneLite settings, which RuneLite syncs if you are signed in. Clear deletes the events.
Prices are the GE prices RuneLite already has.

Discord is off until you enter your webhook address and switch on what to post: loot, Grand Exchange, shops, alchemy, deaths, level-ups, play sessions, or items dropped and picked up.
It sends those events, at most one message a minute, and your character's name only if you switch that on. Events in the Wilderness and on PvP worlds are not sent, and XP gained there is left out.
These messages are the plugin's only network requests, and Discord sees your IP address when they are sent.

Rates and items come from the OSRS Wiki as of December 2026. More at [osrsxptable.com](https://osrsxptable.com/).

BSD 2-Clause, see `LICENSE`.
