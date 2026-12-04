# Third-party notices

## God Wand

The wall of swords in the Gate of Babylon (`GateWall.java`: its staggered lattice, 240 x 60 block size, curve and
spawn order) and the idea of two flanking giant swords 46 blocks to each side of the main strike follow the Sword
Rain skill of the God Wand mod.

The Alt abilities in `com.trueoneabove.ability` and `com.trueoneabove.client.ability` (Spatial Path, Stone Cannon,
Singularity, Earth Drill, Supernova, I am Atomic, Fuga, Silent Gate, Purple / Blue and Red, Block Dominion) are ports
of God Wand's skills: their rules, timings, formulas and numbers were carried over from its Java code and rebuilt
for Forge 1.20.1. The drawing is this mod's own.

God Wand's Java source is MIT-licensed (below). The newest God Wand release (1.8.2) ships a `LICENSE` file that reads,
in full: "Do what you want lol 😆", and the God Wand owners have told this mod's author personally that their art
and sounds may be used. On that basis this mod includes God Wand's sound recordings (`assets/trueoneabove/sounds/gw/`,
converted to mono Ogg so they play positionally) for the Alt abilities. They are credited to God Wand and its
contributors. Note that the older God Wand jar carried a multi-part licence (MIT code, all-rights-reserved assets, OFL
font) and the 1.8.2 `neoforge.mods.toml` still repeats that wording, so the metadata and the LICENSE file disagree;
the permission above is what this mod relies on. If the owners ever withdraw it, delete `sounds/gw/` and the `gw.*`
entries in `sounds.json`.

God Wand's art is used too: its effect atlas (`textures/vfx/blue_red.png`, here `assets/trueoneabove/textures/fx/gw_vfx.png`:
smoke puffs and lightning columns drawn in the big blasts) and its four full-screen impact frames
(`textures/vfx/impact_frame_*.png`, here downscaled to 1280x720 as `assets/trueoneabove/textures/gui/impact_*.png`).

The Gate's swords are drawn with God Wand's Sword Rain sprites (`textures/misc/sword_rain.png`, here
`assets/trueoneabove/textures/fx/gw_swords.png`): its three large swords up close, its six slim ones far off, and its
light-sword sprites as their glow.

The remaining effects use sounds this project synthesises itself (`tools/gen_sfx.py`).

MIT License

Copyright (c) 2026 HyIsNoob (God Wand contributors)

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Gate of Babylon music

`assets/trueoneabove/sounds/music/gate.ogg` is the track "Gate" (about 1:43), supplied by the mod's author, re-encoded
to Ogg Vorbis. It is not covered by this project's licence; all rights belong to its owners. It is included at the
request of the mod's author for the Gate's soundtrack. To leave it out, delete the file (and the
`gate_music` entry in `assets/trueoneabove/sounds.json`), or turn the music off with `music = false` in
trueoneabove-client.toml.

## tools/assets/giant_sword.glb
An AI-generated sword mesh (text prompt, geometry only) made with Tripo through a Higgsfield account. It is not used by the
mod unless `tools/tripo_out.py` is run on it and its output is copied into `GateGiantData` / `GateGiantLiteData`. If you
ship it, check the terms that apply to the generating service's plan (free plans can require attribution).
