# BlindMate

**Point your camera at something and find out what colour it actually is.**

BlindMate reads a photo, finds the main colours in it, and names each one — with
HEX, RGB, HSL, CMYK and the closest Pantone. It was built for colour matching you
can't do by eye: upholstery fabric, thread, piping, paint, makeup.

The thing that makes it different is **multi-point sampling**. A single eyedropper
pixel lies to you — it catches a highlight, a shadow, a loose thread, a bit of
camera noise. BlindMate drops 3–8 points inside an item and averages them, and you
can drag every point onto exactly the threads you care about.

---

## What it does

| | |
|---|---|
| **Auto-analyse** | Finds up to 6 colours the moment a photo opens — no setup, no first tap |
| **Multi-point picking** | 5 points auto-placed *inside* each item, 3–8 supported |
| **Edge-aware placement** | Each point is checked against its surroundings, so seams and shadows don't get averaged in |
| **Drag to combine** | Move any point and the averaged colour updates live |
| **Full codes** | Name, HEX, RGB, HSL, CMYK, nearest Pantone — tap any to copy |
| **Palette** | Save items per job, copy the lot, export CSV |
| **Harmonies & contrasts** | Complementary, analogous, triadic, tints and shades — for picking piping and thread |
| **Offline** | Installs to your home screen and works with no signal |

---

## Install it on your phone

1. Open the Pages URL in Chrome on Android.
2. Tap **Install BlindMate** on the home screen, or **⋮ → Add to home screen**.
3. It now opens like any other app, and works offline.

On iPhone: **Share → Add to Home Screen**.

## Run it locally

No build step, no dependencies. It's plain HTML, CSS and JavaScript.

```bash
git clone https://github.com/<you>/blindmate.git
cd blindmate
python3 -m http.server 8080
```

Then open `http://localhost:8080`.

> Serve it over HTTP rather than opening `index.html` directly — the service
> worker and camera input need a real origin.

## Deploy

Pushing to `main` deploys to GitHub Pages via `.github/workflows/pages.yml`.
Turn it on once under **Settings → Pages → Source: GitHub Actions**.

---

## How the colour engine works

Everything happens on-device. No image ever leaves the phone, and there is no
server, no account and no analytics.

**Detection** — the image is downsampled to roughly 14,000 samples, converted to
CIELAB, and clustered with k-means++ (k=7, 10 iterations). Clusters smaller than
2% of the image are dropped, and clusters within ΔE2000 < 11 of one already kept
are merged, so you get distinct items rather than seven shades of the same sofa.

**Point placement** — for each cluster BlindMate finds the densest spatial blob on
a 20×20 grid, then greedily spreads up to 5 points across the cluster, maximising
the distance between them. Every candidate runs through an `interior()` check: it
samples six neighbours around the point and rejects it if more than one differs by
ΔE2000 > 14. That's what keeps points off edges and seams.

**Sampling** — each point averages a small neighbourhood scaled to the image size,
not a single pixel, so sensor noise and fabric weave don't throw the reading.

**Matching** — colour names and Pantone codes are found by nearest neighbour in
CIELAB using **CIEDE2000**, not RGB distance. That matters: RGB distance picks
matches that look wrong to the eye, especially in blues and dark tones.

### Accuracy

Tested against a synthetic reference image with known values:

| Target | Read as | |
|---|---|---|
| `#4F6B8A` | `#4F6B8A` | exact |
| `#A7C8E8` | `#A7C8E8` | exact |
| `#D96B3D` | `#D96B3D` | exact |
| `#EEE8DF` | `#EEE8DF` | exact |
| `#B0A698` | `#B1A696` | ΔE ≈ 0.5 |
| `#C69A6B` | `#C19D76` | ΔE ≈ 3 (small object, soft edges) |

---

## ⚠️ About the Pantone codes

The Pantone values in `js/data.js` are **unofficial approximate sRGB equivalents**,
not licensed Pantone data. They're good enough to point you at the right page of a
swatch book. They are **not** good enough to order fabric against.

Screens, camera white balance and room lighting all shift colour. Always confirm
against a physical Pantone guide before production.

PANTONE® is a registered trademark of Pantone LLC. This project is not affiliated
with, endorsed by, or sponsored by Pantone LLC.

---

## Project layout

```
index.html              markup and view structure
css/styles.css          all styling
js/data.js              ~190 colour names + ~330 Pantone approximations
js/colour.js            colour space conversions, CIEDE2000, naming
js/app.js               detection, point handling, UI, palette, PWA
sw.js                   offline service worker
manifest.webmanifest    install metadata
```

## Roadmap

- [ ] White-balance correction from a reference white card in frame
- [ ] Lighting warning when the photo is too dark or blown out
- [ ] Per-job palettes with customer names
- [ ] Thread and fabric supplier code lookup
- [ ] Flutter port for Google Play

## Licence

All rights reserved — see [LICENSE](LICENSE).
