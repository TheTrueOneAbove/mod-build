# Third-party notices

## God Wand (Sword Rain)

The wall of swords in the Gate of Babylon (`GateWall.java`: its staggered lattice, 240 x 60 block size, curve and
spawn order) and the idea of two flanking giant swords 46 blocks to each side of the main strike follow the Sword
Rain skill of the God Wand mod. Its Java source is MIT-licensed; its textures, sounds and branding are not and are
not used here.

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

`assets/trueoneabove/sounds/music/gate.ogg` is "MONTAGEM POLYCHROME" (super slowed version, full length),
re-encoded to Ogg Vorbis. It is not covered by this project's licence; all rights belong to its owners. It is
included at the request of the mod's author for the Gate's soundtrack. To leave it out, delete the file (and the
`gate_music` entry in `assets/trueoneabove/sounds.json`), or turn the music off with `music = false` in
trueoneabove-client.toml.

## JayRSky boss (The Illusioner)

The JayRSky boss fight is "The Illusioner" by fqkeh (All Rights Reserved). It is an optional dependency and is not
bundled: none of its code or assets are in this repository. The player installs its jar themselves, and this mod
starts its encounter by reflection. `resourcepacks/jayrsky_illusioner` only overrides it with original files: an
all-black texture, the name "JayRSky", and the music below.

`assets/trueoneabove/sounds/music/boss.ogg` is a track supplied by the mod's author (`boss.mp3`), re-encoded to Ogg
Vorbis. It is not covered by this project's licence; all rights belong to its owners.

## tools/assets/giant_sword.glb
An AI-generated sword mesh (text prompt, geometry only) made with Tripo through a Higgsfield account. It is not used by the
mod unless `tools/tripo_out.py` is run on it and its output is copied into `GateGiantData` / `GateGiantLiteData`. If you
ship it, check the terms that apply to the generating service's plan (free plans can require attribution).
