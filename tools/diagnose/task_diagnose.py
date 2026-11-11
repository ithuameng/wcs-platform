#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""WCS 任务全生命周期诊断（日志驱动，纯标准库）

用法:
    py task_diagnose.py --code SYS-9A9D2374          诊断任务
    py task_diagnose.py --code B02-02-27-01          诊断货位（状态变更史）
    py task_diagnose.py --list                       列出日志里最近的任务号
    py task_diagnose.py --code X --log-dir "D:\\wcs\\logs"
    py task_diagnose.py --code X --full              时间线不聚合，逐行输出
"""
import argparse, gzip, os, re, sys
from datetime import datetime

if hasattr(sys.stdout, "reconfigure"):
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass

TS_RE = re.compile(r"^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})")
LINE_RE = re.compile(
    r"^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3} \[[^\]]*\]\s*([A-Z]+)\s+(\S+)\s+-\s?(.*)$")
LOC_FULL_RE = re.compile(r"^[A-Z]{1,3}\d{0,2}-\d{1,3}-\d{1,3}-\d{1,3}$")
LOC_RE = re.compile(r"\b[A-Z]{1,3}\d{0,2}-\d{1,3}-\d{1,3}-\d{1,3}\b")
PORT_RE = re.compile(r"\b(?:IN|OUT|BUF|CS)-\d{1,3}\b")
STEP_RE = re.compile(r"STEP_\d+")
AGV_RE = re.compile(r"(?:AGV\s*[=:]\s*|robotId[\"']?\s*[:=]\s*[\"']?)([A-Za-z0-9_\-]{2,24})")
TASKNO_RE = re.compile(r"\b([A-Z]{2,12}-[A-Za-z0-9]{4,24})\b")

# 事件识别表（顺序敏感：特殊项在前，"失败"兜底在后）
EVENTS = [
    ("编排失败", re.compile(r"编排失败\s*[:：]")),
    ("回滚", re.compile(r"回滚到蓄单池|回滚完成")),
    ("取消", re.compile(r"CANCELLED|已取消|取消成功|\[WMS-取消\]")),
    ("完成", re.compile(r"任务单完成|->\s*DONE|→\s*DONE|任务完成[:\s]")),
    ("完成回调", re.compile(r"任务完成回调")),
    ("出池", re.compile(r"订单出池")),
    ("入池", re.compile(r"订单入池|\[Ops-创建任务\]")),
    ("编排成功", re.compile(r"编排成功\s*[✓√(（]")),
    ("编排确认", re.compile(r"编排确认成功|已彻底移除")),
    ("预锁失败", re.compile(r"预锁失败")),
    ("预锁成功", re.compile(r"预锁成功|CAS锁定成功|CAS可重入|可重入")),
    ("步骤创建", re.compile(r"保存任务计划|任务计划持久化")),
    ("开始执行", re.compile(r"开始执行\s+Step\{")),
    ("下发", re.compile(r"直通下发|下发AGV|已下发|下发成功|add-order")),
    ("取货完成", re.compile(r"取货完成")),
    ("状态变更", re.compile(r"解锁并设置状态")),
    ("回调", re.compile(r"可靠回调|taskStatus|callback|Callback")),
    ("RCS回调", re.compile(r"rcsTaskResultBack|RCS回调|AGV回调")),
    ("异常", re.compile(
        r"校验失败|锁定失败|状态不匹配|不可搬运|状态不满足|不在允许列表|"
        r"策略链为空|资源不满足|位置不存在|区间校验失败|CAS锁定失败|"
        r"期望=|超时|Timeout|Connection|Connect timed")),
    ("失败", re.compile(r"FAILED|失败")),
]

# 报错文案 -> 根因 -> 处置（对齐 skills/wcs-task-diagnose 第 4 节）
ROOT_CAUSES = [
    (r"缓存区失败|无\s*FREE\s*位置可用",
     "目标/出库缓存区已满，没有 FREE 位置",
     "属正常兜底，但长期刷说明缓存区规划不足：扩缓存位、加快上架回调释放，或降低出库并发配额"),
    (r"预锁失败",
     "货位实际状态与任务预期不符，或已被其它任务锁定",
     "拿位号再诊断一次（输入货位号），看最后一次状态变更的责任任务；lockedBy 指向别人就转去诊断那个任务"),
    (r"已被其他任务锁定|lockedBy=",
     "目标货位被僵尸任务占用",
     "查出 lockedBy 对应任务并诊断；确认该任务已结束则对其取消或强制解锁"),
    (r"状态不匹配|状态不可搬运|源位状态",
     "WMS 认知与 WCS 货位实际状态不一致（多为托盘绑定丢失）",
     "核对实物：真搬过=WMS 数据滞后，补绑定；没搬过=异常释放，需回滚该位"),
    (r"目标位状态不满足",
     "目标位已被上一任务占用，且上一任务未写入 after 状态",
     "诊断上一任务是否完成回调；确认后修正目标位状态或换位重下发"),
    (r"区域校验失败|不在允许列表",
     "场景流向规则与货位 zone_type 不匹配",
     "查 t_scene_config 的 task_flow_rules 与货位区域配置是否被改"),
    (r"策略链为空|无可用策略",
     "策略链未配置或插件 jar 未上传",
     "查 t_scene_config 的 *_strategy_chain，确认插件已注册"),
    (r"资源不满足|接驳位",
     "接驳位/缓存区全部被占用",
     "查巷道接驳位启停状态与当前占用，必要时腾位"),
    (r"空架回流|直运巷道",
     "空架回库目标巷道不符合直运规则",
     "检查目标巷道是否为直运巷道，或调整回流规则"),
    (r"位置不存在|区间校验失败",
     "货位号不在系统 / from-to 与任务类型不匹配",
     "对比建库数据与 WMS 主数据；检查下发参数 from/to 是否颠倒"),
    (r"CAS锁定失败",
     "执行期锁竞争或状态被并发修改",
     "回滚已自动发生，检查回滚后位状态是否复原；并发高时看是否有重试"),
]

W = 78


def hr(ch="="):
    return ch * W


def parse_args():
    ap = argparse.ArgumentParser(add_help=True)
    ap.add_argument("--code", help="任务号或货位号")
    ap.add_argument("--log-dir", default=None, help="日志目录或单个日志文件")
    ap.add_argument("--list", action="store_true", help="列出最近的任务号")
    ap.add_argument("--full", action="store_true", help="时间线不聚合")
    ap.add_argument("--max-groups", type=int, default=60, help="控制台最多显示的时间线组数")
    ap.add_argument("--no-report", action="store_true", help="不生成报告文件")
    return ap.parse_args()


def default_log_dir():
    here = os.path.dirname(os.path.abspath(__file__))
    for cand in (os.path.join(here, "..", "..", "logs"),
                 os.path.join(here, "..", "logs"),
                 os.path.join(here, "logs"),
                 os.path.join(os.getcwd(), "logs")):
        if os.path.isdir(cand):
            return os.path.abspath(cand)
    return os.path.abspath(os.path.join(here, "..", "logs"))


def collect_files(target):
    """返回 [(排序键, 路径)]，旧文件在前、当前日志在最后"""
    if os.path.isfile(target):
        return [(datetime.max, target)]
    if not os.path.isdir(target):
        return []
    files = []
    names = os.listdir(target)
    has_agv = any(n.startswith("agv-wcs.log") for n in names)
    for n in names:
        low = n.lower()
        if not (low.endswith(".log") or low.endswith(".gz")):
            continue
        if has_agv and not n.startswith("agv-wcs.log"):
            continue
        if not has_agv and low.endswith(".gz"):
            continue
        p = os.path.join(target, n)
        m = re.search(r"\.(\d{4}-\d{2}-\d{2})\.\d+\.gz$", n)
        key = datetime.strptime(m.group(1), "%Y-%m-%d") if m else datetime.max
        files.append((key, p))
    files.sort(key=lambda x: (x[0], x[1]))
    return files


def iter_lines(path):
    try:
        if path.lower().endswith(".gz"):
            with gzip.open(path, "rt", encoding="utf-8", errors="replace") as f:
                for line in f:
                    yield line.rstrip("\r\n")
        else:
            with open(path, "r", encoding="utf-8", errors="replace") as f:
                for line in f:
                    yield line.rstrip("\r\n")
    except Exception as e:
        print(f"[警告] 读取失败 {path}: {e}")


def classify(msg):
    for key, pat in EVENTS:
        if pat.search(msg):
            return key
    return None


def split_line(line):
    """返回 (时间戳, 级别, 消息体)"""
    m = LINE_RE.match(line)
    t = TS_RE.match(line)
    if not m or not t:
        return None
    return t.group(1), m.group(1), m.group(3)


BAD_TASKS = {"WMS-TASK", "RCS-TASK", "AGV-TASK", "TASK-TASK", "TASK-NO"}


def is_taskno(t):
    """过滤掉 WMS-Task 这类 logger 名、纯字母串"""
    if LOC_FULL_RE.match(t):
        return False
    if not re.search(r"\d", t):
        return False
    return t.upper() not in BAD_TASKS


def norm_key(msg):
    s = re.sub(r"\d+", "#", msg)
    return s[:70]


def scan(code, files):
    """扫描全部日志，返回命中记录与关联信息"""
    res = {
        "entries": [], "stats": {}, "first": None, "last": None,
        "tasks": [], "locs": [], "ports": [], "steps": [], "agvs": [],
        "files": [], "lines": 0,
    }
    needle = code.lower()
    for _, path in files:
        n = 0
        for i, line in enumerate(iter_lines(path), 1):
            n += 1
            if needle not in line.lower():
                continue
            sp = split_line(line)
            if not sp:
                continue
            ts, level, msg = sp
            try:
                dt = datetime.strptime(ts, "%Y-%m-%d %H:%M:%S.%f")
            except ValueError:
                continue
            key = classify(msg) or "其它"
            res["entries"].append((dt, level, msg, key))
            res["stats"][key] = res["stats"].get(key, 0) + 1
            res["first"] = dt if res["first"] is None or dt < res["first"] else res["first"]
            res["last"] = dt if res["last"] is None or dt > res["last"] else res["last"]
            for t in TASKNO_RE.findall(msg):
                if is_taskno(t) and t not in res["tasks"]:
                    res["tasks"].append(t)
            for x in LOC_RE.findall(msg):
                if x not in res["locs"]:
                    res["locs"].append(x)
            for x in PORT_RE.findall(msg):
                if x not in res["ports"]:
                    res["ports"].append(x)
            for x in STEP_RE.findall(msg):
                if x not in res["steps"]:
                    res["steps"].append(x)
            for x in AGV_RE.findall(msg):
                if x.lower() not in ("null", "none") and x not in res["agvs"]:
                    res["agvs"].append(x)
        if n:
            res["lines"] += n
            res["files"].append((os.path.basename(path), n))
    res["entries"].sort(key=lambda e: e[0])
    return res


def root_causes(res):
    found = []
    seen = set()
    for _, _, msg, _ in res["entries"]:
        for pat, why, todo in ROOT_CAUSES:
            if re.search(pat, msg) and why not in seen:
                seen.add(why)
                found.append((why, todo, msg.strip()[:120]))
                break
    return found


def eps(entries, key):
    return [e for e in entries if e[3] == key]


def judge(res):
    """返回 (状态标记, 结论, [建议])"""
    has = set(res["stats"].keys())
    ent = res["entries"]
    adv = []

    if not ent:
        return "[?]", "日志中未找到该单号", [
            "确认单号拼写，或该单号发生在已归档的 .gz 日志之外",
            "本工具已自动解压 .gz 一并检索；若仍无，检查 --log-dir 是否指向正确目录",
        ]

    last_dt, _, last_msg, _ = ent[-1]

    if "取消" in has:
        why = ""
        if "编排失败" in has and "编排成功" not in has:
            why = (f"；取消前已出池 {res['stats'].get('出池', 0)} 次但始终未编排成功"
                   f"（根本原因见下方根因对照，取消只是结果）")
        return "[X]", "任务已取消（CANCELLED）" + why, [
            "确认取消来源：人工取消 / 蓄单池清理 / 上游 WMS 撤单",
            "若此前反复编排失败，先解决失败根因，否则重新下发仍会重演",
            "取消前若已锁定货位，核对货位是否已回滚释放（查 任务锁定中 → ? 是否残留）",
        ]

    if "完成" in has:
        if "回调" in has or "完成回调" in has:
            ok = any("响应" in e[2] and ("success\":true" in e[2] or "success:true" in e[2])
                     for e in ent)
            if ok or "完成回调" in has:
                return "[OK]", "任务已执行完成，回调已处理", []
            return "[OK]", "任务已执行完成，但回调响应需确认", [
                "在时间线末尾查 [回调] 行的响应体；success=false 说明 WMS 侧业务拒绝",
                "可查 t_wms_callback_retry（task_no = 本单号）看重试状态",
            ]
        adv.append("任务在 WCS 内已完成，但日志中未见回调记录")
        adv.append("核对 WMS 侧是否收到；必要时手工触发回调或查 t_wms_callback_retry")
        return "[!]", "任务已执行完成，回调可疑", adv

    if "编排失败" in has and "编排成功" not in has:
        n = res["stats"].get("编排失败", 0)
        cause = ""
        for _, _, msg, k in reversed(ent):
            if k == "编排失败" and "→" in msg:
                cause = msg.split("→", 1)[1].strip()
                break
        adv.append(f"该单反复出池→回滚共 {n} 次，最后一次原因：{cause or '见时间线'}")
        adv.append("编排失败不消耗任务，会留在蓄单池每轮重试（连续 50 次有安全阀）")
        return "[X]", "卡在编排阶段（出池即失败回滚）", adv

    if "编排成功" in has and "开始执行" not in has:
        return "[!]", "编排成功但未进入执行（下发给 RCS 前中断）", [
            "查编排成功到当前之间是否有异常堆栈",
            "查 AgvTaskQueue / RCS add-order 是否报连接错误",
        ]

    if "开始执行" in has and "取货完成" not in has:
        gap = (datetime.now() - last_dt).total_seconds()
        adv.append("已创建步骤但无取货完成：下发未成功，或 RCS 未回调")
        if gap > 300:
            adv.append(f"距最后一条日志已 {gap/60:.0f} 分钟，基本可判定卡死")
        adv.append("核对 stepId 与 RCS batchNumber 是否一致（不一致会永久卡）、agv_status 是否停在 3")
        return "[X]", "卡在执行阶段（已下发，无取货完成）", adv

    if "取货完成" in has and "完成" not in has:
        return "[!]", "取货已完成，但任务未收尾（放货/完成回调缺失）", [
            "查 FROM 位是否已提前释放、TO 位是否仍停在 任务锁定中",
            "若无放货行，确认 AGV 实际是否到位、RCS 是否回传完成",
        ]

    if "入池" in has and "出池" not in has:
        return "[..]", "仍在蓄单池排队，尚未被编排", [
            "查该巷道是否活跃（active=true）、配额是否被占满",
            "查是否被其它单的编排失败阻塞（同巷道资源竞争）",
        ]

    if "异常" in has or "失败" in has:
        return "[X]", "任务执行/校验阶段报错", [
            "见下方根因对照，按处置建议处理",
        ]

    return "[..]", "日志命中但流程不完整（可能是执行中，或日志已滚动）", [
        "稍后重跑；或确认日志覆盖时间范围是否包含该任务",
    ]

def group_timeline(entries):
    groups, idx = [], {}
    for dt, _, msg, key in entries:
        k = (key, norm_key(msg))
        if k in idx:
            g = groups[idx[k]]
            g["count"] += 1
            g["last"] = dt
        else:
            idx[k] = len(groups)
            groups.append({"first": dt, "last": dt, "key": key,
                           "msg": msg.strip(), "count": 1})
    return groups


def render_timeline(entries, full, max_groups):
    out = []
    if full:
        for dt, level, msg, key in entries:
            out.append(f" {dt.strftime('%m-%d %H:%M:%S')} [{key}] {msg.strip()[:110]}")
        return out
    groups = group_timeline(entries)
    for i, g in enumerate(groups):
        if i >= max_groups:
            out.append(f" ... 其余 {len(groups) - max_groups} 组已省略，见报告文件")
            break
        if g["count"] > 1:
            span = f"{g['first'].strftime('%m-%d %H:%M:%S')} ~ {g['last'].strftime('%H:%M:%S')}"
            cnt = f" ×{g['count']}"
        else:
            span = g["first"].strftime("%m-%d %H:%M:%S")
            cnt = ""
        out.append(f" {span:<31} [{g['key']}]{cnt} {g['msg'][:96]}")
    return out


def render_task(code, res, judge_res, causes, full, max_groups, log_target):
    out = ["", hr(), f" WCS 任务诊断报告    任务号: {code}", hr()]
    out.append(f" 日志目录 : {log_target}")
    if res["files"]:
        shown = ", ".join(f"{n}({c}行)" for n, c in res["files"][:6])
        more = "" if len(res["files"]) <= 6 else f" 等 {len(res['files'])} 个"
        out.append(f" 日志文件 : {shown}{more}")
    out.append(f" 命中行数 : {len(res['entries'])}")
    if res["first"] and res["last"]:
        dur = (res["last"] - res["first"]).total_seconds()
        out.append(f" 时间范围 : {res['first'].strftime('%Y-%m-%d %H:%M:%S')} ~ "
                   f"{res['last'].strftime('%H:%M:%S')}  (跨度 {dur:.1f}s)")
    st = res["stats"]
    order = ["入池", "出池", "编排失败", "回滚", "编排成功", "预锁成功", "预锁失败",
             "开始执行", "下发", "取货完成", "状态变更", "完成回调", "完成",
             "回调", "RCS回调", "异常", "失败", "取消"]
    parts = [f"{k}={st[k]}" for k in order if st.get(k)]
    if parts:
        out.append(" 事件统计 : " + ", ".join(parts))

    out += ["", hr("-"), " [时间线]  同事件已聚合，×N 为重复次数", hr("-")]
    out += render_timeline(res["entries"], full, max_groups)

    mark, concl, adv = judge_res
    out += ["", hr("-"), " [阶段判定]", hr("-")]
    out.append(f" {mark} {concl}")
    for a in adv:
        out.append(f"    - {a}")

    out += ["", hr("-"), " [根因对照与处置]", hr("-")]
    if causes:
        for why, todo, sample in causes:
            out.append(f" * 根因: {why}")
            out.append(f"   处置: {todo}")
            out.append(f"   依据: {sample}")
    else:
        out.append(" 未匹配到已知报错文案（无 WARN/ERROR 型失败特征）")

    out += ["", hr("-"), " [关联信息]", hr("-")]
    for label, lst in (("步骤ID", res["steps"]), ("货位", res["locs"]),
                       ("接驳位", res["ports"]), ("AGV", res["agvs"]),
                       ("关联任务", [t for t in res["tasks"] if t != code])):
        if lst:
            out.append(f" {label}: " + ", ".join(lst[:12]) + (" ..." if len(lst) > 12 else ""))
    out.append(" 提示: 输入位号可查该货位完整状态变更史（谁在何时改的、责任任务）")
    out.append(hr())
    return out


def render_location(code, res, log_target):
    out = ["", hr(), f" WCS 货位溯源报告    货位: {code}", hr()]
    out.append(f" 日志目录 : {log_target}")
    out.append(f" 命中行数 : {len(res['entries'])}")
    out += ["", hr("-"), " [状态变更史]", hr("-")]
    if not res["entries"]:
        out.append(" 未找到该货位的任何日志记录")
    for dt, _, msg, key in res["entries"]:
        if key in ("状态变更", "预锁成功", "预锁失败", "取货完成", "异常", "失败"):
            out.append(f" {dt.strftime('%m-%d %H:%M:%S')} [{key}] {msg.strip()[:110]}")

    out += ["", hr("-"), " [当前状态推断]", hr("-")]
    last_states = [(e[0], e[2]) for e in res["entries"] if e[3] == "状态变更"]
    if last_states:
        dt, msg = last_states[-1]
        out.append(f" 最后一次变更: {dt.strftime('%Y-%m-%d %H:%M:%S')}  {msg.strip()[:110]}")
        m = re.search(r"解锁并设置状态:\s*(\S+)\s*→\s*(\S+)", msg)
        if m:
            out.append(f" 推断当前状态: {m.group(2)}")
            if m.group(2) == "任务锁定中":
                out.append(" [红旗] 停在锁定中：若对应任务已 FAILED/CANCELLED，说明回滚未释放 = 无主锁")
    else:
        out.append(" 日志中无该位的状态变更记录")

    holders = [t for t in res["tasks"] if t != code]
    if holders:
        out += ["", hr("-"), " [责任任务]", hr("-")]
        out.append(" " + ", ".join(holders[:15]))
        out.append(" 逐个诊断上面的任务号，可定位是哪个任务漏了放货/回调")
    out.append(hr())
    return out


def list_codes(files, top=20):
    seen = {}
    for _, path in files[-2:]:
        for line in iter_lines(path):
            sp = split_line(line)
            if not sp:
                continue
            ts, _, msg = sp
            for t in TASKNO_RE.findall(msg):
                if not is_taskno(t):
                    continue
                seen.setdefault(t, [0, ts])
                seen[t][0] += 1
                seen[t][1] = ts
    rows = sorted(seen.items(), key=lambda kv: kv[1][1], reverse=True)[:top]
    out = ["", hr(), f" 日志中最近出现的任务号（Top {len(rows)}）", hr()]
    for t, (cnt, ts) in rows:
        out.append(f" {t:<18} 最后出现 {ts[:19]}   命中 {cnt} 行")
    out.append(hr())
    out.append(" 复制上面的单号，重新运行为诊断（或在本工具提示处输入）")
    return out


def write_report(lines, code):
    try:
        d = os.path.join(os.path.dirname(os.path.abspath(__file__)), "reports")
        os.makedirs(d, exist_ok=True)
        safe = re.sub(r"[^A-Za-z0-9_\-]", "_", code)
        p = os.path.join(d, f"diagnose-{safe}-{datetime.now():%Y%m%d-%H%M%S}.txt")
        with open(p, "w", encoding="utf-8-sig") as f:
            f.write("\n".join(lines) + "\n")
        return p
    except Exception as e:
        print(f"[警告] 报告写入失败: {e}")
        return None


def main():
    args = parse_args()
    target = os.path.abspath(args.log_dir) if args.log_dir else default_log_dir()
    files = collect_files(target)
    if not files:
        print(f"[错误] 日志目录下没有可读日志: {target}")
        print("       请用 --log-dir 指定，或把 logs 文件夹拖到 bat 图标上")
        return 1
    if args.list:
        print("\n".join(list_codes(files)))
        return 0
    if not args.code:
        print("[错误] 需要 --code <任务号|货位号>，或用 --list 查看最近任务号")
        return 1

    code = args.code.strip().replace(" ", "")
    if not code:
        print("[错误] 单号为空")
        return 1

    loc_mode = bool(LOC_FULL_RE.match(code))
    res = scan(code, files)

    if loc_mode:
        lines = render_location(code, res, target)
    else:
        jr = judge(res)
        causes = root_causes(res)
        lines = render_task(code, res, jr, causes, args.full, args.max_groups, target)

    if not res["entries"]:
        lines.append("")
        lines.append(" 已检索的日志文件（按时间从旧到新）:")
        for _, p in files:
            lines.append(f"   - {os.path.basename(p)}")
    if not args.no_report:
        rp = write_report(lines, code)
        if rp:
            lines.insert(len(lines) - 1, f" 报告已保存: {rp}")

    print("\n".join(lines))
    return 0 if res["entries"] else 2


if __name__ == "__main__":
    sys.exit(main())


