#!/usr/bin/env python3
"""Generate polished SVG diagrams for WCS Platform README — v2 modern card style."""
import os

OUT = r"e:/wcs-platform/docs/images"
os.makedirs(OUT, exist_ok=True)

F = "system-ui,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif"

# === Modern color palette (Tailwind-inspired, one hue per layer) ===
P = {
    #         bg-light        border-light    accent       title           text            card-border   card-text
    "amber":  ("#fffbeb",     "#fde68a",      "#f59e0b",   "#92400e",      "#b45309",      "#fbbf24",     "#92400e"),
    "blue":   ("#eff6ff",     "#bfdbfe",      "#3b82f6",   "#1e40af",      "#2563eb",      "#93c5fd",     "#1e40af"),
    "teal":   ("#f0fdfa",     "#ccfbf1",      "#14b8a6",   "#115e59",      "#0d9488",      "#5eead4",     "#115e59"),
    "emerald":("#ecfdf5",     "#a7f3d0",      "#10b981",   "#065f46",      "#059669",      "#6ee7b7",     "#065f46"),
    "sky":    ("#f0f9ff",     "#bae6fd",      "#0ea5e9",   "#0c4a6e",      "#0284c7",      "#7dd3fc",     "#0c4a6e"),
    "violet": ("#f5f3ff",     "#ddd6fe",      "#8b5cf6",   "#4c1d95",      "#7c3aed",      "#a78bfa",     "#4c1d95"),
    "purple": ("#faf5ff",     "#d8b4fe",      "#a855f7",   "#581c87",      "#9333ea",      "#c084fc",     "#581c87"),
    "rose":   ("#fff1f2",     "#fecdd3",      "#e11d48",   "#881337",      "#be123c",      "#fda4af",     "#881337"),
    "slate":  ("#f1f5f9",     "#cbd5e1",      "#64748b",   "#1e293b",      "#475569",      "#94a3b8",     "#1e293b"),
}

SUB = "#64748b"
TITLE = "#0f172a"

def esc(t):
    return str(t).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")

def shadow_filter():
    return (
        '<filter id="sh" x="-4%" y="-8%" width="108%" height="120%">'
        '<feDropShadow dx="0" dy="1" stdDeviation="1.5" flood-color="rgb(0 0 0 / 0.08)"/>'
        '</filter>'
    )

def arrow_markers():
    return (
        '<defs>\n'
        + '\n'.join(
            f'<marker id="a_{k}" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="5" markerHeight="5" orient="auto">'
            f'<path d="M0,0 L10,5 L0,10 Z" fill="{v[2]}"/></marker>'
            for k, v in P.items()
        )
        + '\n</defs>'
    )

def card(x, y, w, h, pal_key, label, sub=""):
    """Card with left accent bar and shadow."""
    p = P[pal_key]
    parts = [
        '<g filter="url(#sh)">',
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="6" fill="#fff" stroke="{p[5]}" stroke-width="1"/>',
        f'<rect x="{x+2}" y="{y+5}" width="4" height="{h-10}" rx="2" fill="{p[2]}"/>',
        f'<text x="{x+16}" y="{y+h/2+4}" text-anchor="start" fill="{p[6]}" font-family="{F}" font-size="13" font-weight="600">{esc(label)}</text>',
    ]
    if sub:
        parts.append(f'<text x="{x+16}" y="{y+h/2+18}" text-anchor="start" fill="{SUB}" font-family="{F}" font-size="10" font-weight="400">{esc(sub)}</text>')
    parts.append('</g>')
    return '\n'.join(parts)

def container(x, y, w, h, label, pal_key):
    """Layer container: light tinted bg + thin top accent line."""
    p = P[pal_key]
    return '\n'.join([
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="{p[0]}" stroke="{p[1]}" stroke-width="1"/>',
        f'<path d="M{x+8},{y+1} L{x+w-8},{y+1}" stroke="{p[2]}" stroke-width="2.5" stroke-linecap="round"/>',
        f'<text x="{x+16}" y="{y+22}" text-anchor="start" fill="{p[3]}" font-family="{F}" font-size="12" font-weight="700">{esc(label)}</text>',
    ])

def arrow(x1, y1, x2, y2, label="", pal_key="amber", dash=""):
    """Orthogonal arrow with pill label."""
    p = P[pal_key]
    c = p[2]
    mid = f'url(#a_{pal_key})'
    dash_a = f' stroke-dasharray="{dash}"' if dash else ""
    dx, dy = x2 - x1, y2 - y1
    if abs(dx) < 2:
        path = f'M{x1},{y1} L{x2},{y2}'
    elif abs(dy) < 2:
        path = f'M{x1},{y1} L{x2},{y2}'
    else:
        mx = (x1 + x2) / 2
        if abs(dy) > abs(dx):
            mp = y1 + dy * 0.4
            path = f'M{x1},{y1} L{x1},{mp} L{x2},{mp} L{x2},{y2}'
        else:
            mp = x1 + dx * 0.4
            path = f'M{x1},{y1} L{mp},{y1} L{mp},{y2} L{x2},{y2}'
    svg = f'<path d="{path}" fill="none" stroke="{c}" stroke-width="1.5"{dash_a} marker-end="{mid}"/>'
    if label:
        mx = (x1 + x2) / 2
        my = (y1 + y2) / 2
        tw = len(label) * 6.5 + 12
        svg += f'<rect x="{mx-tw/2}" y="{my-9}" width="{tw}" height="18" rx="9" fill="#fff" stroke="{c}" stroke-width="0.5"/>'
        svg += f'<text x="{mx}" y="{my+4}" text-anchor="middle" fill="{c}" font-family="{F}" font-size="9" font-weight="600">{esc(label)}</text>'
    return svg

def legend(items, x, y):
    """Compact legend row."""
    total_w = sum(130 for _ in items) + 20
    svg = f'<rect x="{x-10}" y="{y-5}" width="{total_w}" height="26" rx="6" fill="#f8fafc" stroke="#e2e8f0" stroke-width="0.5"/>'
    cx = x
    for item in items:
        p = P[item.get("pk", "amber")]
        c = p[2]
        d = f' stroke-dasharray="{item.get("d","")}"' if item.get("d") else ""
        m = f'url(#a_{item.get("pk","amber")})'
        svg += f'<path d="M{cx},{y+6} L{cx+20},{y+6}" stroke="{c}" stroke-width="1.5"{d} marker-end="{m}"/>'
        svg += f'<text x="{cx+26}" y="{y+9}" text-anchor="start" fill="{SUB}" font-family="{F}" font-size="10" font-weight="500">{item["t"]}</text>'
        cx += 130
    return svg

def write_svg(name, title, subtitle, w, h, containers, nodes, arrows, legend_items, hl_nodes=None, hl_pk="sky"):
    """Assemble full SVG with all components."""
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" style="background:#fff">',
        shadow_filter(),
        arrow_markers(),
        f'<text x="{w/2}" y="30" text-anchor="middle" fill="{TITLE}" font-family="{F}" font-size="20" font-weight="700">{esc(title)}</text>',
        f'<text x="{w/2}" y="52" text-anchor="middle" fill="{SUB}" font-family="{F}" font-size="13" font-weight="400">{esc(subtitle)}</text>',
    ]
    for con in containers:
        parts.append(container(*con))

    hl = hl_nodes or set()
    for n in nodes:
        nid = n[0]
        pk = n[6] if len(n) > 6 else (hl_pk if nid in hl else None)
        pk = pk or "slate"
        parts.append(card(n[1], n[2], n[3], n[4], pk, n[5], n[7] if len(n) > 7 else ""))

    for a in arrows:
        ao = a[4] if len(a) > 4 else ""
        ap = a[5] if len(a) > 5 else "slate"
        ad = a[6] if len(a) > 6 else ""
        parts.append(arrow(a[0], a[1], a[2], a[3], ao, ap, ad))

    if legend_items:
        lx = w / 2 - (len(legend_items) * 130) / 2
        parts.append(legend(legend_items, lx, h - 35))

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
W1, H1 = 960, 620

con1 = [
    (40, 90, 880, 80, "1. External Systems", "amber"),
    (40, 200, 880, 80, "2. WCS Application Layer", "blue"),
    (40, 310, 880, 110, "3. Framework Module Layer", "emerald"),
    (40, 450, 880, 80, "4. Infrastructure Layer", "purple"),
]

nd1 = [
    ("wms",    160, 108, 180, 44, "WMS",           "amber"),
    ("rcs",    620, 108, 180, 44, "RCS",           "amber"),
    ("api",    100, 218, 160, 44, "API / Protocol", "blue"),
    ("dash",   400, 218, 160, 44, "Dashboard",      "blue"),
    ("aop",    650, 218, 200, 44, "Audit / API Log AOP", "blue"),
    ("orch",   60, 330, 190, 40, "Orchestration Engine", "sky",    "TaskOrch / StepExec"),
    ("rule",   290, 330, 150, 40, "Rule Engine",     "emerald", "Scene Route / SPI"),
    ("lock",   470, 330, 150, 40, "Resource Lock",   "emerald", "Location CAS"),
    ("queue",  650, 330, 130, 40, "AgvTaskQueue",    "emerald", "Multi-aisle"),
    ("plc",    810, 330, 100, 40, "PLC IoT",         "emerald", "S7/Modbus"),
    ("pool",   100, 388, 140, 36, "Acc Pool",        "teal",    "Buffer/Sort"),
    ("cb",     280, 388, 150, 36, "Reliable Callback", "teal",  "Backoff"),
    ("sdk",    470, 388, 150, 36, "Strategy SDK",    "teal",    "Plugin SPI"),
    ("core",   660, 388, 130, 36, "wcs-core",        "sky",     "Shared / Utils"),
    ("db",     180, 468, 160, 44, "MySQL",           "purple"),
    ("devices",560, 468, 220, 44, "AGV Fleet / PLC / Sensors", "purple"),
]

arr1 = [
    (250, 152, 180, 218),                      # WMS -> API
    (260, 240, 480, 240),                      # API -> Dashboard
    (180, 262, 155, 330, "", "emerald"),       # API -> Orch
    (260, 240, 365, 350, "", "emerald"),       # API -> Rule
    (260, 240, 545, 350, "", "emerald"),       # API -> Lock
    (260, 240, 715, 350, "", "emerald"),       # API -> Queue
    (260, 240, 860, 350, "", "emerald"),       # API -> PLC
    (260, 240, 710, 152, "dispatch", "amber"), # API -> RCS
    (170, 424, 155, 370, "", "teal"),          # Pool -> Orch
    (355, 424, 250, 370, "", "teal"),          # CB -> Orch
    (545, 424, 440, 370, "", "teal"),          # SDK -> Rule
    (365, 370, 545, 370, "", "emerald"),       # Rule -> Lock
    (725, 424, 250, 370, "", "sky"),           # Core -> Orch
    (660, 424, 860, 370, "", "sky"),           # Core -> PLC
    (545, 370, 260, 490, "", "purple"),        # Lock -> DB
    (860, 370, 670, 490, "", "purple"),        # PLC -> Devices
    (715, 370, 710, 152, "", "emerald"),       # Queue -> RCS
    (155, 370, 355, 424, "", "teal"),          # Orch -> CB
]

l1 = [
    {"t": "Control flow", "pk": "amber"},
    {"t": "Intra-layer", "pk": "emerald"},
]

write_svg("architecture-overview.svg", "WCS Platform Architecture",
          "4-layer structure: External Systems to Infrastructure", W1, H1,
          con1, nd1, arr1, l1, hl_nodes={"orch","core"}, hl_pk="sky")


# =====================================================================
# DIAGRAM 2: Task Dispatch Flow
# =====================================================================
W2, H2 = 960, 700

con2 = [
    (40, 90, 880, 80, "Phase 1: Task Receiving", "rose"),
    (40, 200, 880, 100, "Phase 2: Orchestration & Dispatch", "amber"),
    (40, 330, 880, 140, "Phase 3: Step Execution (5-stage)", "teal"),
    (40, 500, 880, 100, "Phase 4: Callback & Completion", "violet"),
]

nd2 = [
    ("wms_in",  80, 108, 160, 44, "WMS Command",        "rose"),
    ("wms_svc", 320, 108, 180, 44, "WmsTaskService",     "rose"),
    ("cmd_svc", 580, 108, 180, 44, "TaskCommandService",  "rose"),
    ("pool",    80, 225, 150, 44, "Accumulation Pool",   "amber"),
    ("orch2",   300, 225, 180, 44, "TaskOrchestrator",   "amber"),
    ("loc2",    560, 225, 160, 44, "Location Lock (CAS)", "amber"),
    ("queue2",  760, 225, 140, 44, "AgvTaskQueue",       "amber"),
    ("s1",      90, 368, 90, 34, "Validate",             "teal"),
    ("s2",      210, 368, 90, 34, "Lock",                "teal"),
    ("s3",      330, 368, 90, 34, "Dispatch",            "teal"),
    ("s4",      450, 368, 90, 34, "Wait",                "teal"),
    ("s5",      570, 368, 90, 34, "Callback",            "teal"),
    ("rcb",     80, 525, 180, 44, "RCS Callback Handler", "violet"),
    ("wcb",     340, 525, 180, 44, "WmsCallbackService",  "violet"),
    ("done",    600, 525, 160, 44, "Notify WMS",          "violet"),
]

arr2 = [
    (160, 152, 320, 130, "", "rose"),
    (410, 130, 580, 130, "", "rose"),
    (670, 152, 155, 225, "buffer", "amber", "5,3"),
    (670, 130, 390, 225, "instant", "amber"),
    (155, 269, 390, 225, "release", "amber", "5,3"),
    (390, 269, 560, 247, "", "amber"),
    (390, 269, 760, 247, "", "amber"),
    (760, 269, 135, 368, "", "teal"),
    (180, 385, 210, 385, "", "teal"),
    (300, 385, 330, 385, "", "teal"),
    (420, 385, 450, 385, "", "teal"),
    (540, 385, 570, 385, "", "teal"),
    (615, 402, 170, 525, "", "violet"),
    (260, 547, 340, 547, "", "violet"),
    (520, 547, 600, 547, "", "violet"),
    (680, 569, 160, 152, "complete", "violet"),
]

l2 = [
    {"t": "Control flow", "pk": "amber"},
    {"t": "Async flow",   "pk": "amber", "d": "5,3"},
    {"t": "Feedback",     "pk": "violet"},
]

write_svg("task-flow.svg", "Task Dispatch Flow",
          "4-stage pipeline: WMS command to AGV execution and callback", W2, H2,
          con2, nd2, arr2, l2)


# =====================================================================
# DIAGRAM 3: Module Dependency Graph
# =====================================================================
W3, H3 = 960, 520

con3 = [
    (40, 90, 440, 120, "Foundation Layer", "slate"),
    (520, 90, 400, 120, "Domain Module Layer", "emerald"),
    (180, 240, 580, 80, "Orchestration Layer", "blue"),
    (320, 350, 320, 80, "Application Layer", "amber"),
]

nd3 = [
    ("core_m", 50, 108, 200, 36, "wcs-core",           "sky"),
    ("sdk_m",  290, 160, 160, 36, "wcs-strategy-sdk",  "slate"),
    ("lock_m", 70, 160, 160, 36, "wcs-resource-lock",  "slate"),
    ("cb_m",   290, 108, 170, 36, "wcs-reliable-callback", "slate"),
    ("re_m",   540, 108, 160, 36, "wcs-rule-engine",   "emerald"),
    ("ap_m",   730, 108, 160, 36, "wcs-accumulation-pool", "emerald"),
    ("pl_m",   555, 160, 140, 36, "wcs-plc-starter",   "emerald"),
    ("rq_m",   730, 160, 160, 36, "wcs-robot-task-queue", "emerald"),
    ("or_m",   280, 258, 280, 42, "wcs-orchestration", "blue"),
    ("app_m",  380, 368, 200, 42, "wcs-app",           "amber"),
]

arr3 = [
    (230, 196, 250, 126, "", "slate"),
    (460, 126, 250, 126, "", "slate"),
    (540, 126, 250, 126, "", "slate"),
    (730, 126, 250, 126, "", "slate"),
    (695, 196, 250, 162, "", "slate"),
    (730, 196, 250, 162, "", "slate"),
    (620, 144, 450, 178, "", "emerald"),
    (540, 144, 230, 178, "", "emerald"),
    (730, 144, 420, 258, "", "emerald"),
    (540, 144, 420, 258, "", "emerald"),
    (730, 196, 420, 258, "", "emerald"),
    (460, 144, 420, 258, "", "slate"),
    (230, 196, 420, 258, "", "slate"),
    (480, 368, 420, 300, "", "blue"),
    (580, 368, 695, 196, "", "amber"),
]

l3 = [
    {"t": "Dependency (arrow = depends on)", "pk": "emerald"},
]

write_svg("module-dependency.svg", "Module Dependency Graph",
          "9 sub-modules + Strategy SDK - clean dependency direction", W3, H3,
          con3, nd3, arr3, l3)

print("\n=== ALL 3 DIAGRAMS GENERATED ===")