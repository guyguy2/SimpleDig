#!/usr/bin/env python3
"""
Alpha-cut, interior cutout, 2px magenta despill, resize, and dark checkerboard
contact-sheet QA script for Simple Dig 16-bit sprites and strata tiles.
"""

from __future__ import annotations

import glob
import math
import os
from collections import deque
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

ART_DIR = "/Users/guy/.gemini/antigravity-cli/brain/48c47fe6-bdeb-4e77-bd60-6f7db030c49d"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
CONTACT_PATH = os.path.join(ART_DIR, "scratch", "sprite_contact_sheet.png")

BACKDROPS = ["bg_cavern"]
SOIL_TILES = [
    "soil_sandstone",
    "soil_copper",
    "soil_amethyst",
    "soil_basalt",
]
SPRITES = {
    "drill_rig_charged": 92,
    "drill_rig_recharging": 92,
    "drill_rig_tread2": 92,
    "gravestone_rip": 92,
    "crawler_1": 92,
    "crawler_2": 92,
    "burrower_1": 92,
    "burrower_2": 92,
    "enemy_scared_1": 92,
    "enemy_scared_2": 92,
    "enemy_squashed": 72,
    "bag_intact": 92,
    "bag_wobble_l": 92,
    "bag_wobble_r": 92,
    "bag_falling": 92,
    "gold_nuggets": 76,
    "emerald_gem": 76,
    "bonus_cherry": 76,
    "fireball_1": 64,
    "fireball_2": 64,
    "explosion_1": 80,
}


def find_latest(name: str) -> str:
    matches = sorted(glob.glob(os.path.join(ART_DIR, f"{name}_*.jpg")))
    if not matches:
        raise FileNotFoundError(f"Missing generated image for {name}")
    return matches[-1]


def process_backdrop(name: str) -> Image.Image:
    img = Image.open(find_latest(name)).convert("RGB")
    img = img.resize((1024, 576), Image.Resampling.LANCZOS)
    img = ImageEnhance.Brightness(img).enhance(0.72)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.30 * (nx * nx * 0.55 + ny * ny * 0.45), 0.55, 1.0)[..., None]
    out = Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def process_soil_tile(name: str) -> Image.Image:
    img = Image.open(find_latest(name)).convert("RGB")
    img = img.resize((92, 92), Image.Resampling.LANCZOS)
    out = img.convert("RGBA")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def process_sprite(name: str, target_h: int) -> Image.Image:
    arr = np.array(Image.open(find_latest(name)).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()

    # 1. Perimeter-seeded 4-neighbor BFS flood-fill
    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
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
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    # 2. Interior pure-magenta pass for enclosed pockets
    r_ch = arr[:, :, 0].astype(np.int16)
    g_ch = arr[:, :, 1].astype(np.int16)
    b_ch = arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0)
        | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1)
        | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0

    # 3. 2-pixel edge despill halo removal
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
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64

    # 4. Tight-crop with 2px pad and resize to target height
    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def build_contact_sheet(tiles: list[tuple[str, Image.Image]]) -> None:
    os.makedirs(os.path.dirname(CONTACT_PATH), exist_ok=True)
    cols = 6
    cell_w, cell_h = 168, 148
    rows = math.ceil(len(tiles) / cols)
    sheet = Image.new("RGB", (cols * cell_w, rows * cell_h), (20, 16, 15))
    draw = ImageDraw.Draw(sheet)

    # Dark checkerboard background (#1C1412 / #2C201C)
    sq = 12
    for y in range(0, sheet.height, sq):
        for x in range(0, sheet.width, sq):
            c = (28, 20, 18) if ((x // sq + y // sq) % 2 == 0) else (44, 32, 28)
            draw.rectangle([x, y, x + sq - 1, y + sq - 1], fill=c)

    for idx, (label, img) in enumerate(tiles):
        r = idx // cols
        c = idx % cols
        cx = c * cell_w
        cy = r * cell_h
        thumb = img.copy()
        thumb.thumbnail((cell_w - 16, cell_h - 32), Image.Resampling.LANCZOS)
        px = cx + (cell_w - thumb.width) // 2
        py = cy + 6 + (cell_h - 32 - thumb.height) // 2
        if thumb.mode == "RGBA":
            sheet.paste(thumb, (px, py), thumb)
        else:
            sheet.paste(thumb, (px, py))
        draw.rectangle([cx + 4, cy + cell_h - 22, cx + cell_w - 4, cy + cell_h - 4], fill=(11, 16, 32))
        draw.text((cx + 8, cy + cell_h - 19), label[:22], fill=(248, 250, 252))

    sheet.save(CONTACT_PATH, optimize=True)
    print(f"Saved contact sheet: {CONTACT_PATH} ({len(tiles)} assets)")


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    tiles: list[tuple[str, Image.Image]] = []

    for name in BACKDROPS:
        img = process_backdrop(name)
        tiles.append((name, img))
        print(f"Backdrop {name}: {img.size}")

    for name in SOIL_TILES:
        img = process_soil_tile(name)
        tiles.append((name, img))
        print(f"Soil {name}: {img.size}")

    for name, target_h in SPRITES.items():
        img = process_sprite(name, target_h)
        tiles.append((name, img))
        print(f"Sprite {name}: {img.size}")

    build_contact_sheet(tiles)


if __name__ == "__main__":
    main()
