#!/usr/bin/env python3
"""Generate minimalist SVG diagrams for WCS Platform README — v3 clean."""
import os

OUT = r"e:/wcs-platform/docs/images"
os.makedirs(OUT, exist_ok=True)

F = "system-ui,-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif"

# Minimal palette — everything in subtle gray/blue
GRAY     = "#f1f5f9"
BORDER   = "#d1d5db"
TEXT     = "#1e293b"
SUB      = "#64748b"
ARROW_C  = "#3b82f6"   # single arrow color
ACCENT   = "#eff6ff"   # subtle highlight for key nodes
ACCENT_B = "#bfdbfe"   # border for highlighted nodes

def esc(t):
    return str(t).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")

def node(x, y, w, h, label, sub="", highlight=False):
    """Clean flat card — white, thin grey border, no shadow, no accent bar."""
    bg = "#fff"
    bd = ACCENT_B if highlight else BORDER
    fill = ACCENT if highlight else "#fff"
    parts = [
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="5" fill="{fill}" stroke="{bd}" stroke-width="1"/>',
        f'<text x="{x+w/2}" y="{y+h/2+4}" text-anchor="middle" fill="{TEXT}" font-family="{F}" font-size="13" font-weight="600">{esc(label)}</text>',
    ]
    if sub:
        parts.append(f'<text x="{x+w/2}" y="{y+h+13}" text-anchor="middle" fill="{SUB}" font-family="{F}" font-size="10" font-weight="400">{esc(sub)}</text>')
    return '\n'.join(parts)

def container(x, y, w, h, label):
    """Subtle gray bg with gray border, no accent line."""
    return '\n'.join([
        f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="6" fill="{GRAY}" stroke="{BORDER}" stroke-width="1"/>',
        f'<text x="{x+12}" y="{y+20}" text-anchor="start" fill="{TEXT}" font-family="{F}" font-size="12" font-weight="700">{esc(label)}</text>',
    ])

def arrow(x1, y1, x2, y2, label="", dash=""):
    """Orthogonal arrow — single blue color, thin line."""
    d = f' stroke-dasharray="{dash}"' if dash else ""
    dx, dy = x2-x1, y2-y1
    if abs(dx) < 2:
        path = f'M{x1},{y1} L{x2},{y2}'
    elif abs(dy) < 2:
        path = f'M{x1},{y1} L{x2},{y2}'
    else:
        mx = (x1+x2)/2
        if abs(dy) > abs(dx):
            mp = y1 + dy*0.4
            path = f'M{x1},{y1} L{x1},{mp} L{x2},{mp} L{x2},{y2}'
        else:
            mp = x1 + dx*0.4
            path = f'M{x1},{y1} L{mp},{y1} L{mp},{y2} L{x2},{y2}'
    svg = f'<path d="{path}" fill="none" stroke="{ARROW_C}" stroke-width="1"{d} marker-end="url(#a_end)"/>'
    if label:
        mx = (x1+x2)/2
        my = (y1+y2)/2
        tw = len(label)*6.5+14
        svg += f'<rect x="{mx-tw/2}" y="{my-8}" width="{tw}" height="16" rx="8" fill="#fff" stroke="{ARROW_C}" stroke-width="0.5"/>'
        svg += f'<text x="{mx}" y="{my+4}" text-anchor="middle" fill="{ARROW_C}" font-family="{F}" font-size="9" font-weight="600">{esc(label)}</text>'
    return svg

def legend(items, x, y):
    """Minimal legend row."""
    total = sum(130 for _ in items) + 20
    svg = f'<rect x="{x-10}" y="{y-5}" width="{total}" height="26" rx="6" fill="{GRAY}" stroke="{BORDER}" stroke-width="0.5"/>'
    cx = x
    for item in items:
        d = f' stroke-dasharray="{item.get("d","")}"' if item.get("d") else ""
        svg += f'<path d="M{cx},{y+6} L{cx+20},{y+6}" stroke="{ARROW_C}" stroke-width="1"{d} marker-end="url(#a_end)"/>'
        svg += f'<text x="{cx+26}" y="{y+9}" text-anchor="start" fill="{SUB}" font-family="{F}" font-size="10" font-weight="500">{item["t"]}</text>'
        cx += 130
    return svg

def write_svg(name, title, subtitle, w, h, containers, nodes, arrows, legend_items, hl_ids=None):
    """Assemble full SVG."""
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" style="background:#fff">',
        '<defs>',
        '<marker id="a_end" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="5" markerHeight="5" orient="auto">',
        f'<path d="M0,0 L10,5 L0,10 Z" fill="{ARROW_C}"/></marker>',
        '</defs>',
        f'<text x="{w/2}" y="28" text-anchor="middle" fill="{TEXT}" font-family="{F}" font-size="19" font-weight="700">{esc(title)}</text>',
        f'<text x="{w/2}" y="48" text-anchor="middle" fill="{SUB}" font-family="{F}" font-size="12" font-weight="400">{esc(subtitle)}</text>',
    ]
    for c in containers:
        parts.append(container(*c))

    hl = hl_ids or set()
    for n in nodes:
        nid = n[0]
        highlight = nid in hl
        sub = n[6] if len(n) > 6 else ""
        parts.append(node(n[1], n[2], n[3], n[4], n[5], sub, highlight))

    for a in arrows:
        parts.append(arrow(*a))

    if legend_items:
        lx = w/2 - (len(legend_items)*130)/2
        parts.append(legend(legend_items, lx, h-35))

    parts.append("</svg>")
    svg = "\n".join(parts)
    path = os.path.join(OUT, name)
    with open(path, "w", encoding="utf-8") as f:
        f.write(svg)
    print(f"[OK] {name} ({os.path.getsize(path)} bytes)")


# =====================================================================
# DIAGRAM 1: System Architecture Overview
# =====================================================================
W1, H1 = 960, 620

con1 = [
    (40, 90, 880, 80,  "1. External Systems"),
    (40, 200, 880, 80, "2. WCS Application Layer"),
    (40, 310, 880, 80, "3. Framework Module Layer"),  # shrunk height — remove empty space
    (40, 420, 880, 80, "4. Infrastructure Layer"),
]

# Move remaining layer 3+4 nodes up to fill the space
nd1 = [
    ("wms",    160, 108, 180, 44, "WMS"),
    ("rcs",    620, 108, 180, 44, "RCS"),
    ("api",    100, 218, 160, 44, "API / Protocol"),
    ("dash",   400, 218, 160, 44, "Dashboard"),
    ("aop",    650, 218, 200, 44, "Audit / API Log AOP"),
    ("orch",   60, 330, 175, 40, "Orchestration Engine", "TaskOrch / StepExec"),
    ("rule",   275, 330, 140, 40, "Rule Engine", "Scene Route / SPI"),
    ("lock",   450, 330, 140, 40, "Resource Lock", "Location CAS"),
    ("queue",  620, 330, 140, 40, "AgvTaskQueue", "Multi-aisle"),
    ("plc",    790, 330, 130, 40, "PLC IoT", "S7/Modbus"),
    ("pool",   80,  388, 140, 36, "Acc Pool", "Buffer/Sort"),
    ("cb",     260, 388, 145, 36, "Reliable Callback", "Backoff"),
    ("sdk",    445, 388, 145, 36, "Strategy SDK", "Plugin SPI"),
    ("core",   630, 388, 130, 36, "wcs-core", "Shared / Utils"),
    ("db",     180, 438, 160, 44, "MySQL"),
    ("devices",560, 438, 220, 44, "AGV Fleet / PLC / Sensors"),
]

# Simplified arrows — just major directional flows, skip noisy intra-layer micro-links
arr1 = [
    (250, 152, 180, 218, "", ""),                    # WMS → API
    (260, 240, 480, 240, "", ""),                    # API → Dashboard
    (180, 262, 148, 330, "", ""),                    # API → Orchestration
    (260, 240, 710, 152, "dispatch", ""),            # API → RCS
    (670, 152, 148, 330, "", ""),                    # WMS → Orch (direct from cmd_svc context)
    # Layer 3 → infra
    (690, 424, 260, 438, "", ""),                    # core → DB
    (790+65, 370, 670, 438, "", ""),                # PLC → Devices
    (690, 330+40, 710, 152, "", ""),                 # Queue → RCS
    (375, 388+36, 345, 330, "", ""),                # Pool/CB → Orch
]

l1 = [
    {"t": "Sync flow", "pk": "blue"},
    {"t": "Async flow", "d": "5,3"},
]

write_svg("architecture-overview.svg", "WCS Platform Architecture",
          "4-layer structure: External Systems to Infrastructure", W1, H1,
          con1, nd1, arr1, l1, hl_ids={"orch","core"})


# =====================================================================
# DIAGRAM 2: Task Dispatch Flow — keep same data but much cleaner rendering
# =====================================================================
W2, H2 = 960, 660

con2 = [
    (40, 90, 880, 75,  "Phase 1: Task Receiving"),
    (40, 195, 880, 95, "Phase 2: Orchestration & Dispatch"),
    (40, 320, 880, 130,"Phase 3: Step Execution (5-stage)"),
    (40, 480, 880, 90, "Phase 4: Callback & Completion"),
]

nd2 = [
    ("wms_in",  80, 108, 160, 44, "WMS Command"),
    ("wms_svc", 320, 108, 180, 44, "WmsTaskService"),
    ("cmd_svc", 580, 108, 180, 44, "TaskCommandService"),
    ("pool",    80, 220, 150, 44, "Accumulation Pool"),
    ("orch2",   300, 220, 180, 44, "TaskOrchestrator"),
    ("loc2",    560, 220, 160, 44, "Location Lock (CAS)"),
    ("queue2",  760, 220, 140, 44, "AgvTaskQueue"),
    ("s1",      90, 360, 90, 34, "Validate"),
    ("s2",      210, 360, 90, 34, "Lock"),
    ("s3",      330, 360, 90, 34, "Dispatch"),
    ("s4",      450, 360, 90, 34, "Wait"),
    ("s5",      570, 360, 90, 34, "Callback"),
    ("rcb",     80, 505, 180, 44, "RCS Callback Handler"),
    ("wcb",     340, 505, 180, 44, "WmsCallbackService"),
    ("done",    600, 505, 160, 44, "Notify WMS"),
]

arr2 = [
    (160, 152, 320, 130, "", ""),
    (410, 130, 580, 130, "", ""),
    (670, 152, 155, 220, "buffer", "5,3"),
    (755, 152, 390, 220, "instant", ""),
    (155, 264, 390, 264, "release", "5,3"),
    (390, 264, 560, 242, "", ""),
    (390, 264, 760, 264, "", ""),
    (760, 264, 135, 360, "", ""),
    (180, 377, 210, 377, "", ""),
    (300, 377, 330, 377, "", ""),
    (420, 377, 450, 377, "", ""),
    (540, 377, 570, 377, "", ""),
    (615, 394, 170, 505, "", ""),
    (260, 527, 340, 527, "", ""),
    (520, 527, 600, 527, "", ""),
    (680, 549, 160, 152, "complete", ""),
]

l2 = [
    {"t": "Sync flow"},
    {"t": "Async flow", "d": "5,3"},
    {"t": "Feedback"},
]

write_svg("task-flow.svg", "Task Dispatch Flow",
          "4-stage pipeline: WMS command to AGV execution and callback", W2, H2,
          con2, nd2, arr2, l2)


# =====================================================================
# DIAGRAM 3: Module Dependency Graph
# =====================================================================
W3, H3 = 960, 500

con3 = [
    (40, 90, 440, 105, "Foundation Layer"),
    (520, 90, 400, 105, "Domain Module Layer"),
    (200, 225, 560, 75, "Orchestration Layer"),
    (340, 330, 300, 75, "Application Layer"),
]

nd3 = [
    ("core_m", 50, 108, 200, 36, "wcs-core"),
    ("sdk_m",  290, 160, 160, 36, "wcs-strategy-sdk"),
    ("lock_m", 70, 160, 160, 36, "wcs-resource-lock"),
    ("cb_m",   290, 108, 170, 36, "wcs-reliable-callback"),
    ("re_m",   540, 108, 160, 36, "wcs-rule-engine"),
    ("ap_m",   730, 108, 160, 36, "wcs-accumulation-pool"),
    ("pl_m",   555, 160, 140, 36, "wcs-plc-starter"),
    ("rq_m",   730, 160, 160, 36, "wcs-robot-task-queue"),
    ("or_m",   280, 245, 280, 42, "wcs-orchestration"),
    ("app_m",  380, 350, 200, 42, "wcs-app"),
]

arr3 = [
    (230, 196, 250, 126, "", ""),
    (460, 126, 250, 126, "", ""),
    (540, 126, 250, 126, "", ""),
    (730, 126, 250, 126, "", ""),
    (695, 196, 250, 162, "", ""),
    (730, 196, 250, 162, "", ""),
    (620, 144, 450, 178, "", ""),
    (540, 144, 230, 178, "", ""),
    (730, 144, 420, 245, "", ""),
    (540, 144, 420, 245, "", ""),
    (730, 196, 420, 245, "", ""),
    (460, 144, 420, 245, "", ""),
    (230, 196, 420, 245, "", ""),
    (480, 350, 420, 287, "", ""),
    (580, 350, 695, 196, "", ""),
]

l3 = [
    {"t": "Dependency (arrow = depends on)"},
]

write_svg("module-dependency.svg", "Module Dependency Graph",
          "9 sub-modules + Strategy SDK - clean dependency direction", W3, H3,
          con3, nd3, arr3, l3)

print("\n=== ALL 3 DIAGRAMS REGENERATED ===")