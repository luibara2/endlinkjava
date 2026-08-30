# Copyright (c) 2026 EndlinkJava contributors
# SPDX-License-Identifier: Apache-2.0
"""Draws a Java block model to a PNG, so a generated one can be looked at without a client.

`GenerateJavaPackFromBedrock` turns a backend's geometry into Java models and there is no way to be
sure it got the shape, the texture and the two uv conventions right except by seeing one. Joining
with a real client is the only complete answer, but it is also the slowest one, and most of what
goes wrong here is visible in a still picture: a model built inside out, a texture patch taken from
the wrong part of an atlas, a face mirrored, a top that is really the bottom.

    python tools/render_block_model.py <vanilla-texture-dir> <pack-dir> [@yaw,pitch] name [name...]

<vanilla-texture-dir> is assets/minecraft/textures unpacked from the client jar, for models naming a
vanilla texture; <pack-dir> is the unpacked generated pack. A bare name is a model under
assets/<namespace>/models/block. `@yaw,pitch` moves the camera for everything after it. The result
is written to render.png beside the working directory.

It is a painter over a depth buffer and nothing more: no ambient occlusion, no block light, no
element rotation. What it is for is answering "is this the right shape, the right way up, with the
right pixels on it", and for that it is enough.
"""
import json, os, sys, math
import numpy as np
from PIL import Image

ROOT = None
JARTEX = None

FACE_SHADE = {"up":1.0, "down":0.5, "north":0.8, "south":0.8, "east":0.6, "west":0.6}
# corners of each face in (x,y,z) order matching uv (u0,v0),(u1,v0),(u1,v1),(u0,v1)
# viewed from outside: u -> viewer right, v -> down
def face_corners(f, t, face):
    x0,y0,z0 = f; x1,y1,z1 = t
    if face=="north":   # -Z, viewer at -Z looking +Z; right = -X(west->? ) ; u0 at east
        return [(x1,y1,z0),(x0,y1,z0),(x0,y0,z0),(x1,y0,z0)]
    if face=="south":   # +Z
        return [(x0,y1,z1),(x1,y1,z1),(x1,y0,z1),(x0,y0,z1)]
    if face=="west":    # -X, viewer at -X looking +X, right = -Z? facing east -> right is south(+Z)
        return [(x0,y1,z0),(x0,y1,z1),(x0,y0,z1),(x0,y0,z0)]
    if face=="east":    # +X
        return [(x1,y1,z1),(x1,y1,z0),(x1,y0,z0),(x1,y0,z1)]
    if face=="up":      # +Y, u->east, v->south
        return [(x0,y1,z0),(x1,y1,z0),(x1,y1,z1),(x0,y1,z1)]
    if face=="down":    # -Y
        return [(x0,y0,z1),(x1,y0,z1),(x1,y0,z0),(x0,y0,z0)]

YAW = math.radians(-35); PITCH = math.radians(28)
def set_view(yaw, pitch):
    global YAW, PITCH
    YAW = math.radians(yaw); PITCH = math.radians(pitch)
def project(p):
    x,y,z = p[0]-8, p[1]-8, p[2]-8
    cx, sx = math.cos(YAW), math.sin(YAW)
    x2 = x*cx - z*sx; z2 = x*sx + z*cx
    cy, sy = math.cos(PITCH), math.sin(PITCH)
    y2 = y*cy - z2*sy; d = -y*sy + z2*cy
    # Screen right is -X when the camera looks south: right = forward x up is left-handed here,
    # so the projected x is negated or every face comes out mirrored.
    return (-x2, -y2, d)

def load_texture(ref):
    ns, path = ref.split(":")
    if ns == "minecraft":
        f = JARTEX + "/" + path + ".png"
    else:
        f = ROOT + "/assets/" + ns + "/textures/" + path + ".png"
    return np.array(Image.open(f).convert("RGBA")).astype(np.float32)

def model_path(root, name):
    """A bare name is a block model; a name with a slash in it is a path under models/."""
    import glob as _glob
    inner = name if "/" in name else "block/" + name
    matches = _glob.glob(root + "/assets/*/models/" + inner + ".json")
    if not matches:
        raise SystemExit("no model " + inner + " under " + root)
    return matches[0]


def render(model_path, size=320, scale=9.0):
    m = json.load(open(model_path))
    tex = {}
    def resolve(ref):
        seen=0
        while ref.startswith("#") and seen<8:
            ref = m["textures"][ref[1:]]; seen+=1
        return ref
    out = np.zeros((size,size,4), np.float32)
    depth = np.full((size,size), 1e9, np.float32)
    faces=[]
    for el in m.get("elements",[]):
        for face, fd in el["faces"].items():
            faces.append((el, face, fd))
    for el, face, fd in faces:
        ref = resolve(fd["texture"])
        if ref not in tex: tex[ref] = load_texture(ref)
        img = tex[ref]
        th, tw = img.shape[0], img.shape[1]
        corners = face_corners(el["from"], el["to"], face)
        proj = [project(c) for c in corners]
        pts = np.array([[p[0]*scale + size/2, p[1]*scale + size/2] for p in proj])
        ds = np.array([p[2] for p in proj])
        u0,v0,u1,v1 = fd["uv"]
        su = np.array([u0,u1,u1,u0]) * tw/16.0
        sv = np.array([v0,v0,v1,v1]) * th/16.0
        # affine from destination to source using first three corners
        A = np.array([[pts[0][0],pts[0][1],1],[pts[1][0],pts[1][1],1],[pts[3][0],pts[3][1],1]])
        try: Ainv = np.linalg.inv(A)
        except np.linalg.LinAlgError: continue
        cu = Ainv @ np.array([su[0],su[1],su[3]])
        cv = Ainv @ np.array([sv[0],sv[1],sv[3]])
        cd = Ainv @ np.array([ds[0],ds[1],ds[3]])
        x0=int(max(0,np.floor(pts[:,0].min()))); x1=int(min(size,np.ceil(pts[:,0].max())+1))
        y0=int(max(0,np.floor(pts[:,1].min()))); y1=int(min(size,np.ceil(pts[:,1].max())+1))
        if x1<=x0 or y1<=y0: continue
        xs, ys = np.meshgrid(np.arange(x0,x1)+0.5, np.arange(y0,y1)+0.5)
        # inside test: parallelogram via the two edge vectors
        e1 = pts[1]-pts[0]; e2 = pts[3]-pts[0]
        M = np.array([e1,e2]).T
        try: Minv = np.linalg.inv(M)
        except np.linalg.LinAlgError: continue
        rel = np.stack([xs-pts[0][0], ys-pts[0][1]], -1)
        ab = rel @ Minv.T
        inside = (ab[...,0]>=-0.001)&(ab[...,0]<=1.001)&(ab[...,1]>=-0.001)&(ab[...,1]<=1.001)
        if not inside.any(): continue
        uu = cu[0]*xs + cu[1]*ys + cu[2]
        vv = cv[0]*xs + cv[1]*ys + cv[2]
        dd = cd[0]*xs + cd[1]*ys + cd[2]
        ui = np.clip(uu.astype(int), 0, tw-1); vi = np.clip(vv.astype(int), 0, th-1)
        col = img[vi, ui]
        shade = FACE_SHADE[face]
        col = col.copy(); col[...,:3] *= shade
        yy = ys.astype(int); xx = xs.astype(int)
        use = inside & (col[...,3] > 8) & (dd < depth[yy,xx])
        out[yy[use], xx[use]] = col[use]
        depth[yy[use], xx[use]] = dd[use]
    bg = np.zeros((size,size,4), np.float32); bg[...,:3]=235; bg[...,3]=255
    a = out[...,3:4]/255.0
    final = out[...,:3]*a + bg[...,:3]*(1-a)
    return Image.fromarray(np.clip(final,0,255).astype(np.uint8))

if __name__ == "__main__":
    JARTEX = sys.argv[1]
    ROOT = sys.argv[2]
    names = []
    for a in sys.argv[3:]:
        if a.startswith("@"):
            y,p2 = a[1:].split(",")
            names.append(("view", float(y), float(p2)))
        else:
            names.append(a)
    tiles=[]
    for n in names:
        if isinstance(n, tuple):
            set_view(n[1], n[2]); continue
        img = render(model_path(ROOT, n))
        tiles.append((n,img))
    W = sum(t.width for _,t in tiles); H = max(t.height for _,t in tiles)
    sheet = Image.new("RGB",(W,H),(235,235,235))
    x=0
    for n,t in tiles:
        sheet.paste(t,(x,0)); x+=t.width
    sheet.save("render.png")
    print("wrote render.png", [n for n, _ in tiles])
