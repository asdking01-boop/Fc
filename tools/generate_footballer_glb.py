#!/usr/bin/env python3
"""
Generates high-detail, spec-compliant binary glTF 2.0 (.glb) rigged 3D human football player models
with realistic human proportions (1.82m athlete), sculpted facial anatomy (cheekbones, brow, nose,
jawline, ears), realistic jersey with collar & sleeve cuffs, tailored football shorts, muscular
legs & kneecaps, ribbed knee-high socks with cuff, streamlined football boots with cleat studs,
anatomical hands, 15-bone humanoid skeleton, area-weighted smooth vertex normals, inverse bind
matrices, and smooth multi-bone linear-blend skinning weights (JOINTS_0 / WEIGHTS_0).

Outputs:
  - app/src/main/assets/models/footballer_lod0.glb  (High-detail Ultra/High athlete, ~4,800 tris)
  - app/src/main/assets/models/footballer_lod1.glb  (Optimized distant LOD, ~1,600 tris)

UV Atlas Layout (1024x1024 player texture atlas per team/variant):
  - Jersey (torso + sleeves):    u in [0.00, 0.50], v in [0.00, 0.50]
  - Shorts:                      u in [0.50, 1.00], v in [0.00, 0.25]
  - Socks:                       u in [0.50, 1.00], v in [0.25, 0.50]
  - Face & Ears:                 u in [0.00, 0.50], v in [0.50, 1.00]
  - Hair:                        u in [0.50, 0.75], v in [0.50, 0.75]
  - Football Boots & Studs:      u in [0.75, 1.00], v in [0.50, 0.75]
  - Skin Limbs / GK Gloves:      u in [0.50, 1.00], v in [0.75, 1.00]
    (Hands occupy u in [0.75, 1.00], v in [0.88, 1.00] so GK atlases render padded gloves!)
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
    "HairCap",      # 14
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

# Realistic 1.82m professional footballer joint coordinates (facing +Z in model space)
BONE_WORLD_POS = [
    (0.00, 0.96, 0.00),   # 0 Pelvis
    (0.00, 1.15, 0.00),   # 1 Spine
    (0.00, 1.39, 0.00),   # 2 Chest
    (0.00, 1.57, 0.01),   # 3 Head
    (-0.215, 1.44, 0.00), # 4 L_UpperArm
    (-0.265, 1.16, 0.01), # 5 L_Forearm
    (0.215, 1.44, 0.00),  # 6 R_UpperArm
    (0.265, 1.16, 0.01),  # 7 R_Forearm
    (-0.102, 0.92, 0.00), # 8 L_Thigh
    (-0.106, 0.50, 0.01), # 9 L_Shin
    (-0.106, 0.08, 0.02), # 10 L_Foot
    (0.102, 0.92, 0.00),  # 11 R_Thigh
    (0.106, 0.50, 0.01),  # 12 R_Shin
    (0.106, 0.08, 0.02),  # 13 R_Foot
    (0.00, 1.71, -0.01),  # 14 HairCap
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
        self.normals.extend(norm)
        self.uvs.extend(uv)
        self.joints.extend(j4)
        ws = sum(w4)
        if ws > 1e-6:
            w4 = tuple(w / ws for w in w4)
        else:
            w4 = (1.0, 0.0, 0.0, 0.0)
        self.weights.extend(w4)
        return idx

    def recompute_smooth_normals(self):
        """Recomputes area-weighted smooth vertex normals from actual triangles for realistic organic lighting."""
        vcount = len(self.positions) // 3
        accum = [0.0] * (vcount * 3)
        pos = self.positions
        idx = self.indices

        for t in range(0, len(idx), 3):
            i0, i1, i2 = idx[t], idx[t + 1], idx[t + 2]
            x0, y0, z0 = pos[i0 * 3], pos[i0 * 3 + 1], pos[i0 * 3 + 2]
            x1, y1, z1 = pos[i1 * 3], pos[i1 * 3 + 1], pos[i1 * 3 + 2]
            x2, y2, z2 = pos[i2 * 3], pos[i2 * 3 + 1], pos[i2 * 3 + 2]
            ux, uy, uz = x1 - x0, y1 - y0, z1 - z0
            vx, vy, vz = x2 - x0, y2 - y0, z2 - z0
            # Cross product magnitude is proportional to 2 * triangle area
            nx = uy * vz - uz * vy
            ny = uz * vx - ux * vz
            nz = ux * vy - uy * vx
            for vi in (i0, i1, i2):
                accum[vi * 3] += nx
                accum[vi * 3 + 1] += ny
                accum[vi * 3 + 2] += nz

        for i in range(vcount):
            nx, ny, nz = accum[i * 3], accum[i * 3 + 1], accum[i * 3 + 2]
            length = math.sqrt(nx * nx + ny * ny + nz * nz)
            if length > 1e-7:
                self.normals[i * 3] = nx / length
                self.normals[i * 3 + 1] = ny / length
                self.normals[i * 3 + 2] = nz / length
            else:
                self.normals[i * 3] = 0.0
                self.normals[i * 3 + 1] = 1.0
                self.normals[i * 3 + 2] = 0.0

    def add_loft(self, rings, segs, uv_rect, cap_bottom=False, cap_top=False, contour_fn=None):
        """
        Lofts a smooth anatomical tube through cross-section rings with optional angular contour modulation.
        Each ring: (cx, cy, cz, rx, rz, j4, w4, v_frac)
        """
        u0, v0, u1, v1 = uv_rect
        ring_starts = []

        for r_idx, (cx, cy, cz, rx, rz, j4, w4, v_frac) in enumerate(rings):
            start = len(self.positions) // 3
            ring_starts.append(start)
            for s in range(segs + 1):
                u_frac = s / segs
                # Start at -Z so u=0.5 aligns cleanly with +Z (front chest/shins)
                ang = (u_frac - 0.5) * 2.0 * math.pi
                sa = math.sin(ang)
                ca = math.cos(ang)
                rad_mod = contour_fn(r_idx, ang, v_frac) if contour_fn else 1.0
                x = cx + rx * rad_mod * sa
                z = cz + rz * rad_mod * ca
                u = u0 + u_frac * (u1 - u0)
                v = v0 + v_frac * (v1 - v0)
                self.add_vertex((x, cy, z), (sa, 0.0, ca), (u, v), j4, w4)

        for r in range(len(rings) - 1):
            r0 = ring_starts[r]
            r1 = ring_starts[r + 1]
            for s in range(segs):
                a = r0 + s
                b = r0 + s + 1
                c = r1 + s
                d = r1 + s + 1
                self.indices.extend((a, b, c, b, d, c))

        if cap_bottom:
            cx, cy, cz, _, _, j4, w4, vf = rings[0]
            center = self.add_vertex((cx, cy, cz), (0.0, -1.0, 0.0), ((u0 + u1) * 0.5, v0 + vf * (v1 - v0)), j4, w4)
            r0 = ring_starts[0]
            for s in range(segs):
                self.indices.extend((center, r0 + s + 1, r0 + s))

        if cap_top:
            cx, cy, cz, _, _, j4, w4, vf = rings[-1]
            center = self.add_vertex((cx, cy, cz), (0.0, 1.0, 0.0), ((u0 + u1) * 0.5, v0 + vf * (v1 - v0)), j4, w4)
            rt = ring_starts[-1]
            for s in range(segs):
                self.indices.extend((center, rt + s, rt + s + 1))

    def add_sculpted_head(self, cx, cy, cz, rx, ry, rz, stacks, slices, uv_rect, j4, w4):
        """Anatomically sculpted human footballer head with cheekbones, eye sockets, nose, lips, chin & ears."""
        u0, v0, u1, v1 = uv_rect
        base = len(self.positions) // 3
        for i in range(stacks + 1):
            vf = i / stacks
            phi = vf * math.pi  # 0 = crown, 1 = chin
            sp = math.sin(phi)
            cp = math.cos(phi)

            # Cranial & jawline taper
            if vf < 0.30:
                jaw_x = 1.02
            elif vf < 0.58:
                jaw_x = 1.00 - (vf - 0.30) * 0.14
            else:
                jaw_x = 0.96 - ((vf - 0.58) / 0.42) * 0.34

            for j in range(slices + 1):
                uf = j / slices
                # theta = 0 -> +Z (center of face)
                theta = (uf - 0.5) * 2.0 * math.pi
                st = math.sin(theta)
                ct = math.cos(theta)
                front = max(0.0, ct)

                # Sculpted facial landmarks
                brow = 0.0085 * math.exp(-((vf - 0.37) / 0.065) ** 2) * (front ** 3)
                # Subtle recessed eye sockets at left/right of nose bridge
                eye_l = -0.0075 * math.exp(-((vf - 0.45) / 0.05) ** 2) * math.exp(-((theta + 0.36) / 0.18) ** 2)
                eye_r = -0.0075 * math.exp(-((vf - 0.45) / 0.05) ** 2) * math.exp(-((theta - 0.36) / 0.18) ** 2)
                # Nose bridge + sculpted nose tip
                nose_bridge = 0.011 * math.exp(-((vf - 0.50) / 0.085) ** 2) * (front ** 14)
                nose_tip = 0.014 * math.exp(-((vf - 0.56) / 0.045) ** 2) * (front ** 18)
                # Cheekbones
                cheek_l = 0.0065 * math.exp(-((vf - 0.54) / 0.07) ** 2) * math.exp(-((theta + 0.58) / 0.22) ** 2)
                cheek_r = 0.0065 * math.exp(-((vf - 0.54) / 0.07) ** 2) * math.exp(-((theta - 0.58) / 0.22) ** 2)
                # Lips & chin prominence
                lips = 0.006 * math.exp(-((vf - 0.67) / 0.045) ** 2) * (front ** 8)
                chin = 0.009 * math.exp(-((vf - 0.84) / 0.08) ** 2) * (front ** 5)
                # Back skull occiput fullness
                occiput = 0.010 * math.exp(-((vf - 0.42) / 0.18) ** 2) * (max(0.0, -ct) ** 2)

                z_sculpt = brow + eye_l + eye_r + nose_bridge + nose_tip + lips + chin - occiput
                x_sculpt = cheek_r - cheek_l

                x = cx + rx * jaw_x * sp * st + x_sculpt
                y = cy + ry * cp
                z = cz + rz * sp * ct + z_sculpt
                u = u0 + uf * (u1 - u0)
                v = v0 + vf * (v1 - v0)
                self.add_vertex((x, y, z), (sp * st, cp, sp * ct), (u, v), j4, w4)

        stride = slices + 1
        for i in range(stacks):
            for j in range(slices):
                a = base + i * stride + j
                b = a + 1
                c = a + stride
                d = c + 1
                self.indices.extend((a, c, b, b, c, d))

        # Sculpted athletic ears on left & right temples
        ear_segs = max(6, slices // 3)
        for side in (-1.0, 1.0):
            ex = cx + side * (rx * 0.94)
            ear_rings = [
                (ex, cy - 0.028, cz - 0.012, 0.010, 0.014, j4, w4, 0.62),
                (ex + side * 0.008, cy - 0.005, cz - 0.016, 0.014, 0.022, j4, w4, 0.54),
                (ex + side * 0.006, cy + 0.022, cz - 0.014, 0.011, 0.018, j4, w4, 0.46),
                (ex, cy + 0.032, cz - 0.010, 0.004, 0.006, j4, w4, 0.42),
            ]
            # Place ears in neutral skin corner of face UV
            ear_uv = (u0 + 0.12 * (u1 - u0), v0 + 0.40 * (v1 - v0), u0 + 0.22 * (u1 - u0), v0 + 0.60 * (v1 - v0))
            self.add_loft(ear_rings, ear_segs, ear_uv, cap_bottom=True, cap_top=True)

    def add_hair_cap(self, cx, cy, cz, rx, ry, rz, stacks, slices, uv_rect, j4, w4):
        """Modern sculpted athletic textured fade hairstyle sitting cleanly on cranium."""
        u0, v0, u1, v1 = uv_rect
        base = len(self.positions) // 3
        for i in range(stacks + 1):
            vf = i / stacks
            phi = vf * (math.pi * 0.60)
            sp = math.sin(phi)
            cp = math.cos(phi)
            for j in range(slices + 1):
                uf = j / slices
                theta = (uf - 0.5) * 2.0 * math.pi
                st = math.sin(theta)
                ct = math.cos(theta)
                # Textured top volume + athletic front wave + crisp tapered back fade
                wave = 0.004 * math.sin(theta * 7.0 + vf * 4.0) * (1.0 - vf * 0.5)
                quiff = 0.020 * max(0.0, ct) * math.sin(vf * math.pi)
                back_drop = 0.028 * max(0.0, -ct) * vf
                x = cx + (rx + wave) * sp * st
                y = cy + (ry + wave) * cp + quiff - back_drop
                z = cz + (rz + wave) * sp * ct + quiff * 0.42
                u = u0 + uf * (u1 - u0)
                v = v0 + vf * (v1 - v0)
                self.add_vertex((x, y, z), (sp * st, cp, sp * ct), (u, v), j4, w4)

        stride = slices + 1
        for i in range(stacks):
            for j in range(slices):
                a = base + i * stride + j
                b = a + 1
                c = a + stride
                d = c + 1
                self.indices.extend((a, c, b, b, c, d))

    def add_boot(self, side_x, segs, uv_rect, j_foot, include_studs=True):
        """Streamlined modern speed football boot with sculpted ankle collar, instep, toe box & cleat studs."""
        u0, v0, u1, v1 = uv_rect
        sections = [
            (-0.072, 0.058, 0.041, 0.044, 0.00),
            (-0.036, 0.064, 0.049, 0.054, 0.18),
            (0.015,  0.058, 0.051, 0.048, 0.38),
            (0.075,  0.049, 0.052, 0.040, 0.58),
            (0.135,  0.040, 0.048, 0.031, 0.78),
            (0.182,  0.032, 0.037, 0.023, 0.92),
            (0.208,  0.025, 0.018, 0.014, 1.00),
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
                # Flat athletic soleplate at y >= 0.014 above cleat studs
                y = max(0.014, yc + ry * sa)
                self.add_vertex((x, y, z), (ca, sa, 0.15), (u0 + uf * (u1 - u0), v0 + vf * (v1 - v0)), j4, w4)

        for r in range(len(sections) - 1):
            r0 = ring_starts[r]
            r1 = ring_starts[r + 1]
            for s in range(segs):
                a = r0 + s; b = r0 + s + 1
                c = r1 + s; d = r1 + s + 1
                self.indices.extend((a, b, c, b, d, c))

        c_heel = self.add_vertex((side_x, 0.056, -0.078), (0, 0, -1), (u0, v0), j4, w4)
        for s in range(segs):
            self.indices.extend((c_heel, ring_starts[0] + s + 1, ring_starts[0] + s))
        c_toe = self.add_vertex((side_x, 0.025, 0.216), (0, 0, 1), (u1, v1), j4, w4)
        rt = ring_starts[-1]
        for s in range(segs):
            self.indices.extend((c_toe, rt + s, rt + s + 1))

        # 6 sculpted football boot cleat studs on the outsole (visible during kicks, tackles & close replays!)
        if include_studs:
            stud_coords = [
                (-0.026, -0.032), (0.026, -0.032),
                (-0.030,  0.070), (0.030,  0.070),
                (-0.022,  0.145), (0.022,  0.145),
            ]
            stud_uv = (u0 + 0.02, v0 + 0.02, u0 + 0.12, v0 + 0.12)
            for sx_off, sz in stud_coords:
                stud_rings = [
                    (side_x + sx_off, 0.000, sz, 0.006, 0.006, j4, w4, 0.0),
                    (side_x + sx_off, 0.016, sz, 0.009, 0.009, j4, w4, 1.0),
                ]
                self.add_loft(stud_rings, 5, stud_uv, cap_bottom=True)


def build_footballer_mesh(segs_torso=22, segs_limb=16, head_stacks=14, head_slices=20, include_studs=True):
    mb = MeshBuilder()

    # UV atlas regions (1024x1024 player atlas)
    UV_JERSEY = (0.008, 0.008, 0.492, 0.492)
    UV_SHORTS = (0.508, 0.008, 0.992, 0.242)
    UV_SOCKS  = (0.508, 0.258, 0.992, 0.492)
    UV_FACE   = (0.008, 0.508, 0.492, 0.992)
    UV_HAIR   = (0.508, 0.508, 0.742, 0.742)
    UV_BOOTS  = (0.758, 0.508, 0.992, 0.742)
    UV_SKIN   = (0.508, 0.758, 0.742, 0.992)
    UV_HAND   = (0.758, 0.758, 0.992, 0.992)  # Separate hand/glove UV island for GK latex gloves!

    # 1. ATHLETIC TORSO JERSEY (Natural pectoral, lats, tapered waist, jersey hem drape & V-neck collar)
    def torso_contour(r_idx, ang, v_frac):
        # Broaden pectorals & shoulder blades at upper chest, subtle athletic abs contour
        ca = math.cos(ang)
        sa = abs(math.sin(ang))
        chest_mod = 1.0 + 0.07 * max(0.0, ca) * math.exp(-((v_frac - 0.28) / 0.16) ** 2)
        lat_mod = 1.0 + 0.06 * sa * math.exp(-((v_frac - 0.22) / 0.18) ** 2)
        return chest_mod * lat_mod

    torso_rings = [
        (0.0, 0.93, 0.00, 0.172, 0.120, (0, 1, 0, 0), (0.88, 0.12, 0, 0), 1.00), # Draped jersey bottom hem
        (0.0, 0.99, 0.00, 0.160, 0.112, (0, 1, 0, 0), (0.65, 0.35, 0, 0), 0.88), # Athletic waist
        (0.0, 1.08, 0.00, 0.158, 0.112, (0, 1, 0, 0), (0.35, 0.65, 0, 0), 0.72),
        (0.0, 1.19, 0.01, 0.176, 0.124, (1, 2, 0, 0), (0.55, 0.45, 0, 0), 0.52), # Ribcage
        (0.0, 1.31, 0.018, 0.206, 0.136, (1, 2, 0, 0), (0.18, 0.82, 0, 0), 0.30), # Pectorals
        (0.0, 1.42, 0.010, 0.220, 0.128, (2, 0, 0, 0), (1.00, 0.00, 0, 0), 0.14), # Broad shoulders
        (0.0, 1.48, 0.002, 0.146, 0.100, (2, 3, 0, 0), (0.85, 0.15, 0, 0), 0.05), # Trapezius
        (0.0, 1.515, 0.00, 0.092, 0.082, (2, 3, 0, 0), (0.70, 0.30, 0, 0), 0.00), # Sculpted collar rim
    ]
    mb.add_loft(torso_rings, segs_torso, UV_JERSEY, cap_bottom=True, cap_top=True, contour_fn=torso_contour)

    # 2. SCULPTED ATHLETIC NECK
    neck_rings = [
        (0.0, 1.48, 0.000, 0.066, 0.064, (2, 3, 0, 0), (0.65, 0.35, 0, 0), 0.00),
        (0.0, 1.54, 0.004, 0.057, 0.056, (2, 3, 0, 0), (0.28, 0.72, 0, 0), 0.50),
        (0.0, 1.60, 0.009, 0.059, 0.058, (3, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00),
    ]
    mb.add_loft(neck_rings, max(10, segs_limb - 2), UV_SKIN)

    # 3. HIGH-DETAIL SCULPTED HEAD, FACE, EARS & MODERN ATHLETIC HAIRSTYLE
    mb.add_sculpted_head(0.0, 1.705, 0.014, 0.090, 0.118, 0.104, head_stacks, head_slices, UV_FACE, (3, 0, 0, 0), (1.0, 0, 0, 0))
    mb.add_hair_cap(0.0, 1.725, 0.007, 0.097, 0.117, 0.111, max(7, head_stacks - 4), head_slices, UV_HAIR, (14, 0, 0, 0), (1.0, 0, 0, 0))

    # 4. TAILORED FOOTBALL SHORTS (Pelvis + Athletic Glutes)
    pelvis_shorts = [
        (0.0, 0.83, -0.004, 0.180, 0.134, (0, 0, 0, 0), (1.0, 0, 0, 0), 1.00),
        (0.0, 0.89, -0.008, 0.186, 0.138, (0, 0, 0, 0), (1.0, 0, 0, 0), 0.55),
        (0.0, 0.95, -0.002, 0.178, 0.128, (0, 1, 0, 0), (0.90, 0.10, 0, 0), 0.18),
        (0.0, 0.99,  0.000, 0.166, 0.118, (0, 1, 0, 0), (0.85, 0.15, 0, 0), 0.00),
    ]
    mb.add_loft(pelvis_shorts, segs_torso, UV_SHORTS, cap_bottom=True, cap_top=True)

    # 5. LEFT & RIGHT ARMS (Jersey Short Sleeve -> Bicep -> Elbow -> Forearm -> Sculpted Hand / GK Glove)
    for side, j_up, j_lo in ((-1.0, 4, 5), (1.0, 6, 7)):
        sx = side * 0.212
        sleeve_rings = [
            (sx * 0.92, 1.46, 0.000, 0.074, 0.072, (2, j_up, 0, 0), (0.58, 0.42, 0, 0), 0.00),
            (sx * 1.07, 1.40, 0.000, 0.071, 0.068, (2, j_up, 0, 0), (0.20, 0.80, 0, 0), 0.35),
            (sx * 1.16, 1.33, 0.004, 0.065, 0.063, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 0.78),
            (sx * 1.19, 1.28, 0.006, 0.063, 0.061, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00), # Crisp sleeve cuff
        ]
        mb.add_loft(sleeve_rings, segs_limb, UV_JERSEY, cap_top=True)

        arm_rings = [
            (sx * 1.18, 1.30, 0.005, 0.055, 0.055, (j_up, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00),
            (sx * 1.22, 1.23, 0.007, 0.053, 0.054, (j_up, j_lo, 0, 0), (0.78, 0.22, 0, 0), 0.25), # Bicep peak
            (sx * 1.24, 1.16, 0.008, 0.045, 0.046, (j_up, j_lo, 0, 0), (0.48, 0.52, 0, 0), 0.50), # Elbow
            (sx * 1.26, 1.07, 0.015, 0.046, 0.045, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.75),   # Forearm muscle
            (sx * 1.27, 0.94, 0.022, 0.032, 0.030, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00),   # Wrist
        ]
        mb.add_loft(arm_rings, segs_limb, UV_SKIN)

        # Sculpted Hand (or GK padded glove via UV_HAND island!)
        hand_rings = [
            (sx * 1.27, 0.95, 0.022, 0.033, 0.030, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00),
            (sx * 1.27, 0.89, 0.026, 0.025, 0.042, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.42), # Palm + thumb contour
            (sx * 1.27, 0.83, 0.030, 0.020, 0.036, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 0.78), # Fingers
            (sx * 1.27, 0.79, 0.031, 0.012, 0.022, (j_lo, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00), # Fingertips
        ]
        mb.add_loft(hand_rings, max(8, segs_limb - 4), UV_HAND, cap_bottom=True, cap_top=True)

    # 6. LEFT & RIGHT LEGS (Tailored Shorts -> Muscular Quad/Knee -> Ribbed Sock w/ Cuff -> Football Boot w/ Studs)
    for side, j_th, j_sh, j_ft in ((-1.0, 8, 9, 10), (1.0, 11, 12, 13)):
        lx = side * 0.104
        shorts_leg = [
            (lx, 0.90, 0.000, 0.104, 0.103, (0, j_th, 0, 0), (0.55, 0.45, 0, 0), 0.00),
            (lx, 0.81, 0.004, 0.100, 0.098, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 0.42),
            (lx, 0.72, 0.008, 0.094, 0.092, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 0.82),
            (lx, 0.67, 0.009, 0.093, 0.091, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 1.00), # Clean shorts hem
        ]
        mb.add_loft(shorts_leg, segs_limb, UV_SHORTS, cap_bottom=True)

        # Exposed lower quad & sculpted kneecap
        knee_rings = [
            (lx, 0.69, 0.008, 0.081, 0.084, (j_th, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00),
            (lx, 0.60, 0.010, 0.073, 0.076, (j_th, j_sh, 0, 0), (0.78, 0.22, 0, 0), 0.38),
            (lx, 0.52, 0.015, 0.064, 0.068, (j_th, j_sh, 0, 0), (0.50, 0.50, 0, 0), 0.72), # Patella bulge
            (lx, 0.46, 0.011, 0.060, 0.063, (j_th, j_sh, 0, 0), (0.20, 0.80, 0, 0), 1.00),
        ]
        mb.add_loft(knee_rings, segs_limb, UV_SKIN)

        # Ribbed knee-high football sock with fold-over cuff, shin guard front & muscular gastrocnemius calf
        sock_rings = [
            (lx, 0.485, 0.010, 0.066, 0.068, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.00), # Sock cuff ridge
            (lx, 0.455, 0.008, 0.064, 0.066, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.10),
            (lx, 0.365, -0.006, 0.068, 0.075, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.36), # Muscular calf
            (lx, 0.245, 0.002, 0.055, 0.060, (j_sh, 0, 0, 0), (1.00, 0.00, 0, 0), 0.68),  # Shin guard taper
            (lx, 0.140, 0.004, 0.044, 0.047, (j_sh, j_ft, 0, 0), (0.72, 0.28, 0, 0), 0.90), # Achilles/ankle
            (lx, 0.085, 0.005, 0.043, 0.046, (j_sh, j_ft, 0, 0), (0.35, 0.65, 0, 0), 1.00),
        ]
        mb.add_loft(sock_rings, segs_limb, UV_SOCKS, cap_top=True)

        # Streamlined football boot with cleat studs
        mb.add_boot(lx, max(10, segs_limb - 2), UV_BOOTS, j_ft, include_studs=include_studs)

    mb.recompute_smooth_normals()
    return mb


def write_glb(path, mb: MeshBuilder):
    bin_chunks = bytearray()

    def append_buffer(data_bytes):
        offset = len(bin_chunks)
        bin_chunks.extend(data_bytes)
        while len(bin_chunks) % 4 != 0:
            bin_chunks.append(0)
        return offset, len(data_bytes)

    pos_bytes = struct.pack(f"<{len(mb.positions)}f", *mb.positions)
    norm_bytes = struct.pack(f"<{len(mb.normals)}f", *mb.normals)
    uv_bytes = struct.pack(f"<{len(mb.uvs)}f", *mb.uvs)
    joints_bytes = struct.pack(f"<{len(mb.joints)}B", *mb.joints)
    weights_bytes = struct.pack(f"<{len(mb.weights)}f", *mb.weights)
    idx_bytes = struct.pack(f"<{len(mb.indices)}H", *mb.indices)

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
        "asset": {"version": "2.0", "generator": "KRAS FC High-Detail Athlete GLB Builder v2"},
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
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        f.write(struct.pack("<II", len(bin_chunks), 0x004E4942))
        f.write(bin_chunks)

    print(f"Wrote {path}: {vcount} vertices, {len(mb.indices)//3} triangles, {total_len} bytes")


if __name__ == "__main__":
    lod0 = build_footballer_mesh(segs_torso=22, segs_limb=16, head_stacks=14, head_slices=20, include_studs=True)
    write_glb("app/src/main/assets/models/footballer_lod0.glb", lod0)

    lod1 = build_footballer_mesh(segs_torso=12, segs_limb=9, head_stacks=8, head_slices=10, include_studs=False)
    write_glb("app/src/main/assets/models/footballer_lod1.glb", lod1)
