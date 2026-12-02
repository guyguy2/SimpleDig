#!/usr/bin/env python3
"""
Process cute 1980s critter sheets (#00FF00 chroma-key + despill + shared-box lock)
and generate silhouette-locked digger/scared animation frames for Simple Dig.
"""

from __future__ import annotations

import glob
import math
import os
from collections import deque
import numpy as np
from PIL import Image

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SPRITES_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
BRAIN_DIR = "/Users/guy/.gemini/antigravity-cli/brain/8b56058e-2653-4bde-9a19-a3f203e7dab9"


def find_latest(prefix: str) -> str:
    matches = sorted(glob.glob(os.path.join(BRAIN_DIR, f"{prefix}_*.jpg")))
    if not matches:
        matches = sorted(glob.glob(os.path.join(BRAIN_DIR, "scratch", f"{prefix}*")))
    if not matches:
        raise FileNotFoundError(f"Missing generated image for {prefix} in {BRAIN_DIR}")
    return matches[-1]


def is_green_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 85.0:
        return True
    return g > 140 and g > r * 1.45 and g > b * 1.45


def chroma_key_green(img: Image.Image) -> Image.Image:
    arr = np.array(img.convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()

    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_green_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_green_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))

    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_green_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    r_ch = arr[:, :, 0].astype(np.int16)
    g_ch = arr[:, :, 1].astype(np.int16)
    b_ch = arr[:, :, 2].astype(np.int16)
    max_rb = np.maximum(r_ch, b_ch)
    bg_mask |= (g_ch > 165) & (g_ch > max_rb * 1.45)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0)
        | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1)
        | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (g_ch > 135) & (g_ch > max_rb * 1.30)
    arr[bg_mask, 3] = 0

    # 2-pixel green despill halo removal
    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = (
            dilated
            | np.roll(dilated, -1, axis=0)
            | np.roll(dilated, 1, axis=0)
            | np.roll(dilated, -1, axis=1)
            | np.roll(dilated, 1, axis=1)
        )
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if g > r + 28 and g > b + 28:
            arr[y, x, 1] = min(g, max(r, b))
            if g > max(r, b) * 1.35:
                arr[y, x, 3] = 64

    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    return out


def split_two_frame_sheet(path: str, flip_x: bool = False, target_h: int = 92) -> tuple[Image.Image, Image.Image]:
    img = Image.open(path).convert("RGBA")
    arr = np.array(img, dtype=np.uint8)
    h, w, _ = arr.shape
    r = arr[:, :, 0].astype(np.float32)
    g = arr[:, :, 1].astype(np.float32)
    b = arr[:, :, 2].astype(np.float32)

    is_green_col = (g > 150) & (g > r * 1.4) & (g > b * 1.4)
    col_scores = is_green_col.mean(axis=0)
    search_lo = w // 2 - w // 6
    search_hi = w // 2 + w // 6
    split_x = search_lo + int(np.argmax(col_scores[search_lo:search_hi]))

    left_raw = img.crop((0, 0, split_x, h))
    right_raw = img.crop((split_x, 0, w, h))

    f1 = chroma_key_green(left_raw)
    f2 = chroma_key_green(right_raw)

    if flip_x:
        f1 = f1.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        f2 = f2.transpose(Image.Transpose.FLIP_LEFT_RIGHT)

    max_w = max(f1.width, f2.width)
    max_h = max(f1.height, f2.height)

    def lock_and_scale(frame: Image.Image) -> Image.Image:
        canvas = Image.new("RGBA", (max_w, max_h), (0, 0, 0, 0))
        px = (max_w - frame.width) // 2
        py = max_h - frame.height  # bottom-aligned so feet stay grounded
        canvas.paste(frame, (px, py), frame)
        out_w = max(1, int(round(max_w * (target_h / float(max_h)))))
        return canvas.resize((out_w, target_h), Image.Resampling.LANCZOS)

    return lock_and_scale(f1), lock_and_scale(f2)


def process_critters() -> None:
    normal_path = find_latest("critter_normal_sheet")
    c1, c2 = split_two_frame_sheet(normal_path, flip_x=False, target_h=92)
    c1.save(os.path.join(SPRITES_DIR, "crawler_1.png"), optimize=True)
    c2.save(os.path.join(SPRITES_DIR, "crawler_2.png"), optimize=True)
    print(f"Saved crawler_1/2: {c1.size} and {c2.size}")

    angry_path = find_latest("critter_angry_sheet")
    b1, b2 = split_two_frame_sheet(angry_path, flip_x=True, target_h=92)
    b1.save(os.path.join(SPRITES_DIR, "burrower_1.png"), optimize=True)
    b2.save(os.path.join(SPRITES_DIR, "burrower_2.png"), optimize=True)
    print(f"Saved burrower_1/2: {b1.size} and {b2.size}")

    squashed_path = find_latest("critter_squashed_raw")
    sq = chroma_key_green(Image.open(squashed_path))
    if sq.height > 0:
        nw = max(1, int(round(sq.width * (72.0 / float(sq.height)))))
        sq = sq.resize((nw, 72), Image.Resampling.LANCZOS)
    sq.save(os.path.join(SPRITES_DIR, "enemy_squashed.png"), optimize=True)
    print(f"Saved enemy_squashed: {sq.size}")


def derive_scared_frame2() -> None:
    base_path = os.path.join(SPRITES_DIR, "enemy_scared_1.png")
    arr = np.array(Image.open(base_path).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape
    out = arr.copy()

    # Subtle 1px horizontal shiver on lower third (feet / lower belly)
    y_split = int(h * 0.68)
    for y in range(y_split, h):
        row = arr[y].copy()
        for x in range(1, w):
            if row[x - 1, 3] > 0 or arr[y, x, 3] > 0:
                if row[x - 1, 3] > 128:
                    out[y, x] = row[x - 1]
                elif x == 1:
                    out[y, x] = row[x]

    # Shift eye pupils (dark pixels inside white sclera region y in 14..34, x in 39..82) by +1px right, -1px up
    r = arr[:, :, 0].astype(np.int16)
    g = arr[:, :, 1].astype(np.int16)
    b = arr[:, :, 2].astype(np.int16)
    a = arr[:, :, 3]
    lum = 0.3 * r + 0.59 * g + 0.11 * b

    yy, xx = np.mgrid[0:h, 0:w]
    eye_roi = (yy >= 16) & (yy <= 32) & (xx >= 42) & (xx <= 78) & (a > 128)
    white_eye = eye_roi & (r > 190) & (g > 190) & (b > 190)

    # Dilate white_eye to find enclosed dark pupil pixels (never touching outer dark eyebrow/eye ring)
    near_white = (
        np.roll(white_eye, -1, axis=0)
        & np.roll(white_eye, 1, axis=0)
    ) | (
        np.roll(white_eye, -1, axis=1)
        & np.roll(white_eye, 1, axis=1)
    )
    pupil_mask = eye_roi & (lum < 95) & near_white
    pys, pxs = np.where(pupil_mask)
    for py, px in zip(pys, pxs):
        out[py, px] = [245, 250, 255, 255]
    for py, px in zip(pys, pxs):
        ny, nx = max(0, py - 1), min(w - 1, px + 1)
        if white_eye[ny, nx] or pupil_mask[ny, nx]:
            out[ny, nx] = arr[py, px]

    # Brighten 2 tiny glossy specular highlights for liveliness
    spec = (yy >= 6) & (yy <= 20) & (xx >= 45) & (xx <= 68) & (a > 128) & (g > 220) & (b > 220)
    sys_, sxs_ = np.where(spec)
    for sy, sx in list(zip(sys_, sxs_))[:4]:
        out[sy, sx, :3] = np.clip(out[sy, sx, :3].astype(np.int16) + 18, 0, 255).astype(np.uint8)

    out_path = os.path.join(SPRITES_DIR, "enemy_scared_2.png")
    Image.fromarray(out, mode="RGBA").save(out_path, optimize=True)
    print(f"Saved enemy_scared_2: {out.shape[1]}x{out.shape[0]}")


def derive_digger_frames() -> None:
    charged_path = os.path.join(SPRITES_DIR, "drill_rig_charged.png")
    base = np.array(Image.open(charged_path).convert("RGBA"), dtype=np.uint8)
    h, w, _ = base.shape
    yy, xx = np.mgrid[0:h, 0:w]

    r = base[:, :, 0].astype(np.float32)
    g = base[:, :, 1].astype(np.float32)
    b = base[:, :, 2].astype(np.float32)
    a = base[:, :, 3]
    lum = 0.30 * r + 0.59 * g + 0.11 * b
    sat = np.maximum(np.maximum(r, g), b) - np.minimum(np.minimum(r, g), b)

    # Frame 2 (treads rolled + spiral drill spun + subtle crystal sparkle), 100% locked 134x92 silhouette
    tread2 = base.copy()

    # 1. Roll bottom tread belt interior horizontally by 3px (preserve outline by keeping lum >= 22 interior)
    tread_interior = (yy >= 78) & (yy <= 89) & (xx >= 8) & (xx <= 92) & (a > 200) & (sat < 42) & (lum > 24)
    for y in range(78, 90):
        xs_row = np.where(tread_interior[y])[0]
        if len(xs_row) > 6:
            vals = base[y, xs_row].copy()
            tread2[y, xs_row] = np.roll(vals, 3, axis=0)

    # Toggle subtle wheel-rim sheen on bogie wheels (y in 69..82, x in 6..88)
    wheel_mask = (yy >= 70) & (yy <= 82) & (xx >= 6) & (xx <= 88) & (a > 200) & (sat < 38) & (lum > 70)
    tread2[wheel_mask, 0] = np.clip(tread2[wheel_mask, 0].astype(np.int16) + 18, 0, 255).astype(np.uint8)
    tread2[wheel_mask, 1] = np.clip(tread2[wheel_mask, 1].astype(np.int16) + 18, 0, 255).astype(np.uint8)
    tread2[wheel_mask, 2] = np.clip(tread2[wheel_mask, 2].astype(np.int16) + 22, 0, 255).astype(np.uint8)

    # 2. Spin spiral drill flutes vertically within the metallic cone interior
    drill_mask = (xx >= 85) & (yy >= 40) & (yy <= 77) & (a > 200) & (sat < 44) & (lum > 52)
    for x in range(85, w):
        ys_col = np.where(drill_mask[:, x])[0]
        if len(ys_col) > 5:
            # Keep top/bottom 1 pixel inside mask as edge buffer; roll inner spiral highlights by +3px
            inner_ys = ys_col[1:-1]
            if len(inner_ys) > 3:
                vals = base[inner_ys, x].copy()
                tread2[inner_ys, x] = np.roll(vals, 3, axis=0)

    # 3. Subtle +10% cyan crystal sparkle on turret
    crystal_mask = (yy <= 32) & (xx >= 22) & (xx <= 58) & (a > 128) & (b > r + 20) & (g > r + 15)
    tread2[crystal_mask, :3] = np.clip(tread2[crystal_mask, :3].astype(np.float32) * 1.10, 0, 255).astype(np.uint8)

    Image.fromarray(tread2, mode="RGBA").save(os.path.join(SPRITES_DIR, "drill_rig_tread2.png"), optimize=True)

    def make_recharging(src: np.ndarray) -> np.ndarray:
        out = src.copy()
        sr = out[:, :, 0].astype(np.float32)
        sg = out[:, :, 1].astype(np.float32)
        sb = out[:, :, 2].astype(np.float32)
        sa = out[:, :, 3]
        slum = 0.30 * sr + 0.59 * sg + 0.11 * sb
        mask = (yy <= 32) & (xx >= 22) & (xx <= 58) & (sa > 128) & (sb > sr + 20) & (sg > sr + 15)
        out[mask, 0] = np.clip(slum[mask] * 0.42, 0, 255).astype(np.uint8)
        out[mask, 1] = np.clip(slum[mask] * 0.48, 0, 255).astype(np.uint8)
        out[mask, 2] = np.clip(slum[mask] * 0.58, 0, 255).astype(np.uint8)
        return out

    rec1 = make_recharging(base)
    rec2 = make_recharging(tread2)
    Image.fromarray(rec1, mode="RGBA").save(os.path.join(SPRITES_DIR, "drill_rig_recharging.png"), optimize=True)
    Image.fromarray(rec2, mode="RGBA").save(os.path.join(SPRITES_DIR, "drill_rig_recharging_tread2.png"), optimize=True)
    print(f"Saved digger frames (all {w}x{h})")


def main() -> None:
    process_critters()
    derive_scared_frame2()
    derive_digger_frames()


if __name__ == "__main__":
    main()
