# XP Time & Cost Planner

A RuneLite side panel that plans how long each skill will take to reach 99 or 200M XP, and what it will cost
or earn along the way, using the training method you pick.

## What it shows

- **Every skill:** your current level and XP (read from the client), the target and the XP left.
- **A method list per skill:** pick from 2 to 6 common training methods. For the chosen method the panel shows
  XP per hour, hours left, actions left, and the GP cost or profit to reach the target.
  Methods without tradeable items show "untradeable/none".
- **A summary:** total hours and total GP across all skills that are still below their target.

Click a skill to open it. Type a level (2-126) or `200M` in its target box to override the default target;
leave the box empty to go back to the default.

## How the numbers work

- Hours = XP left / the method's XP per hour. Actions = XP left / XP per action, rounded up.
- GP = (value of items made - value of items used) per action x actions left. Prices come from the item prices
  RuneLite already has (the same GE prices the client shows elsewhere), so they move with the market.
- Each method is used for the whole way to the target, at the rate the OSRS Wiki gives for it. Real rates
  depend on gear, levels and attention; treat the result as a plan, not a promise.
- Costs per hour that are not tied to one action (stamina potions, fees, cannonballs) are not counted.

## Settings

- **Default target:** Level 99 or 200M XP.
- **Show members methods:** hide members-only methods when you play free-to-play.

## Privacy

The plugin makes no network requests. It reads your skill XP from the client and item prices from RuneLite,
and sends nothing anywhere.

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
