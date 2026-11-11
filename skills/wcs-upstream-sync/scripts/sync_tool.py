#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
wcs-upstream-sync —— WCS Platform 上游→下游增量同步工具

子命令:
  release        上游执行: 打 sync tag + 生成 manifest + 变更文件 zip
  init-baseline  下游执行(仅首次): 建立内容基线, 标记哪些文件已被下游定制
  report         下游执行: 只读冲突报告, 不改任何文件
  apply          下游执行: 应用 AUTO 类变更(默认 dry-run, --yes 真执行)
                 --ack-only: 确认 agent 已手工合并的 REVIEW 文件

原理:
  baseline.json 记录"上次同步时每个文件的上游 hash"。
  - 下游当前内容 == baseline → 下游没动过 → 上游变了可直接覆盖 (AUTO-OVERWRITE)
  - 下游当前内容 != baseline → 下游有定制 → 只能合并 (REVIEW-*)
  - manifest 中有、下游没有 → 上游新增 → 直接落地 (AUTO-NEW)
  不依赖两个仓库共享 git 历史, 地址不同无影响。
"""
import argparse
import fnmatch
import hashlib
import json
import os
import shutil
import subprocess
import sys
import zipfile
from datetime import datetime
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
STATE_DIR_NAME = 'sync-state'


# ---------------- 基础工具 ----------------

def _utf8():
    for s in (sys.stdout, sys.stderr):
        try:
            s.reconfigure(encoding='utf-8')
        except Exception:
            pass


def find_git():
    g = shutil.which('git')
    if g:
        return g
    for p in (r'D:\Git\cmd\git.exe', r'C:\Program Files\Git\cmd\git.exe'):
        if Path(p).is_file():
            return p
    raise SystemExit('未找到 git, 请安装或加入 PATH')


def git(repo, *args):
    # core.quotepath=false: 非 ASCII 路径(如中文 bat 名)按原样输出, 不做八进制转义
    r = subprocess.run([find_git(), '-c', 'core.quotepath=false', '-C', str(repo), *args],
                       capture_output=True, text=True, encoding='utf-8', errors='replace')
    if r.returncode != 0:
        raise SystemExit(f'git {" ".join(args)} 失败:\n{r.stderr}')
    return r.stdout


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def load_json(p):
    with open(p, encoding='utf-8') as f:
        return json.load(f)


def save_json(p, obj):
    Path(p).parent.mkdir(parents=True, exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)


def load_rules():
    return load_json(SCRIPT_DIR / 'sync-rules.json')


def is_skip(rel, rules):
    low = rel.lower()
    return any(fnmatch.fnmatch(low, pat.lower()) for pat in rules.get('skip', []))


def norm(tag):
    return tag.replace('/', '-')


def state_dir(repo):
    return Path(repo) / STATE_DIR_NAME


def load_state(repo):
    p = state_dir(repo) / 'baseline.json'
    if p.exists():
        return load_json(p)
    return {'last_tag': None, 'applied': {}, 'custom': {}}


def save_state(repo, st):
    d = state_dir(repo)
    d.mkdir(exist_ok=True)
    save_json(d / 'baseline.json', st)


# ---------------- release (上游) ----------------

def list_tracked(repo):
    return [l.strip().replace('\\', '/') for l in git(repo, 'ls-files').splitlines() if l.strip()]


def diff_name_status(repo, prev):
    adds, mods, dels = set(), set(), set()
    for line in git(repo, 'diff', '--name-status', prev, 'HEAD').splitlines():
        if not line.strip():
            continue
        parts = line.split('\t')
        s = parts[0][0]
        if s in ('R', 'C'):
            dels.add(parts[1])
            adds.add(parts[2])
        elif s == 'A':
            adds.add(parts[1])
        elif s == 'M':
            mods.add(parts[1])
        elif s == 'D':
            dels.add(parts[1])
    return adds, mods, dels


def next_tag(repo):
    tags = [t for t in git(repo, 'tag', '-l', 'sync/*').splitlines() if t.strip()]
    today = datetime.now().strftime('%Y%m%d')
    n = 1
    for t in tags:
        if t.startswith(f'sync/{today}-'):
            try:
                n = max(n, int(t.rsplit('-', 1)[1]) + 1)
            except ValueError:
                pass
    return f'sync/{today}-{n:02d}'


def cmd_release(a):
    repo = Path(a.repo).resolve()
    rules = load_rules()
    # tools/sync/ 是 release 产物与工具目录, 其下一切改动不算脏 (不修改上游 .gitignore)
    raw = git(repo, '-c', 'core.quotepath=false', 'status', '--porcelain')
    def _is_sync(l):
        p = l[3:].strip().strip('"') if len(l) > 3 else ''
        return p.startswith('tools/sync/') or ' tools/sync/' in p
    dirty = [l for l in raw.splitlines()
             if l.strip() and not (l.startswith('?? tools/sync/') or _is_sync(l))]
    if dirty:
        raise SystemExit('上游工作区有未提交改动, 请先 commit 再 release:\n' + '\n'.join(dirty[:20]))
    tag = a.tag or next_tag(repo)
    all_tags = [t for t in git(repo, 'tag', '-l').splitlines() if t.strip()]
    if tag in all_tags:
        raise SystemExit(f'tag {tag} 已存在, 换个名字')
    prevs = sorted(t for t in all_tags if t.startswith('sync/'))
    prev = prevs[-1] if prevs else None
    head = git(repo, 'rev-parse', '--short', 'HEAD').strip()

    # manifest 和 zip 都是全量: 任何下游无论基线停在哪个 tag, apply 都能取到文件
    tracked = list_tracked(repo)
    if prev:
        adds, mods, dels = diff_name_status(repo, prev)
    else:
        adds, mods, dels = set(tracked), set(), set()

    files, zip_paths = {}, []
    for rel in sorted(tracked):
        p = repo / rel
        if not p.is_file():
            continue
        rel = rel.replace('\\', '/')
        skip = is_skip(rel, rules)
        status = 'added' if rel in adds else ('modified' if rel in mods else 'unchanged')
        files[rel] = {'hash': sha256_file(p), 'skip': skip, 'status': status}
        if not skip:
            zip_paths.append(rel)
    for rel in sorted(dels):
        rel = rel.replace('\\', '/')
        files[rel] = {'hash': None, 'skip': is_skip(rel, rules), 'status': 'deleted'}

    n_skip = sum(1 for v in files.values() if v['skip'] and v['status'] != 'deleted')
    manifest = {
        'tool': 'wcs-upstream-sync', 'format': 1,
        'tag': tag, 'prev_tag': prev, 'commit': head,
        'created': datetime.now().isoformat(timespec='seconds'),
        'counts': {'added': sum(1 for v in files.values() if v['status'] == 'added'),
                   'modified': sum(1 for v in files.values() if v['status'] == 'modified'),
                   'unchanged': sum(1 for v in files.values() if v['status'] == 'unchanged'),
                   'deleted': sum(1 for v in files.values() if v['status'] == 'deleted'),
                   'skip': n_skip,
                   'packaged': len(zip_paths)},
        'files': files,
    }
    out = repo / 'tools' / 'sync'
    out.mkdir(parents=True, exist_ok=True)
    # 固定文件名: 每次 release 覆盖, bat/下游永远取同一文件, 便于清理与判缺
    mpath = out / 'wcs-sync-manifest-latest.json'
    zpath = out / 'wcs-sync-latest-files.zip'
    save_json(mpath, manifest)
    with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_DEFLATED) as z:
        for rel in zip_paths:
            z.write(repo / rel, rel)
    if a.bundle:
        bpath = out / f'wcs-sync-{norm(tag)}.bundle'
        git(repo, 'bundle', 'create', str(bpath), '--all')
        print(f'bundle: {bpath}')
    git(repo, 'tag', tag)
    print(f'[release] tag={tag}  (prev={prev if prev else "无, 首次全量"})')
    print(f'  变更: +{manifest["counts"]["added"]} ~{manifest["counts"]["modified"]} '
          f'-{manifest["counts"]["deleted"]}  打包:{manifest["counts"]["packaged"]}  '
          f'跳过规则:{n_skip}  清单全量:{len(files)}')
    print(f'  （固定输出 latest, 会覆盖上一包; 需要 diff 两个版本时用 --tag 生成的 git tag 对比）')
    print(f'  manifest: {mpath}')
    print(f'  文件包:   {zpath}')


# ---------------- init-baseline (下游, 首次) ----------------

def cmd_init(a):
    m = load_json(a.manifest)
    down = Path(a.repo).resolve()
    st = load_state(down)
    if st.get('last_tag') and not a.force:
        raise SystemExit(f'基线已存在 ({st["last_tag"]}). 重建请加 --force')
    applied, custom = {}, {}
    for rel, mf in m['files'].items():
        if mf['status'] == 'deleted' or mf['hash'] is None:
            continue
        applied[rel] = mf['hash']
        if not mf['skip']:
            p = down / rel
            if p.exists() and sha256_file(p) != mf['hash']:
                custom[rel] = True
    save_state(down, {'upstream_commit': m['commit'], 'last_tag': m['tag'],
                      'applied': applied, 'custom': custom})
    print(f'[init-baseline] {m["tag"]}: 基线 {len(applied)} 个文件, '
          f'其中 {len(custom)} 个下游已定制(custom)')


# ---------------- 分类 ----------------

def classify(m, st, down):
    """返回 [(cat, path, note)]"""
    applied = st['applied']
    rows = []
    for rel, mf in sorted(m['files'].items()):
        if mf['status'] == 'deleted':
            if rel in applied:
                rows.append(('DELETE-UPSTREAM', rel, '上游已删除该文件'))
            continue
        local = down / rel
        local_hash = sha256_file(local) if local.is_file() else None
        base = applied.get(rel)
        if mf['skip']:
            note = '未变更' if base == mf['hash'] else '上游有变更(规则跳过, 需人工处理)'
            rows.append(('SKIP-UPSTREAM', rel, note))
            continue
        if base is None:
            if local_hash is None:
                rows.append(('AUTO-NEW', rel, '上游新增文件'))
            elif local_hash == mf['hash']:
                rows.append(('SAME', rel, '内容已一致'))
            else:
                rows.append(('REVIEW-NEW', rel, '下游已有同名文件且与上游不同'))
            continue
        if base == mf['hash']:
            if local_hash is None:
                rows.append(('AUTO-NEW', rel, '基线中存在但下游缺失, 补发'))
            else:
                rows.append(('UNCHANGED', rel, ''))
            continue
        if local_hash is None:
            rows.append(('LOCAL-DELETED', rel, '下游已删除, 将保持删除'))
        elif local_hash == mf['hash']:
            rows.append(('SAME', rel, '内容已一致'))
        elif local_hash == base:
            rows.append(('AUTO-OVERWRITE', rel, '下游自基线后未改动'))
        else:
            rows.append(('REVIEW-CHANGED', rel, '上下游都有改动, 需人工/agent 合并'))
    return rows


IGNORE_LOCAL_SCAN = ('.git', '.idea', 'logs', 'data', 'target', 'node_modules',
                     'dist', 'sync-state', 'sync', '.codebuddy')


def local_only_files(down, manifest_paths):
    out = []
    for root, dirs, names in os.walk(down):
        rel_root = str(Path(root).relative_to(down)).replace('\\', '/').strip('/')
        dirs[:] = [d for d in dirs
                   if d not in IGNORE_LOCAL_SCAN
                   and f'{rel_root}/{d}'.lstrip('/') != 'tools/sync']
        for n in names:
            rel = str(Path(root, n).relative_to(down)).replace('\\', '/')
            if rel not in manifest_paths:
                out.append(rel)
    return out


def cmd_report(a):
    m = load_json(a.manifest)
    down = Path(a.repo).resolve()
    st = load_state(down)
    if not st.get('last_tag'):
        raise SystemExit('下游尚无基线, 请先执行 init-baseline')
    rows = classify(m, st, down)
    counts = {}
    for c, _, _ in rows:
        counts[c] = counts.get(c, 0) + 1
    mpaths = set(m['files'])
    lo = local_only_files(down, mpaths) if a.detail else None
    if lo is not None:
        for rel in lo:
            rows.append(('LOCAL-ONLY', rel, '下游独有, 不参与同步'))
        counts['LOCAL-ONLY'] = len(lo)

    desc = {'AUTO-NEW': '直接新增(安全)', 'AUTO-OVERWRITE': '直接覆盖(下游未改,安全)',
            'REVIEW-NEW': '同名冲突,需合并', 'REVIEW-CHANGED': '双方都改过,需合并',
            'UNCHANGED': '上游无变化', 'SAME': '内容已一致', 'SKIP-UPSTREAM': '规则跳过',
            'DELETE-UPSTREAM': '上游删除', 'LOCAL-DELETED': '下游已删,保持删除',
            'LOCAL-ONLY': '下游独有文件'}
    order = ['AUTO-NEW', 'AUTO-OVERWRITE', 'REVIEW-NEW', 'REVIEW-CHANGED',
             'DELETE-UPSTREAM', 'LOCAL-DELETED', 'SKIP-UPSTREAM', 'UNCHANGED',
             'SAME', 'LOCAL-ONLY']
    lines = [f'# 同步报告  {m["tag"]} -> {down}', '',
             f'上游 commit: {m["commit"]}   基线: {st["last_tag"]}', '',
             '| 分类 | 数量 | 含义 |', '|---|---|---|']
    for c in order:
        if counts.get(c):
            lines.append(f'| {c} | {counts[c]} | {desc.get(c, "")} |')
    lines.append('')

    detail_cats = [c for c in order if c not in ('UNCHANGED', 'SAME') and counts.get(c)]
    for c in detail_cats:
        if c == 'LOCAL-ONLY' and not a.detail:
            continue
        lines.append(f'## {c} ({counts[c]})')
        for cat, rel, note in rows:
            if cat == c:
                lines.append(f'- `{rel}`' + (f'  -- {note}' if note else ''))
        lines.append('')

    rpt = state_dir(down) / f'report-{norm(m["tag"])}.md'
    state_dir(down).mkdir(exist_ok=True)
    with open(rpt, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))

    print(f'[report] {m["tag"]}')
    for c in order:
        if counts.get(c):
            print(f'  {c:<16} {counts[c]:>4}  {desc.get(c, "")}')
    if lo is not None:
        print(f'  下游独有文件 {len(lo)} 个(详见报告 LOCAL-ONLY 段)')
    print(f'  明细: {rpt}')


# ---------------- apply (下游) ----------------

def write_review_file(down, m, rows):
    rv = [r for r in rows if r[0] in ('REVIEW-NEW', 'REVIEW-CHANGED')]
    if not rv:
        return None
    lines = [f'# REVIEW 待合并清单  {m["tag"]}', '',
             '以下文件上下游都有改动/同名冲突, 需逐个三方合并。', '',
             '合并完成后执行: py sync_tool.py apply --repo <下游> --manifest <manifest> --ack-only', '']
    for cat, rel, note in rv:
        lines.append(f'- `{rel}` ({cat}) {note}')
    p = state_dir(down) / f'review-{norm(m["tag"])}.md'
    state_dir(down).mkdir(exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))
    return p


def cmd_apply(a):
    m = load_json(a.manifest)
    down = Path(a.repo).resolve()
    st = load_state(down)
    if not st.get('last_tag'):
        raise SystemExit('下游尚无基线, 请先执行 init-baseline')

    if a.ack_only:
        acked = []
        for rel, mf in m['files'].items():
            if mf['status'] == 'deleted' or mf['skip'] or mf['hash'] is None:
                continue
            base = st['applied'].get(rel)
            if base and base != mf['hash']:
                p = down / rel
                if p.is_file() and sha256_file(p) == mf['hash']:
                    st['applied'][rel] = mf['hash']
                    st['custom'][rel] = True
                    acked.append(rel)
        save_state(down, st)
        print(f'[ack] 已确认 {len(acked)} 个手工合并文件, 基线推进到 {m["tag"]}')
        for rel in acked:
            print(f'  {rel}')
        return

    rows = classify(m, st, down)
    zpath = a.zip
    znames = set()
    if zpath:
        with zipfile.ZipFile(zpath) as z:
            znames = set(z.namelist())
    else:
        needed = [rel for c, rel, _ in rows if c in ('AUTO-NEW', 'AUTO-OVERWRITE')]
        if needed:
            raise SystemExit('存在待写入文件但未提供 --zip')

    plan, skipped_review = [], []
    for cat, rel, note in rows:
        if cat == 'AUTO-NEW':
            plan.append((rel, '新增') if rel in znames else (rel, 'zip中缺失!'))
        elif cat == 'AUTO-OVERWRITE':
            p = down / rel
            if p.is_file() and sha256_file(p) == st['applied'][rel] and rel in znames:
                plan.append((rel, '覆盖'))
            else:
                skipped_review.append((rel, '执行前校验失败, 降级为 REVIEW'))
        elif cat in ('REVIEW-NEW', 'REVIEW-CHANGED'):
            skipped_review.append((rel, note))
        elif cat == 'LOCAL-DELETED':
            plan.append((rel, '保持删除'))

    mode = 'EXECUTE' if a.yes else 'DRY-RUN(加 --yes 执行)'
    print(f'[apply] {m["tag"]}  mode={mode}')
    for rel, act in plan:
        print(f'  [{act}] {rel}')
    if skipped_review:
        print(f'  --- REVIEW 跳过 {len(skipped_review)} 个 (不自动覆盖) ---')
        for rel, note in skipped_review:
            print(f'  [REVIEW] {rel}  {note}')
    if not a.yes:
        print('dry-run 结束, 未修改任何文件')
        return

    with zipfile.ZipFile(zpath) as z:
        for rel, act in plan:
            p = down / rel
            if act in ('新增', '覆盖'):
                p.parent.mkdir(parents=True, exist_ok=True)
                with z.open(rel) as src, open(p, 'wb') as dst:
                    dst.write(src.read())
                st['applied'][rel] = m['files'][rel]['hash']
                st['custom'].pop(rel, None)
            elif act == '保持删除':
                st['applied'].pop(rel, None)
                st['custom'].pop(rel, None)

    removed = []
    for rel, mf in m['files'].items():
        if mf['status'] == 'deleted' and rel in st['applied']:
            p = down / rel
            if p.is_file() and sha256_file(p) == st['applied'][rel]:
                p.unlink()
                removed.append(rel)
            st['applied'].pop(rel, None)
            st['custom'].pop(rel, None)

    st['last_tag'] = m['tag']
    st['upstream_commit'] = m['commit']
    save_state(down, st)

    state_dir(down).mkdir(exist_ok=True)
    hist = state_dir(down) / 'history.jsonl'
    with open(hist, 'a', encoding='utf-8') as f:
        f.write(json.dumps({'time': datetime.now().isoformat(timespec='seconds'),
                            'tag': m['tag'], 'applied': len(plan),
                            'review': len(skipped_review),
                            'removed': len(removed)}, ensure_ascii=False) + '\n')

    rvp = write_review_file(down, m, rows)
    if removed:
        tail = '...' if len(removed) > 8 else ''
        print(f'  已同步删除 {len(removed)} 个: {", ".join(removed[:8])}{tail}')
    if rvp:
        print(f'  REVIEW 清单: {rvp}')
    if (down / '.git').is_dir():
        print('  提示: 请检查后自行 git commit (工具不自动提交)')


# ---------------- 入口 ----------------

def main():
    _utf8()
    ap = argparse.ArgumentParser(description='wcs-upstream-sync')
    sub = ap.add_subparsers(dest='cmd', required=True)

    p = sub.add_parser('release', help='上游: 打 tag + 生成 manifest/zip')
    p.add_argument('--repo', required=True, help='上游仓库路径 (f:/wcs-platform)')
    p.add_argument('--tag', help='sync tag 名, 默认 sync/YYYYMMDD-NN 自动递增')
    p.add_argument('--bundle', action='store_true', help='同时生成 git bundle (可选)')
    p.set_defaults(fn=cmd_release)

    p = sub.add_parser('init-baseline', help='下游(首次): 建立基线')
    p.add_argument('--repo', required=True, help='下游项目路径')
    p.add_argument('--manifest', required=True, help='上游 manifest json')
    p.add_argument('--force', action='store_true', help='重建基线')
    p.set_defaults(fn=cmd_init)

    p = sub.add_parser('report', help='下游: 只读冲突报告')
    p.add_argument('--repo', required=True)
    p.add_argument('--manifest', required=True)
    p.add_argument('--detail', action='store_true', help='统计下游独有文件')
    p.set_defaults(fn=cmd_report)

    p = sub.add_parser('apply', help='下游: 应用 AUTO 类变更')
    p.add_argument('--repo', required=True)
    p.add_argument('--manifest', required=True)
    p.add_argument('--zip', help='上游文件包 (有 AUTO 写入时必填)')
    p.add_argument('--yes', action='store_true', help='真执行 (默认 dry-run)')
    p.add_argument('--ack-only', action='store_true', help='仅确认手工合并完成的 REVIEW 文件')
    p.set_defaults(fn=cmd_apply)

    a = ap.parse_args()
    a.fn(a)


if __name__ == '__main__':
    main()
