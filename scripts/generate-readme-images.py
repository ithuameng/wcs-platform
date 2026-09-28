#!/usr/bin/env python3
"""Generate clean SVG diagrams for WCS Platform README."""
import os, math

OUT = r"e:/wcs-platform/docs/images"
os.makedirs(OUT, exist_ok=True)

# === Style constants (Notion Clean, blue-white) ===
F = "system-ui,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif"
C = {
    "bg": "#fafbfc",
    "border": "#dfe3e8",
    "text": "#1f2937",
    "sub": "#6b7280",
    "sect_bg": "#f3f4f6",
    "sect_border": "#e5e7eb",
    "sect_label": "#374151",
    "node": "#ffffff",
    "node_border": "#93c5fd",
    "node_text": "#1e40af",
    "accent": "#2563eb",
    "arrow": "#3b82f6",
    "arrow_async": "#9ca3af",
    "arrow_fb": "#8b5cf6",
}

def esc(t):
    """Escape text for SVG XML."""
    return str(t).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

def mk_rect(x, y, w, h, rx=6, fill=None, stroke=None, sw=1.5):
    f = fill or C["node"]
    s = stroke or C["node_border"]
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{f}" stroke="{s}" stroke-width="{sw}"/>'

def mk_text(x, y, t, size=13, weight="600", color=None, anchor="middle"):
    c = color or C["node_text"]
    return f'<text x="{x}" y="{y}" text-anchor="{anchor}" fill="{c}" font-family="{F}" font-size="{size}" font-weight="{weight}">{esc(t)}</text>'

def mk_container(x, y, w, h, label):
    parts = [
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="{C["sect_bg"]}" stroke="{C["sect_border"]}" stroke-width="1"/>',
        f'<rect x="{x+1}" y="{y+1}" width="8" height="18" rx="3" fill="{C["accent"]}"/>',
        mk_text(x + 20, y + 16, label, 11, "700", C["sect_label"], "start"),
    ]
    return "\n".join(parts)

def mk_arrow(x1, y1, x2, y2, label="", color=None, dash=None):
    """Generate an orthogonal arrow path. Supports horizontal, vertical, L-shaped."""
    color = color or C["arrow"]
    dash_attr = f' stroke-dasharray="{dash}"' if dash else ""
    marker = "url(#mk_a)" if color == C["arrow"] else "url(#mk_async)"
    if color == C["arrow_fb"]:
        marker = "url(#mk_fb)"

    dx = x2 - x1
    dy = y2 - y1
    pad = 10  # minimum straight segment

    parts = []
    if abs(dx) < 2:
        # Vertical
        parts.append(f'M{x1},{y1} L{x2},{y2}')
    elif abs(dy) < 2:
        # Horizontal
        parts.append(f'M{x1},{y1} L{x2},{y2}')
    else:
        mx = (x1 + x2) / 2
        if abs(dy) > abs(dx):
            # Vertical dominant: L-shape
            mp = y1 + dy * 0.4
            parts.append(f'M{x1},{y1} L{x1},{mp} L{x2},{mp} L{x2},{y2}')
        else:
            # Horizontal dominant: L-shape
            mp = x1 + dx * 0.4
            parts.append(f'M{x1},{y1} L{mp},{y1} L{mp},{y2} L{x2},{y2}')

    svg = f'<path d="{" ".join(parts)}" fill="none" stroke="{color}" stroke-width="1.5"{dash_attr} marker-end="{marker}"/>'
    if label:
        mx = (x1 + x2) / 2
        my = (y1 + y2) / 2
        # Background pill for label
        tw = len(label) * 6.5 + 10
        svg += f'<rect x="{mx - tw/2}" y="{my - 8}" width="{tw}" height="16" rx="8" fill="{C["bg"]}" stroke="{C["border"]}" stroke-width="0.5"/>'
        svg += mk_text(mx, my + 3, label, 9, "500", color)
    return svg

def mk_legend(items, x, y):
    """Render legend items horizontally."""
    svg = '<rect x="{}" y="{}" width="{}" height="26" rx="6" fill="{}" stroke="{}" stroke-width="0.5"/>'.format(
        x - 10, y - 5, sum(180 for _ in items) + 20, C["bg"], C["border"])
    cx = x
    for item in items:
        dash_attr = f' stroke-dasharray="{item.get("dash","")}"' if item.get("dash") else ""
        marker = f'url(#mk_{item.get("mid","a")})'
        svg += f'<path d="M{cx},{y+6} L{cx+24},{y+6}" stroke="{item["c"]}" stroke-width="1.5"{dash_attr} marker-end="{marker}"/>'
        svg += mk_text(cx + 30, y + 9, item["t"], 10, "500", C["sub"], "start")
        cx += 180
    return svg

def write_svg(name, title, subtitle, w, h, containers, nodes, arrows, legend_items, node_details=None):
    """Assemble full SVG."""
    markers = f'''<defs>
    <marker id="mk_a" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M0,0 L10,5 L0,10 Z" fill="{C["arrow"]}"/>
    </marker>
    <marker id="mk_async" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M0,0 L10,5 L0,10 Z" fill="{C["arrow_async"]}"/>
    </marker>
    <marker id="mk_fb" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M0,0 L10,5 L0,10 Z" fill="{C["arrow_fb"]}"/>
    </marker>
    <filter id="shadow" x="-2%" y="-2%" width="104%" height="108%">
      <feDropShadow dx="0" dy="1" stdDeviation="1.5" flood-opacity="0.08"/>
    </filter>
  </defs>'''

    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" style="background:{C["bg"]}">',
        markers,
        mk_text(w / 2, 32, title, 20, "700", C["text"]),
        mk_text(w / 2, 54, subtitle, 13, "500", C["sub"]),
    ]

    # Draw containers
    for con in containers:
        parts.append(mk_container(con[0], con[1], con[2], con[3], con[4]))

    # Draw nodes
    nd = node_details or {}
    for n in nodes:
        nid, x, y, nw, nh, lab = n[0], n[1], n[2], n[3], n[4], n[5]
        sub = n[6] if len(n) > 6 else None
        fill = nd.get(nid, {}).get("fill", C["node"])
        parts.append(f'<g filter="url(#shadow)">')
        parts.append(mk_rect(x, y, nw, nh, 5, fill))
        parts.append(mk_text(x + nw / 2, y + nh / 2 + 4, lab, 12 if sub else 13))
        if sub:
            parts.append(mk_text(x + nw / 2, y + nh + 13, sub, 9, "400", C["sub"]))
        parts.append("</g>")

    # Draw arrows
    for a in arrows:
        if len(a) >= 6:
            parts.append(mk_arrow(a[0], a[1], a[2], a[3], a[4], a[5], a[6] if len(a) > 6 else None))
        elif len(a) >= 5:
            parts.append(mk_arrow(a[0], a[1], a[2], a[3], a[4]))
        else:
            parts.append(mk_arrow(a[0], a[1], a[2], a[3]))

    # Legend
    if legend_items:
        lx = w / 2 - (len(legend_items) * 180) / 2
        parts.append(mk_legend(legend_items, lx, h - 35))

    parts.append("</svg>")
    svg = "\n".join(parts)

    path = os.path.join(OUT, name)
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)
    sz = os.path.getsize(path)
    print(f"[OK] {name} ({sz} bytes)")


# =====================================================================
# DIAGRAM 1: System Architecture Overview
# =====================================================================
def container_center(con_x, con_w, content_w):
    """Center content horizontally within a container."""
    return con_x + (con_w - content_w) / 2

W1, H1 = 960, 620

con1 = [
    (40, 90, 880, 80, "1. External Systems"),
    (40, 200, 880, 80, "2. WCS Application Layer"),
    (40, 310, 880, 110, "3. Framework Module Layer"),
    (40, 450, 880, 80, "4. Infrastructure Layer"),
]

nd1 = []
# Layer 1: Ext
nd1.append(("wms", 160, 108, 180, 44, "WMS"))
nd1.append(("rcs", 620, 108, 180, 44, "RCS"))
# Layer 2: App
nd1.append(("api", 100, 218, 160, 44, "API / Protocol"))
nd1.append(("dash", 400, 218, 160, 44, "Dashboard"))
nd1.append(("aop", 650, 218, 200, 44, "Audit / API Log AOP"))
# Layer 3: Framework
nd1.append(("orch", 60, 330, 190, 40, "Orchestration Engine", "TaskOrch / StepExec"))
nd1.append(("rule", 290, 330, 150, 40, "Rule Engine", "Scene Route / SPI"))
nd1.append(("lock", 470, 330, 150, 40, "Resource Lock", "Location CAS"))
nd1.append(("queue", 650, 330, 130, 40, "AgvTaskQueue", "Multi-aisle"))
nd1.append(("plc", 810, 330, 100, 40, "PLC IoT", "S7/Modbus"))
nd1.append(("pool", 100, 388, 140, 36, "Acc Pool", "Buffer/Sort"))
nd1.append(("cb", 280, 388, 150, 36, "Reliable Callback", "Backoff"))
nd1.append(("sdk", 470, 388, 150, 36, "Strategy SDK", "Plugin SPI"))
nd1.append(("core", 660, 388, 130, 36, "wcs-core", "Shared / Utils"))
# Layer 4: Infra
nd1.append(("db", 180, 468, 160, 44, "MySQL"))
nd1.append(("devices", 560, 468, 220, 44, "AGV Fleet / PLC / Sensors"))

arr1 = [
    # WMS -> API
    (250, 152, 180, 218),
    # API -> Dashboard
    (260, 240, 480, 240),
    # API -> Orchestration
    (180, 262, 155, 330),
    # API -> Rule
    (260, 240, 365, 350),
    # API -> Lock
    (260, 240, 545, 350),
    # API -> Queue
    (260, 240, 715, 350),
    # API -> PLC
    (260, 240, 860, 350),
    # API -> RCS
    (260, 240, 710, 152, "dispatch", C["arrow"]),
    # Pool -> Orch
    (170, 424, 155, 370),
    # CB -> Orch
    (355, 424, 250, 370),
    # SDK -> Rule
    (545, 424, 440, 370),
    # Rule -> Lock
    (365, 370, 545, 370),
    # Core -> Orch
    (725, 424, 250, 370),
    # Core -> PLC
    (660, 424, 860, 370),
    # Lock -> DB
    (545, 370, 260, 490),
    # PLC -> Devices
    (860, 370, 670, 490),
    # Queue -> RCS
    (715, 370, 710, 152),
    # Orch -> CB
    (155, 370, 355, 424),
]

# Highlight orchestration & core
d1 = {
    "orch": {"fill": "#eff6ff"},
    "core": {"fill": "#eff6ff"},
}

l1 = [
    {"t": "Control flow", "c": C["arrow"], "mid": "a"},
    {"t": "Intra-layer", "c": C["arrow_async"], "mid": "async", "dash": "5,3"},
]

write_svg("architecture-overview.svg", "WCS Platform Architecture",
          "4-layer structure: External Systems to Infrastructure", W1, H1,
          con1, nd1, arr1, l1, d1)


# =====================================================================
# DIAGRAM 2: Task Dispatch Flow
# =====================================================================
W2, H2 = 960, 700

con2 = [
    (40, 90, 880, 80, "Phase 1: Task Receiving"),
    (40, 200, 880, 100, "Phase 2: Orchestration & Dispatch"),
    (40, 330, 880, 140, "Phase 3: Step Execution (5-stage)"),
    (40, 500, 880, 100, "Phase 4: Callback & Completion"),
]

nd2 = [
    ("wms_in", 80, 108, 160, 44, "WMS Command"),
    ("wms_svc", 320, 108, 180, 44, "WmsTaskService"),
    ("cmd_svc", 580, 108, 180, 44, "TaskCommandService"),
    ("pool", 80, 225, 150, 44, "Accumulation Pool"),
    ("orch2", 300, 225, 180, 44, "TaskOrchestrator"),
    ("loc2", 560, 225, 160, 44, "Location Lock (CAS)"),
    ("queue2", 760, 225, 140, 44, "AgvTaskQueue"),
    ("s1", 90, 368, 90, 34, "Validate"),
    ("s2", 210, 368, 90, 34, "Lock"),
    ("s3", 330, 368, 90, 34, "Dispatch"),
    ("s4", 450, 368, 90, 34, "Wait"),
    ("s5", 570, 368, 90, 34, "Callback"),
    ("rcb", 80, 525, 180, 44, "RCS Callback Handler"),
    ("wcb", 340, 525, 180, 44, "WmsCallbackService"),
    ("done", 600, 525, 160, 44, "Notify WMS"),
]

arr2 = [
    (160, 152, 320, 130), (410, 130, 580, 130),
    (670, 152, 155, 225, "buffer", C["arrow_async"], "5,3"),
    (670, 130, 390, 225, "instant"),
    (155, 269, 390, 225, "release", C["arrow_async"], "5,3"),
    (390, 269, 560, 247), (390, 269, 760, 247),
    (760, 269, 135, 368), (180, 385, 210, 385),
    (300, 385, 330, 385), (420, 385, 450, 385),
    (540, 385, 570, 385),
    (615, 402, 170, 525), (260, 547, 340, 547),
    (520, 547, 600, 547),
    (680, 569, 160, 152, "complete", C["arrow_fb"]),
]

# Highlight the queue and orch
d2 = {
    "orch2": {"fill": "#eff6ff"},
    "queue2": {"fill": "#eff6ff"},
}

l2 = [
    {"t": "Control flow", "c": C["arrow"], "mid": "a"},
    {"t": "Async flow", "c": C["arrow_async"], "mid": "async", "dash": "5,3"},
    {"t": "Feedback", "c": C["arrow_fb"], "mid": "fb"},
]

write_svg("task-flow.svg", "Task Dispatch Flow",
          "4-stage pipeline: WMS command to AGV execution and callback", W2, H2,
          con2, nd2, arr2, l2, d2)


# =====================================================================
# DIAGRAM 3: Module Dependency Graph
# =====================================================================
W3, H3 = 960, 520

con3 = [
    (40, 90, 440, 120, "Foundation Layer"),
    (520, 90, 400, 120, "Domain Module Layer"),
    (180, 240, 580, 80, "Orchestration Layer"),
    (320, 350, 320, 80, "Application Layer"),
]

nd3 = [
    ("core_m", 50, 108, 200, 36, "wcs-core"),
    ("sdk_m", 290, 160, 160, 36, "wcs-strategy-sdk"),
    ("lock_m", 70, 160, 160, 36, "wcs-resource-lock"),
    ("cb_m", 290, 108, 170, 36, "wcs-reliable-callback"),
    ("re_m", 540, 108, 160, 36, "wcs-rule-engine"),
    ("ap_m", 730, 108, 160, 36, "wcs-accumulation-pool"),
    ("pl_m", 555, 160, 140, 36, "wcs-plc-starter"),
    ("rq_m", 730, 160, 160, 36, "wcs-robot-task-queue"),
    ("or_m", 280, 258, 280, 42, "wcs-orchestration"),
    ("app_m", 380, 368, 200, 42, "wcs-app"),
]

arr3 = [
    # -> core
    (230, 196, 250, 126),  # lock -> core
    (460, 126, 250, 126),  # cb -> core
    (540, 126, 250, 126),  # re -> core
    (730, 126, 250, 126),  # ap -> core
    (695, 196, 250, 162),  # pl -> core
    (730, 196, 250, 162),  # rq -> core
    # -> sdk
    (620, 144, 450, 178),  # re -> sdk
    # -> lock (from re)
    (540, 144, 230, 178),
    # -> or (domain modules depend on or)
    (730, 144, 420, 258),  # ap -> or
    (540, 144, 420, 258),  # re -> or
    (730, 196, 420, 258),  # rq -> or
    (460, 144, 420, 258),  # cb -> or
    (230, 196, 420, 258),  # lock -> or
    # app -> or
    (480, 368, 420, 300),
    # app -> pl
    (580, 368, 695, 196),
]

d3 = {
    "core_m": {"fill": "#dbeafe"},
    "or_m": {"fill": "#dbeafe"},
    "app_m": {"fill": "#fef3c7"},
}

l3 = [
    {"t": "Dependency (arrow = depends on)", "c": C["arrow"], "mid": "a"},
]

write_svg("module-dependency.svg", "Module Dependency Graph",
          "9 sub-modules + Strategy SDK - clean dependency direction", W3, H3,
          con3, nd3, arr3, l3, d3)

print("\n=== ALL 3 DIAGRAMS GENERATED ===")