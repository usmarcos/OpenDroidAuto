# Design

The home screen is a road sign. Signs are made to be read in one second, in full sun or at night, which is exactly how a head unit is used.

## Colour is the state

| Sign | Day | Night | Meaning |
|---|---|---|---|
| Blue | `#0B4EA2` | `#0B2F5F` | Waiting, connecting or closing. Nothing to do. |
| Yellow | `#FFC20E` | `#B98A00` | The driver has to act. The only sign written in black. |
| Green | `#006B3F` | `#084A2F` | Phone ready or Android Auto open. |
| Red | `#B3202A` | `#6E1A21` | It failed. The text says what to do. |

These four never decorate. Outside the sign, blue also marks the selected settings section and green an active switch. Everything else uses the ground, card and text colours of the current theme, all in `values/colors.xml` and read through `Palette`.

## Composition

- The sign takes the driver's side (left) and holds the single action that fits the state, or none.
- Settings, day or night and exit stay in the right column, always in the same place.
- The inset border line belongs to the sign plate and to the pop-ups, not to cards or buttons.
- Moving lane dashes mean work in progress. They are the only motion.

## Type and size

Roboto, already on the device. Titles 42sp and 28sp, sign text 20sp and 15sp, on screens at least 400dp high and below that. Sizes live in `values*/dimens.xml`; check both 160 and 240 dpi at 800x480. Touch targets are at least 48dp on the 160 dpi layout.

## Settings

One list per section. A row shows its current value, changes it in place or in one system dialog, and explains itself only when the name is not enough. New options go through `toggle`, `choice`, `number` or `text` in `SettingsActivity`.

## Words

Say what happens and what to do, in the driver's language. No internal terms such as AOAP, transport or handshake on screen; those belong in the diagnostics list.
