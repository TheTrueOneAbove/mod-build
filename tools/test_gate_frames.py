"""Checks tools/gate_frames.py: frames are well formed, the animation loops, and the committed sheet is up to date.

    python3 tools/test_gate_frames.py      (or: pytest tools/test_gate_frames.py)
"""
import os, sys
import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
import gate_frames as g

SHEET = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/trueoneabove/textures/fx/gate.png')


def test_frame_shape_and_range():
    f = g.frame(0)
    assert f.shape == (g.FRAME, g.FRAME, 4)
    assert f.min() >= 0.0 and f.max() <= 1.0
    assert f[0, 0, 3] == 0.0 and f[-1, -1, 3] == 0.0  # corners are past the gate's edge
    assert f[g.FRAME // 2, g.FRAME // 2, 3] > 0.9  # the core is bright


def test_animation_loops():
    # frame 16 must equal frame 0, or the 16-frame cycle shows a jump
    assert np.abs(g.frame(16) - g.frame(0)).max() < 1e-6
    assert np.abs(g.frame(1) - g.frame(0)).max() > 0.01  # and it does move


def test_committed_sheet_matches_generator():
    arr = np.asarray(Image.open(SHEET).convert('RGBA')).astype(np.float32) / 255.0
    for f in range(16):
        fx, fy = (f & 3) * g.FRAME, (f >> 2) * g.FRAME
        diff = np.abs(arr[fy:fy + g.FRAME, fx:fx + g.FRAME] - g.frame(f)).max()
        assert diff <= 1.0 / 255 + 1e-6, f'frame {f} differs by {diff:.3f}: re-run tools/gate_frames.py'


if __name__ == '__main__':
    for name, fn in list(globals().items()):
        if name.startswith('test_'):
            fn()
            print('ok', name)
