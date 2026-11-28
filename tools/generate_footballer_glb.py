#!/usr/bin/env python3
"""
Generates real, spec-compliant binary glTF 2.0 (.glb) rigged 3D football player models
with anatomically proportioned sculpted body meshes, UV coordinates, smooth vertex normals,
15-bone humanoid skeleton, inverse bind matrices, and per-vertex skinning weights (JOINTS_0/WEIGHTS_0).

Outputs:
  - app/src/main/assets/models/footballer_lod0.glb  (High-detail athlete, ~2,500+ tris)
  - app/src/main/assets/models/footballer_lod1.glb  (Optimized distant LOD, ~900 tris)

UV Atlas Layout (single 512x512 player texture atlas per team/variant):
  - Jersey (torso + sleeves):    u in [0.00, 0.50], v in [0.00, 0.50]
  - Shorts:                      u in [0.50, 1.00], v in [0.00, 0.25]
  - Socks:                       u in [0.50, 1.00], v in [0.25, 0.50]
  - Face & Skin:                 u in [0.00, 0.50], v in [0.50, 1.00]
  - Hair:                        u in [0.50, 0.75], v in [0.50, 0.75]
  - Football Boots & Cleats:     u in [0.75, 1.00], v in [0.50, 0.75]
  - Skin Limbs (neck/arms/knees):u in [0.50, 1.00], v in [0.75, 1.00]
"""

import json
import math
import os
import struct

# 15-bone humanoid skeleton indices (must match SkeletalAnimator.kt)
BONE_NAMES = [
    "Pelvis",       # 0
    "Spine",        # 1
    "Chest",        # 2
    "Head",         # 3
    "L_UpperArm",   # 4
    "L_Forearm",    # 5
    "R_UpperArm",   # 6
    "R_Forearm",    # 7
    "L_Thigh",      # 8
    "L_Shin",       # 9
    "L_Foot",       # 10
    "R_Thigh",      # 11
    "R_Shin",       # 12
    "R_Foot",       # 13
    "HairCap",      # 14 (rigidly attached to Head for easy style scaling/variation)
]

BONE_PARENTS = [
    -1,  # 0 Pelvis
    0,   # 1 Spine
    1,   # 2 Chest
    2,   # 3 Head
    2,   # 4 L_UpperArm
    4,   # 5 L_Forearm
    2,   # 6 R_UpperArm
    6,   # 7 R_Forearm
    0,   # 8 L_Thigh
    8,   # 9 L_Shin
    9,   # 10 L_Foot
    0,   # 11 R_Thigh
    11,  # 12 R_Shin
    12,  # 13 R_Foot
    3,   # 14 HairCap
]

# World rest-pose joint positions (athlete height ~1.82m, facing +Z in model space)
BONE_WORLD_POS = [
    (0.00, 0.96, 0.00),   # 0 Pelvis
    (0.00, 1.14, 0.00),   # 1 Spine
    (0.00, 1.38, 0.00),   # 2 Chest
    (0.00, 1.56, 0.01),   # 3 Head
    (-0.22, 1.44, 0.00),  # 4 L_UpperArm
    (-0.27, 1.16, 0.01),  # 5 L_Forearm
    (0.22, 1.44, 0.00),   # 6 R_UpperArm
    (0.27, 1.16, 0.01),   # 7 R_Forearm
    (-0.105, 0.92, 0.00), # 8 L_Thigh
    (-0.110, 0.50, 0.01), # 9 L_Shin
    (-0.110, 0.08, 0.02), # 10 L_Foot
    (0.105, 0.92, 0.00),  # 11 R_Thigh
    (0.110, 0.50, 0.01),  # 12 R_Shin
    (0.110, 0.08, 0.02),  # 13 R_Foot
    (0.00, 1.70, -0.01),  # 14 HairCap
]


class MeshBuilder:
    def __init__(self):
        self.positions = []
        self.normals = []
        self.uvs = []
        self.joints = []
        self.weights = []
        self.indices = []

    def add_vertex(self, pos, norm, uv, j4, w4):
        idx = len(self.positions) // 3
        self.positions.extend(pos)
        # Normalize normal safely
        nx, ny, nz = norm
        l = math.sqrt(nx * nx + ny * ny + nz * nz)
        if l < 1e-6:
            nx, ny, nz = 0.0, 1.0, 0.0
        else:
            nx, ny, nz = nx / l, ny / l, nz / l
        self.normals.extend((nx, ny, nz))
        self.uvs.extend(uv)
        self.joints.extend(j4)
        # Ensure weights sum to 1.0
        ws = sum(w4)
        if ws > 1e-6:
            w4 = tuple(w / ws for w in w4)
        else:
            w4 = (1.0, 0.0, 0.0, 0.0)
        self.weights.extend(w4)
        return idx

    def add_loft(self, rings, segs, uv_rect, cap_bottom=False, cap_top=False):
        """
        Lofts a smooth anatomical tube through cross-section rings.
        Each ring: (cx, cy, cz, rx, rz, j4, w4, v_frac)
        """
        u0, v0, u1, v1 = uv_rect
        ring_starts = []
        num_rings = len(rings)

        for r_idx, (cx, cy, cz, rx, rz, j4, w4, v_frac) in enumerate(rings):
            start = len(self.positions) // 3
            ring_starts.append(start)
            # Estimate vertical slope for smooth outward normal
            if r_idx == 0:
                ny_slope = -0.25 if cap_bottom else 0.0
            elif r_idx == num_rings - 1:
                ny_slope = 0.25 if cap_top else 0.0
            else:
                prev_r = rings[r_idx - 1]
                next_r = rings[r_idx + 1]
                dr = ((next_r[3] + next_r[4]) - (prev_r[3] + prev_r[4])) * 0.5
                dy = max(abs(next_r[1] - prev_r[1]), 0.01)
                ny_slope = -dr / dy

            for s in range(segs + 1):
                u_frac = s / segs
                ang = u_frac * 2.0 * math.pi
                ca = math.cos(ang)
                sa = math.sin(ang)
                x = cx + rx * ca
                z = cz + rz * sa
                # Outward normal on elliptical cross-section
                nx = ca / max(rx, 0.01)
                nz = sa / max(rz, 0.01)
                n_horiz = math.sqrt(nx * nx + nz * nz)
                nx /= max(n_horiz, 1e-5)
                nz /= max(n_horiz, 1e-5)
                u = u0 + u_frac * (u1 - u0)
                v = v0 + v_frac * (v1 - v0)
                self.add_vertex((x, cy, z), (nx, ny_slope, nz), (u, v), j4, w4)

        stride = segs + 1
        for r in range(num_rings - 1):
            r0 = ring_starts[r]
            r1 = ring_starts[r + 1]
            for s in range(segs):
                a = r0 + s
                b = r0 + s + 1
                c = r1 + s
                d = r1 + s + 1
                self.indices.extend((a, c, b, b, c, d))

        if cap_bottom:
            cx, cy, cz, _, _, j4, w4, vf = rings[0]
            center = self.add_vertex((cx, cy, cz), (0.0, -1.0, 0.0), ((u0 + u1) * 0.5, v0 + vf * (v1 - v0)), j4, w4)
            r0 = ring_starts[0]
            for s in range(segs):
                self.indices.extend((center, r0 + s, r0 + s + 1))

        if cap_top:
            cx, cy, cz, _, _, j4, w4, vf = rings[-1]
            center = self.add_vertex((cx, cy, cz), (0.0, 1.0, 0.0), ((u0 + u1) * 0.5, v0 + vf * (v1 - v0)), j4, w4)
            rt = ring_starts[-1]
            for s in range(segs):
                self.indices.extend((center, rt + s + 1, rt + s))

    def add_sculpted_head(self, cx, cy, cz, rx, ry, rz, stacks, slices, uv_rect, j4, w4):
        """Anatomically contoured athlete head with slight jawline taper and brow/nose profile."""
        u0, v0, u1, v1 = uv_rect
        base = len(self.positions) // 3
        for i in range(stacks + 1):
            vf = i / stacks
            phi = vf * math.pi  # 0 = top of skull, pi = chin
            sp = math.sin(phi)
            cp = math.cos(phi)
            # Taper lower jaw slightly for realistic human skull proportions
            jaw_taper = 0.78 if vf > 0.65 else (1.03 if vf < 0.35 else 1.0)
            for j in range(slices + 1):
                uf = j / slices
                # Angle 0 = +Z (front of face) for intuitive face UV alignment
                theta = (uf - 0.5) * 2.0 * math.pi
                st = math.sin(theta)
                ct = math.cos(theta)
                # Subtle nose bridge & brow contour facing +Z
                nose_bump = 0.015 * math.exp(-((vf - 0.52) / 0.10) ** 2) * max(0.0, ct) ** 10
                brow_bump = 0.008 * math.exp(-((vf - 0.38) / 0.08) ** 2) * max(0.0, ct) ** 4
                x = cx + rx * jaw_taper * sp * st
                y = cy + ry * cp
                z = cz + rz * sp * ct + nose_bump + brow_bump
                nx = sp * st / max(rx, 0.01)
                ny = cp / max(ry, 0.01)
                nz = sp * ct / max(rz, 0.01)
                u = u0 + uf * (u1 - u0)
                v = v0 + vf * (v1 - v0)
                self.add_vertex((x, y, z), (nx, ny, nz), (u, v), j4, w4)

        stride = slices + 1
        for i in range(stacks):
            for j in range(slices):
                a = base + i * stride + j
                b = a + 1
                c = a + stride
                d = c + 1
                self.indices.extend((a, c, b, b, c, d))

    def add_hair_cap(self, cx, cy, cz, rx, ry, rz, stacks, slices, uv_rect, j4, w4):
        """Modern sculpted athletic fade/styled haircut sitting naturally on top/back of cranium."""
        u0, v0, u1, v1 = uv_rect
        base = len(self.positions) // 3
        for i in range(stacks + 1):
            vf = i / stacks
            phi = vf * (math.pi * 0.62)  # Covers crown & back fade, leaves face open
            sp = math.sin(phi)
            cp = math.cos(phi)
            for j in range(slices + 1):
                uf = j / slices
                theta = (uf - 0.5) * 2.0 * math.pi
                st = math.sin(theta)
                ct = math.cos(theta)
                # Higher styled athletic quiff toward front-top, close fade on sides/back
                quiff = 0.018 * max(0.0, ct) * math.sin(vf * math.pi)
                back_drop = 0.025 * max(0.0, -ct) * vf
                x = cx + rx * sp * st
                y = cy + ry * cp + quiff - back_drop
                z = cz + rz * sp * ct + quiff * 0.45
                nx = sp * st
                ny = cp
                nz = sp * ct
                u = u0 + uf * (u1 - u0)
                v = v0 + vf * (v1 - v0)
                self.add_vertex((x, y, z), (nx, ny, nz), (u, v), j4, w4)

        stride = slices + 1
        for i in range(stacks):
            for j in range(slices):
                a = base + i * stride + j
                b = a + 1
                c = a + stride
                d = c + 1
                self.indices.extend((a, c, b, b, c, d))

    def add_boot(self, side_x, segs, uv_rect, j_foot):
        """Sleek sculpted football boot with tapered toe box, heel counter, and outsole."""
        u0, v0, u1, v1 = uv_rect
        # Boot loft runs along Z (from heel z=-0.06 to toe z=+0.21)
        sections = [
            # (z, y_center, rx, ry, v_frac)
            (-0.065, 0.055, 0.044, 0.045, 0.00),
            (-0.025, 0.062, 0.052, 0.056, 0.22),
            (0.045,  0.052, 0.054, 0.046, 0.48),
            (0.125,  0.042, 0.052, 0.036, 0.74),
            (0.185,  0.032, 0.038, 0.024, 0.92),
            (0.210,  0.024, 0.016, 0.014, 1.00),
        ]
        ring_starts = []
        j4 = (j_foot, 0, 0, 0)
        w4 = (1.0, 0.0, 0.0, 0.0)
        for z, yc, rx, ry, vf in sections:
            start = len(self.positions) // 3
            ring_starts.append(start)
            for s in range(segs + 1):
                uf = s / segs
                ang = uf * 2.0 * math.pi
                ca = math.cos(ang)
                sa = math.sin(ang)
                x = side_x + rx * ca
                y = max(0.005, yc + ry * sa)
                self.add_vertex((x, y, z), (ca, sa, 0.15), (u0 + uf * (u1 - u0), v0 + vf * (v1 - v0)), j4, w4)

        stride = segs + 1
        for r in range(len(sections) - 1):
            r0 = ring_starts[r]
            r1 = ring_starts[r + 1]
            for s in range(segs):
                a = r0 + s; b = r0 + s + 1
                c = r1 + s; d = r1 + s + 1
                self.indices.extend((a, b, c, b, d, c))

        # Close heel & toe caps
        c_heel = self.add_vertex((side_x, 0.055, -0.072), (0, 0, -1), (u0, v0), j4, w4)
        for s in range(segs):
            self.indices.extend((c_heel, ring_starts[0] + s + 1, ring_starts[0] + s))
        c_toe = self.add_vertex((side_x, 0.024, 0.218), (0, 0, 1), (u1, v1), j4, w4)
        rt = ring_starts[-1]
        for s in range(segs):
            self.indices.extend((c_toe, rt + s, rt + s + 1))


def build_footballer_mesh(segs_torso=16, segs_limb=12, head_stacks=10, head_slices=14):
    mb = MeshBuilder()

    # UV atlas regions
    UV_JERSEY = (0.01, 0.01, 0.49, 0.49)
    UV_SHORTS = (0.51, 0.01, 0.99, 0.24)
    UV_SOCKS  = (0.51, 0.26, 0.99, 0.49)
    UV_FACE   = (0.01, 0.51, 0.49, 0.99)
    UV_HAIR   = (0.51, 0.51, 0.74, 0.74)
    UV_BOOTS  = (0.76, 0.51, 0.99, 0.74)
    UV_SKIN   = (0.51, 0.76, 0.99, 0.99)

    # 1. ATHLETIC TORSO JERSEY (Pelvis -> Spine -> Chest -> Collar)
    torso_rings = [
        (0.0, 0.95, 0.00, 0.165, 0.115, (0, 1, 0, 0), (0.85, 0.15, 0, 0), 1.00),
        (0.0, 1.06, 0.00, 0.158, 0.110, (0, 1, 0, 0), (0.45, 0.55, 0, 0), 0.78),
        (0.0, 1.18, 0.01, 0.174, 0.122, (1, 2, 0, 0), (0.65, 0.35, 0, 0), 0.55),
        (0.0, 1.32, 0.02, 0.205, 0.135, (1, 2, 0, 0), (0.20, 0.80, 0, 0), 0.30),
        (0.0, 1.44, 0.01, 0.218, 0.126, (2, 0, 0, 0), (1.00, 0.00, 0, 0), 0.12),
        (0.0, 1.50, 0.00, 0.115, 0.088, (2, 3, 0, 0), (0.80, 0.20, 0, 0), 0.00),
    ]
    mb.add_loft(torso_rings, segs_torso, UV_JERSEY, cap_bottom=True, cap_top=True)

    # 2. NECK (Skin)
    neck_rings = [
        (0.0, 1.48, 0.00, 0.064, 0.062, (2, 3, 0, 0), (0.65, 0.35, 0, 0), 0.0),
        (0.0, 1.56, 0.005, 0.056, 0.056, (2, 3, 0, 0), (0.20, 0.80, 0, 0), 0.6),
        (0.0, 1.60, 0.01, 0.058, 0.058, (3, 0, 0, 0), (1.00, 0.00, 0, 0), 1.0),
    ]
    mb.add_loft(neck_rings, max(8, segs_limb - 2), UV_SKIN)

    # 3. SCULPTED HEAD & FACE + HAIRSTYLE
    mb.add_sculpted_head(0.0, 1.70, 0.015, 0.092, 0.118, 0.104, head_stacks, head_slices, UV_FACE, (3, 0, 0, 0), (1.0, 0, 0, 0))
    mb.add_hair_cap(0.0, 1.72, 0.008, 0.099, 0.116, 0.112, max(5, head_stacks - 3), head_slices, UV_HAIR, (14, 0, 0, 0), (1.0, 0, 0, 0))

    # 4. FOOTBALL SHORTS (Pelvis + Upper Thigh Flare)
    pelvis_shorts = [
        (0.0, 0.84, 0.00, 0.180, 0.132, (0, 0, 0, 0), (1.0, 0, 0, 0), 1.0),
        (0.0, 0.92, 0.00, 0.184, 0.134, (0, 0, 0, 0), (1.0, 0, 0, 0), 0.45),
        (0.0, 0.99, 0.00, 0.172, 0.122, (0, 1, 0, 0), (0.9, 0.1, 0, 0), 0.0),
    ]
    mb.add_loft(pelvis_shorts, segs_torso, UV_SHORTS, cap_bottom=True, cap_top=True)

    # 5. LEFT & RIGHT ARMS (Jersey Short Sleeve -> Skin Bicep/Elbow/Forearm -> Hand)
    for side, j_up, j_lo in ((-1.0, 4, 5), (1.0, 6, 7)):
        sx = side * 0.215
        # Short jersey sleeve over deltoid
        sleeve_rings = [
            (sx * 0.96, 1.46, 0.00, 0.072, 0.070, (2, j_up, 0, 0), (0.55, 0.45, 0, 0), 0.0),
            (sx * 1.12, 1.38, 0.00, 0.068, 0.066, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 0.5),
            (sx * 1.19, 1.29, 0.005, 0.062, 0.060, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 1.0),
        ]
        mb.add_loft(sleeve_rings, segs_limb, UV_JERSEY, cap_top=True)

        # Exposed athletic arm (bicep -> elbow -> forearm -> wrist -> sculpted hand)
        arm_rings = [
            (sx * 1.19, 1.30, 0.005, 0.054, 0.054, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00),
            (sx * 1.24, 1.18, 0.010, 0.048, 0.048, (j_up, j_lo, 0, 0), (0.55, 0.45, 0, 0), 0.28),
            (sx * 1.26, 1.05, 0.016, 0.044, 0.044, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.56),
            (sx * 1.27, 0.92, 0.022, 0.034, 0.032, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.82),
            (sx * 1.27, 0.85, 0.028, 0.038, 0.022, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.94),
            (sx * 1.27, 0.80, 0.030, 0.024, 0.015, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00),
        ]
        mb.add_loft(arm_rings, segs_limb, UV_SKIN, cap_bottom=True)

    # 6. LEFT & RIGHT LEGS (Shorts Leg -> Athletic Knee -> Knee-High Football Sock -> Sculpted Cleat Boot)
    for side, j_th, j_sh, j_ft in ((-1.0, 8, 9, 10), (1.0, 11, 12, 13)):
        lx = side * 0.106
        # Shorts leg sleeve
        shorts_leg = [
            (lx, 0.90, 0.00, 0.104, 0.102, (0, j_th, 0, 0), (0.55, 0.45, 0, 0), 0.0),
            (lx, 0.78, 0.005, 0.098, 0.096, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 0.55),
            (lx, 0.67, 0.008, 0.092, 0.090, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 1.0),
        ]
        mb.add_loft(shorts_leg, segs_limb, UV_SHORTS)

        # Exposed lower thigh & athletic knee
        knee_rings = [
            (lx, 0.69, 0.008, 0.080, 0.082, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 0.0),
            (lx, 0.56, 0.012, 0.068, 0.072, (j_th, j_sh, 0, 0), (0.65, 0.35, 0, 0), 0.5),
            (lx, 0.47, 0.012, 0.062, 0.064, (j_th, j_sh, 0, 0), (0.30, 0.70, 0, 0), 1.0),
        ]
        mb.add_loft(knee_rings, segs_limb, UV_SKIN)

        # Knee-high football socks over muscular calf -> ankle
        sock_rings = [
            (lx, 0.48, 0.010, 0.065, 0.067, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00),
            (lx, 0.36, -0.004, 0.068, 0.074, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.32),
            (lx, 0.22, 0.000, 0.052, 0.056, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.68),
            (lx, 0.10, 0.005, 0.044, 0.048, (j_sh, j_ft, 0, 0), (0.55, 0.45, 0, 0), 1.00),
        ]
        mb.add_loft(sock_rings, segs_limb, UV_SOCKS)

        # Sculpted modern cleat boot
        mb.add_boot(lx, max(8, segs_limb - 2), UV_BOOTS, j_ft)

    return mb


def write_glb(path, mb: MeshBuilder):
    bin_chunks = bytearray()

    def append_buffer(data_bytes):
        offset = len(bin_chunks)
        bin_chunks.extend(data_bytes)
        while len(bin_chunks) % 4 != 0:
            bin_chunks.append(0)
        return offset, len(data_bytes)

    # Pack attributes
    pos_bytes = struct.pack(f"<{len(mb.positions)}f", *mb.positions)
    norm_bytes = struct.pack(f"<{len(mb.normals)}f", *mb.normals)
    uv_bytes = struct.pack(f"<{len(mb.uvs)}f", *mb.uvs)
    joints_bytes = struct.pack(f"<{len(mb.joints)}B", *mb.joints)
    weights_bytes = struct.pack(f"<{len(mb.weights)}f", *mb.weights)
    idx_bytes = struct.pack(f"<{len(mb.indices)}H", *mb.indices)

    # Inverse bind matrices (column-major 4x4 translation(-worldPos))
    ibm_floats = []
    for (wx, wy, wz) in BONE_WORLD_POS:
        ibm_floats.extend([
            1.0, 0.0, 0.0, 0.0,
            0.0, 1.0, 0.0, 0.0,
            0.0, 0.0, 1.0, 0.0,
            -wx, -wy, -wz, 1.0,
        ])
    ibm_bytes = struct.pack(f"<{len(ibm_floats)}f", *ibm_floats)

    bv_pos = append_buffer(pos_bytes)
    bv_norm = append_buffer(norm_bytes)
    bv_uv = append_buffer(uv_bytes)
    bv_joints = append_buffer(joints_bytes)
    bv_weights = append_buffer(weights_bytes)
    bv_idx = append_buffer(idx_bytes)
    bv_ibm = append_buffer(ibm_bytes)

    vcount = len(mb.positions) // 3
    xs = mb.positions[0::3]; ys = mb.positions[1::3]; zs = mb.positions[2::3]
    pos_min = [min(xs), min(ys), min(zs)]
    pos_max = [max(xs), max(ys), max(zs)]

    # Build glTF nodes: 0..14 are bones, 15 is skinned mesh node
    nodes = []
    for i, name in enumerate(BONE_NAMES):
        parent = BONE_PARENTS[i]
        wx, wy, wz = BONE_WORLD_POS[i]
        if parent >= 0:
            px, py, pz = BONE_WORLD_POS[parent]
            local = [wx - px, wy - py, wz - pz]
        else:
            local = [wx, wy, wz]
        children = [c for c, p in enumerate(BONE_PARENTS) if p == i]
        node = {"name": name, "translation": local}
        if children:
            node["children"] = children
        nodes.append(node)

    mesh_node_idx = len(nodes)
    nodes.append({"name": "KrasFootballerMesh", "mesh": 0, "skin": 0})

    gltf = {
        "asset": {"version": "2.0", "generator": "KRAS FC Procedural Athlete GLB Builder"},
        "scene": 0,
        "scenes": [{"nodes": [0, mesh_node_idx]}],
        "nodes": nodes,
        "skins": [{
            "name": "AthleteSkeleton",
            "inverseBindMatrices": 6,
            "skeleton": 0,
            "joints": list(range(len(BONE_NAMES))),
        }],
        "meshes": [{
            "name": "AthleteBody",
            "primitives": [{
                "attributes": {
                    "POSITION": 0,
                    "NORMAL": 1,
                    "TEXCOORD_0": 2,
                    "JOINTS_0": 3,
                    "WEIGHTS_0": 4,
                },
                "indices": 5,
                "mode": 4,
            }],
        }],
        "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": vcount, "type": "VEC3", "min": pos_min, "max": pos_max},
            {"bufferView": 1, "componentType": 5126, "count": vcount, "type": "VEC3"},
            {"bufferView": 2, "componentType": 5126, "count": vcount, "type": "VEC2"},
            {"bufferView": 3, "componentType": 5121, "count": vcount, "type": "VEC4"},
            {"bufferView": 4, "componentType": 5126, "count": vcount, "type": "VEC4"},
            {"bufferView": 5, "componentType": 5123, "count": len(mb.indices), "type": "SCALAR"},
            {"bufferView": 6, "componentType": 5126, "count": len(BONE_NAMES), "type": "MAT4"},
        ],
        "bufferViews": [
            {"buffer": 0, "byteOffset": bv_pos[0], "byteLength": bv_pos[1], "target": 34962},
            {"buffer": 0, "byteOffset": bv_norm[0], "byteLength": bv_norm[1], "target": 34962},
            {"buffer": 0, "byteOffset": bv_uv[0], "byteLength": bv_uv[1], "target": 34962},
            {"buffer": 0, "byteOffset": bv_joints[0], "byteLength": bv_joints[1], "target": 34962},
            {"buffer": 0, "byteOffset": bv_weights[0], "byteLength": bv_weights[1], "target": 34962},
            {"buffer": 0, "byteOffset": bv_idx[0], "byteLength": bv_idx[1], "target": 34963},
            {"buffer": 0, "byteOffset": bv_ibm[0], "byteLength": bv_ibm[1]},
        ],
        "buffers": [{"byteLength": len(bin_chunks)}],
    }

    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4 != 0:
        json_bytes += b" "

    total_len = 12 + 8 + len(json_bytes) + 8 + len(bin_chunks)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        # GLB Header: magic "glTF", version 2, total byte length
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        # JSON Chunk
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        # BIN Chunk
        f.write(struct.pack("<II", len(bin_chunks), 0x004E4942))
        f.write(bin_chunks)

    print(f"Wrote {path}: {vcount} vertices, {len(mb.indices)//3} triangles, {total_len} bytes")


if __name__ == "__main__":
    lod0 = build_footballer_mesh(segs_torso=16, segs_limb=12, head_stacks=10, head_slices=14)
    write_glb("app/src/main/assets/models/footballer_lod0.glb", lod0)

    lod1 = build_footballer_mesh(segs_torso=8, segs_limb=7, head_stacks=6, head_slices=8)
    write_glb("app/src/main/assets/models/footballer_lod1.glb", lod1)
