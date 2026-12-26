<p align="center">
  <img src="docs/banner.svg" alt="Blush, a calm drawing and coloring studio for Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/salman089/blush/releases/latest/download/Blush.apk"><img src="https://img.shields.io/badge/Download-APK%20%C2%B7%201.7%20MB-A81D53?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-3.2.1-6B1136" alt="Version 3.2.1">
  <img src="https://img.shields.io/badge/Android-8.0%2B-6B1136" alt="Android 8.0 and newer">
  <img src="https://img.shields.io/badge/Kotlin-2.4-6B1136" alt="Kotlin 2.4">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-6B1136" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/internet%20permission-none-6B1136" alt="No internet permission">
</p>

**Blush** is a drawing and coloring app for phones and tablets. The whole screen is your canvas. It works with a finger or a pen, fully offline, with no account, and everything saves by itself.

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Home screen">
  <img src="docs/screenshots/welcome.png" width="19%" alt="Welcome screen with English and Turkish">
  <img src="docs/screenshots/canvas.png" width="19%" alt="Full screen canvas with tool dock">
  <img src="docs/screenshots/ready-parts.png" width="19%" alt="Shape pen with ready parts">
  <img src="docs/screenshots/shape-editing.png" width="19%" alt="Editing a shape with dots and handles">
</p>

## Contents

- [Highlights](#highlights)
- [All features](#all-features)
- [Gestures](#gestures)
- [Install](#install)
- [Privacy and permissions](#privacy-and-permissions)
- [How it is built](#how-it-is-built)
- [Engineering notes](#engineering-notes)
- [Build from source](#build-from-source)
- [Known limits](#known-limits)
- [Version history](#version-history)

## Highlights

| | |
|---|---|
| **Shapes that stay editable** | Draw a loop and it becomes a filled shape. Drag its dots, stretch it, turn it, blend two colors, add shadow and shine, today or next week. |
| **Ready parts** | 16 reshapable faces, eyes, lips, brows and hair pieces for building characters. |
| **34 brushes** | Pencils, inks, paints, airbrush, textures, calligraphy, markers and glow effects, with stroke previews. |
| **Color a photo** | Turns any picture into coloring-book line art, on the device. |
| **Mirror drawing** | Vertical, horizontal, quadrant, radial (3 to 16 parts) and face guides. |
| **Real export** | PNG, JPEG, transparent PNG, layered PSD and a time-lapse video of how you drew it. |
| **Made to feel good** | Press-and-slide navigation, haptics, light and dark themes, left-handed layout, English and Turkish. |

## All features

<details>
<summary><b>Canvas and paper</b></summary>

- **This screen:** an edge-to-edge canvas with no border.
- **Paper sizes:** A4, A5, A6, B5, Letter, Square, Story 9:16 and Wallpaper, each shown in its true proportions. Print sizes are 300 dpi.
- Portrait or landscape.
- Pinch to zoom (up to 16x) and pan. Pages with edges can be turned, and snap level.
- Flip the view to check proportions, or view in gray to judge light and dark.
- Full screen with every tool hidden.
</details>

<details>
<summary><b>Brushes and eraser</b></summary>

| Group | Brushes |
|---|---|
| Sketching | HB Pencil, 6B Pencil, Mechanical Pencil, Soft Sketch, Blue Line |
| Inking | Ink Liner, Fineliner, Rough Ink, Brush Pen, Gel Pen, Monoline |
| Painting | Round Brush, Gouache, Oil Bristle, Flat Acrylic, Watercolor, Wet Blend |
| Airbrush | Soft Airbrush, Hard Airbrush, Spray Paint |
| Texture | Charcoal, Chalk, Soft Pastel, Stipple, Grain |
| Calligraphy | Even Line, Chisel Nib, Lettering |
| Markers | Felt Marker, Highlighter, Alcohol Marker |
| Effects | Neon Glow, Sparkle, Light Bloom |

- Size, opacity and stabilize sliders, with a true-size preview.
- Pen pressure and tilt. With a finger, stroke speed changes the width.
- **Shape Snap:** hold still at the end of a stroke to get a clean line, circle or oval.
- Eraser with its own size, five presets and a slider, shown true to size under your finger.
</details>

<details>
<summary><b>Shape pen</b></summary>

- **My shape:** draw a loop and it fills with your color. A near-circle becomes a clean circle.
- **Bendy line:** draw a line, then pull its dots. Optional thin ends.
- **Geometric:** rectangle, soft box, circle, triangle, right triangle, diamond, pentagon, hexagon, star, heart, line and arrow, as outline, filled or cut out.
- Tap any shape later to edit it again.
- Move, resize with 8 handles, rotate, add or remove dots, switch a dot between curve and corner.
- **Both sides** mirrors your edit. **Copy and flip** turns one eye into two.
- Blends (top to bottom, side to side, middle out, cheeks), shadow, shine and outline.
- **Paint inside** keeps brush strokes within the shape.
- Reorder shapes, flatten them into paint, or delete them.
- **Ready parts:** soft face, V face, round face, eye, closed eye, brow, nose, lips, smile, long hair, bob, bangs, bun, hair strand, neck and top.
</details>

<details>
<summary><b>Color</b></summary>

- One-tap black and white.
- A chart of 10 color families from light to very dark, and 7 shades of the current color.
- Color wheel with brightness.
- Strawberry, Lavender and Blossom palettes.
- **Palette from a photo:** pulls 12 main colors from any picture.
- Recent colors, hex code, and an eyedropper with a magnifier.
</details>

<details>
<summary><b>Layers, selection and adjustments</b></summary>

- Add, copy, delete, merge, reorder, hide, and set opacity.
- Blend modes: Normal, Multiply, Screen, Add, Overlay, Darken, Lighten.
- Paint bucket fill.
- **Select and stretch** a brush drawing, **move** a whole layer, or **lasso** part of it.
- Hue, saturation, brightness and contrast with live preview.
</details>

<details>
<summary><b>Mirror and drawing guides</b></summary>

- Turn mirroring on with one tap. Long-press for guide choices.
- Vertical, horizontal, quadrant, radial (3 to 16 segments) and face guide.
- Drag the axis or use the slider. It snaps to the center.
</details>

<details>
<summary><b>Stickers, text and pictures</b></summary>

- 24 stickers in four sets (Stars, Hearts, Garden, Fun), outlined or filled, in your color.
- **Stamp brush** to repeat a sticker as you drag.
- Text in three styles.
- Insert a photo, or turn one into line art.
- Reference picture to trace over or keep in a corner. It is never saved into your art.
</details>

<details>
<summary><b>Gallery, time-lapse and export</b></summary>

- Search, favorites, filters, rename, copy and delete.
- A time-lapse records itself while you draw. Play at 1x, 2x or 4x and save it as MP4.
- Save as PNG, JPEG, transparent PNG or layered PSD.
- Save to Photos or Downloads (Android 10+), share, or send to WhatsApp or Instagram.
</details>

<details>
<summary><b>Habit and comfort</b></summary>

- A new drawing prompt every day.
- Day streaks, a month calendar and 5 badges.
- Optional evening reminder, only on days you have not drawn.
- Light, dark or automatic theme.
- Left-handed layout, reduce motion, vibration on or off.
- English and Turkish.
- A skippable, replayable tutorial and a Gestures and tips page.
</details>

## Gestures

| Gesture | Action |
|---|---|
| Two-finger tap | Undo |
| Three-finger tap | Redo |
| Four-finger tap | Full screen |
| Pinch and twist | Zoom, pan and turn the page |
| Hold at the end of a stroke | Shape Snap |
| Long-press the Mirror button | Choose a drawing guide |
| Press and slide on a bar or switch | Pick without lifting |

Once a pen has been used, fingers only move the page, so you can rest your palm. The pen's eraser end or side button erases.

## Install

1. On your Android phone or tablet, **[download Blush.apk](https://github.com/salman089/blush/releases/latest/download/Blush.apk)**.
2. Open the file. If Android asks, allow your browser to install unknown apps.
3. Tap **Install**.

Needs Android 8.0 or newer. To update, install the new APK over the old one and your drawings stay.

Blush is not on Google Play, so Android may show a warning for apps from outside the store. To check that your copy is genuine, compare the signing certificate (SHA-256):

```text
73483ea2718efef3b49d33a3ab479f38bcbcdf3dfd1012be1f9aacafcc861d88
```

## Privacy and permissions

- **No internet permission.** The app cannot send anything anywhere on its own.
- No account, no ads, no analytics.
- Drawings and settings stay in the app's private storage. Android's own device backup may include them.
- Photos are picked with the system photo picker, so no storage permission is needed.

| Permission | Why |
|---|---|
| Notifications | Only for the reminder, asked only when you turn it on |
| Vibrate | Touch feedback |
| Run at startup | To set the reminder again after a restart |

## How it is built

```mermaid
flowchart LR
  UI["Jetpack Compose screens<br/>home · gallery · activity · profile"] --> DS["DrawState<br/>tools and settings"]
  DS --> CV["CanvasView<br/>touch, gestures, rendering"]
  CV --> CE["CanvasEngine<br/>layers, strokes, mirror, undo"]
  CE --> TS["TiledSurface<br/>256 px tiles"]
  CE --> SH["Shape editor<br/>vector shapes"]
  CE --> PS["ProjectStore<br/>autosave"]
  PS --> EX["Export<br/>PNG · JPEG · PSD · MP4"]
```

```text
app/src/main/java/com/blushstudio/draw
├── canvas/     drawing engine: tiles, brushes, shapes, fill, color adjust
├── data/       storage, export, PSD, photo outline, time-lapse, streaks, reminder
└── ui/
    ├── draw/   drawing screen, tool panels, studio
    ├── home/   home, gallery, activity, profile, new canvas
    ├── kit/    own controls, slide selector, haptics
    ├── theme/  design tokens, light and dark
    └── icons/  icon set
```

**Stack:** Kotlin 2.4, Jetpack Compose (no Material library), a custom Android `View` for the canvas, MediaCodec and MediaMuxer for video, R8 shrinking. Compile and target SDK 36, minimum SDK 26.

## Engineering notes

- **Large canvases on phones.** Every layer is split into 256 px tiles. Empty tiles cost no memory, undo swaps only the tiles that changed, and autosave writes only those.
- **From a wobbly loop to an editable shape.** The stroke is smoothed, reduced to a few dots and checked for corners and circles. Paint inside stays clipped and follows the shape when it changes.
- **Photo to coloring page without a server or ML library.** Edge finding, thinning, two-level thresholds, speck removal and even line width, written in Kotlin.
- **Own file writers.** Layered PSD output is written by hand, and time-lapse video is encoded with the platform codecs.

## Build from source

You need JDK 17 or newer and the Android SDK (platform 36). Android Studio provides both.

```bash
git clone https://github.com/salman089/blush.git
cd blush
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat`. For a signed release build, add your own `keystore.properties` in the project root with `storeFile` (path relative to `app/`), `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew :app:assembleRelease`. Without it the release APK is left unsigned.

## Known limits

- No paper grain texture yet for chalk, charcoal and pastel.
- No custom canvas size.
- The reference picture and the photo palette are not remembered after you leave.
- One page per drawing.
- A few system-facing labels stay in English.
- No automated tests. Release testing was done on emulators and by hand.
- Saving a large shape runs on the main thread and can stall on very slow devices.

## Version history

| Version | What changed |
|---|---|
| **3.2.1** | Move small shapes and lines easily |
| **3.2.0** | Editable shape pen, ready parts, blends, shadow and shine |
| **3.1.0** | Select and stretch, Monoline brush |
| **3.0.0** | New design, more shapes and paper sizes, outline stickers, darker colors |
| **2.0.0** | Whole-screen canvas, Color a photo, Turkish, tutorial |
| **1.0.0** | First release |

## Credits

Fonts: [Plus Jakarta Sans](licenses/OFL-PlusJakartaSans.txt) and [Fraunces](licenses/OFL-Fraunces.txt), under the SIL Open Font License.

---

<p align="center">Designed and built by <a href="https://github.com/salman089">salman089</a></p>
