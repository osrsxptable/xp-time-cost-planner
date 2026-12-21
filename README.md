# XP Time & Cost Planner

A RuneLite side panel that plans how long each skill will take to reach 99 or 200M XP, and what it will cost
or earn along the way, using the training method you pick. A Bosses tab shows how long your boss kill-count
goals will take at your own pace.

## What it shows

- **Every skill:** your current level and XP (read from the client), the target and the XP left.
- **A method list per skill:** pick from 2 to 6 common training methods. For the chosen method the panel shows
  XP per hour, hours left, actions left, and the GP cost or profit to reach the target.
  Methods without tradeable items show "untradeable/none".
- **Your rate this session:** your own XP per hour in each skill, measured from your XP drops. Tick
  "Plan with my rate" to work out the hours with it instead of the method's rate.
- **A summary:** total hours and total GP across all skills that are still below their target.

Click a skill to open it. Type a level (2-126) or `200M` in its target box to override the default target;
leave the box empty to go back to the default.

## Bosses tab

- **Every boss or raid you kill this session:** kills, average and best kill time, kills per hour and loot per hour.
- **A kill-count goal per boss:** type a number (like 500) and it shows the hours left at your kills per hour.
- **Best times and goals** are saved for each of your accounts in your RuneLite settings.

Kill counts and kill times come from the game's own chat messages. For raids the time is the game's raid timer,
the same one it uses for your personal best.
Loot is valued at the same GE prices as above; raid, Barrows and Lunar Chest rewards are read when the reward
window opens.

## How the numbers work

- Hours = XP left / the method's XP per hour. Actions = XP left / XP per action, rounded up.
- GP = (value of items made - value of items used) per action x actions left. Prices come from the item prices
  RuneLite already has (the same GE prices the client shows elsewhere), so they move with the market.
- Each method is used for the whole way to the target, at the rate the OSRS Wiki gives for it. Real rates
  depend on gear, levels and attention; treat the result as a plan, not a promise.
- Costs per hour that are not tied to one action (stamina potions, fees, cannonballs) are not counted.
- Your rate and kills per hour count only the time you are actually training or killing: a gap of more than
  10 minutes between XP drops, or 30 minutes between kills, is left out as a break.
  Loot per hour uses the loot from the same kills that kills per hour counts.

## Settings

- **Default target:** Level 99 or 200M XP.
- **Show members methods:** hide members-only methods when you play free-to-play.

## Privacy

The plugin makes no network requests. It reads your skill XP, game messages and loot from the client and item
prices from RuneLite, and sends nothing anywhere.

## Data

Rates and items come from the OSRS Wiki as of December 2026.
Rates and explanations are at [osrsxptable.com](https://osrsxptable.com/).

## Building

```
./gradlew build      # compile and run the tests
./gradlew preview    # render the panel with sample stats to preview/panel-*.png
./gradlew run        # start a development client with the plugin loaded
```

## License

BSD 2-Clause, see `LICENSE`.
