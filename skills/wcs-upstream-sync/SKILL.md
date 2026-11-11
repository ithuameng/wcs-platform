---

name: wcs-upstream-sync

description: WCS Platform 上游→下游增量同步工具。当用户要求"同步 wcs-platform 更新到下游项目（如 zjg-frfm-wcs）"、"生成同步包/release"、"应用上游更新"、"看这次同步有什么冲突"、"把平台新功能同步给定制项目"时使用。覆盖：上游打 sync tag 生成 manifest+zip；下游建立基线、只读冲突报告、应用可自动合并的变更（AUTO），冲突文件（REVIEW）由 agent 逐个三方合并后 ack。

---

# WCS Upstream Sync

## 概念

- **上游** `F:\wcs-platform`：基准平台，所有下游由它 copy 而来。
- **下游**（当前已知：`E:\张家港富瑞阀门\zjg-frfm-wcs`）：copy 后做了项目定制。
- 同步不依赖两仓库共享 git 历史（地址不同无影响），靠 **内容 hash 基线** 判定：

| 分类 | 判定 | 动作 |
|---|---|---|
| AUTO-NEW | 上游新增、下游不存在 | 直接落地 |
| AUTO-OVERWRITE | 下游自基线后未改动 | 直接覆盖 |
| REVIEW-NEW / REVIEW-CHANGED | 下游有同名定制文件 / 双方都改过 | **禁止覆盖**，agent 三方合并后 ack |
| SKIP-UPSTREAM | 命中 sync-rules.json（pom/yml/sql/docs/README 等） | 永不自动同步，报告给用户人工决策 |
| DELETE-UPSTREAM / LOCAL-DELETED | 上游或下游删除 | apply 时保持删除并推进基线 |

- python 用 `py`（3.11，无 pip 依赖，纯标准库）。
- git 用 `D:\Git\cmd\git.exe`（不在 PATH，脚本已内置回退）。

## 文件

- 脚本：`~/.codebuddy/skills/wcs-upstream-sync/scripts/sync_tool.py`
- 排除规则：`~/.codebuddy/skills/wcs-upstream-sync/scripts/sync-rules.json`
- 双击工具：`tools/sync/bat/`（1-生成同步包 / 2-下游建档 / 3-检查冲突 / 4-应用同步，`下游项目.txt` 为项目注册表）
- 产物：上游 `<repo>/tools/sync/` 下**固定名**的 `wcs-sync-manifest-latest.json` + `wcs-sync-latest-files.zip`（每次 release 覆盖）。**manifest 永远含全量文件清单**（任何新下游随时 init-baseline），zip 只装本次增量；历史版本由 git tag 承载，产物文件可随时删除，同步进度记录在下游 `sync-state/baseline.json`
- 下游状态：`<下游>/sync-state/`（baseline.json / report-*.md / review-*.md / history.jsonl）

## 命令速查

```powershell
# 1. 上游 release（要求工作区干净；tag 自动 sync/YYYYMMDD-NN 递增）
py "$env:USERPROFILE\.codebuddy\skills\wcs-upstream-sync\scripts\sync_tool.py" release --repo f:/wcs-platform

# 2. 下游首次：建立基线（只读判定，不改文件）
py ...sync_tool.py init-baseline --repo "E:/张家港富瑞阀门/zjg-frfm-wcs" --manifest <manifest路径>

# 3. 下游只读报告
py ...sync_tool.py report --repo <下游> --manifest <manifest路径>

# 4. 应用（默认 dry-run；--yes 才真写）
py ...sync_tool.py apply --repo <下游> --manifest <m> --zip <zip路径>

# 5. agent 手工合并 REVIEW 后，确认基线推进
py ...sync_tool.py apply --repo <下游> --manifest <m> --ack-only
```

## Agent 工作流（用户说"同步最新 wcs 到 xxx"时）

1. **上游**：`git status` 必须干净（有未提交改动就提示用户先提交）。执行 `release`，记下 manifest 与 zip 的绝对路径。
2. **下游**：若 `sync-state/baseline.json` 不存在 → 先 `init-baseline`（并告知用户这是首次建档）。
3. `report` 查看冲突面，向用户汇报 AUTO / REVIEW / SKIP 数量。
4. `apply`（默认 dry-run 先看计划）→ 确认无误后 `--yes`。
5. **REVIEW 文件**：逐个读 zip 内上游新版（可用 python zipfile 读）+ 下游现状 → 理解双方意图做三方合并（注意 import/方法签名/前端组件 props 等上下文一致性），合并完成后跑 `apply --ack-only`。
6. SKIP-UPSTREAM 有"上游有变更"条目时，逐条告知用户（如 pom 依赖变化、sql 结构变化），由用户决定是否人工搬。
7. 最后提示用户：下游自行 `git commit`（工具不自动提交）+ 编译验证。

## 安全规则（必须遵守）

- 永远不覆盖 REVIEW 分类文件；REVIEW 合并前先读下游文件全文，理解定制意图。
- 永不修改 skip 规则命中的文件（pom.xml、application*.yml、*.sql、docs、README、package.json、vite.config 等）。
- 不自动 git commit / push；改动留给用户确认。
- apply 必须先 dry-run 看计划，再 `--yes`。
- 上游 release 前发现未提交改动：停下来问用户，不要代提交。

## 编码与路径注意

- 下游路径含中文（张家港富瑞阀门），脚本已用 utf-8 处理；PowerShell 5.1 终端可能乱码，**报表以写入的 md 文件为准**（UTF-8）。
- manifest/zip 跨盘直接引用绝对路径即可，无需拷贝。
- 路径分隔符一律用 `/`。
