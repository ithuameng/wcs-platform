# wcs-desktop 前端设计评审（Impeccable 标准）

> 评审对象：`wcs-desktop`（Vue 3 + Vite + TS + lucide-vue-next + echarts）
> 评审范围：视觉设计、设计系统一致性、可用性、可维护性
> 结论先行：**值得升级，且基础很好，不需要推翻重来。**

---

## 一、设计上下文确认（Design Context）

| 维度 | 事实 |
|---|---|
| 产品 | WCS Platform（连接 WMS 与 AGV/PLC 的仓库控制系统） |
| 目标用户 | 仓库调度员 / 设备运维人员（专业用户，高信息密度） |
| 场景 | 日常监控、任务调度、PLC 设备管理、告警处置，桌面端为主 |
| 使用频率 | 长时间驻留，轮询刷新（秒级~分钟级） |
| 竞品语境 | 工业组态软件（组态王/wincc）、现代 SaaS 监控面板 |

这决定了设计应偏 **"工程感 + 克制"**：信息优先、状态一眼可辨、夜间值班可读性、长时间不疲劳。

---

## 二、现状亮点（这些不要动）

1. **设计令牌系统完整**（`style.css`）：浅/暗双主题、色彩语义齐全、阴影层级、圆角、滚动条定制、`data-theme` 切换。这是整个前端最大的资产。
2. **工业金属面板横纹肌理**：`.card::after` 的 repeating-linear-gradient 是**真正的品牌细节**，让界面脱离"默认 AI 模板"。
3. **布局系统有想法**（`App.vue`）：品牌首屏、一级/二级菜单面板、面包屑、L/R 分屏、全屏、快捷键、菜单配置抽屉——远超一般后台 CRUD。
4. **交互设计亮点**：`PositionGrid` 与 `TaskMonitor` 的**跨页面联动高亮**、`PlcDashboard` 可拖拽 widget + localStorage 持久化、`useCountUp` 数字动画。
5. **工程化良好**：composables 复用、演示数据兜底、离线标识、echarts 按需注册（tree-shaking 正确）。

---

## 三、对照 Impeccable 原则的具体问题清单

### A. 字体与数字呈现（Typography）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| A1 | 全部依赖系统字体，无展示级字体层级 | `--font: Inter/Segoe UI/system-ui` + 雅黑，全站仅 13~14px | 缺"工程感"个性 |
| A2 | 等宽字体只用于代码块（`.mono`），**指标大数字没用数字字体** | 看板 KPI 用普通字体 | 工业监控数字是主角 |
| A3 | 数字非 `tabular-nums`，轮询刷新时**宽度抖动** | 各 KPI 卡无 `font-variant-numeric: tabular-nums` | 视觉跳动、干扰读数 |
| A4 | 字阶扁平：页面标题、区块标题、数值三级之间差距小 | 多处 `h3 16px` / 数值 24px | 层级张力不足 |

### B. 色彩系统（Color）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| B1 | `--primary: #2563eb`（Tailwind 默认蓝），品牌感弱 | `style.css` :root 变量 | 与 ZCNEST logo 橙色没有呼应，缺记忆点 |
| B2 | 语义色是 Tailwind 默认色（`#16a34a/#dc2626/#d97706`），可接受但无个性 | `style.css` 语义色 | 工业场景语义清晰优先，此项可容忍 |
| B3 | 暗色主题的 `--primary-soft` 用 rgba 叠加，与浅色语义不一致（可接受，但注意对比度） | `style.css` dark 段 | 低风险 |

**建议方向**：不需要换主色，而是**引入品牌橙（`#f97316` 级）作为 accent**，用在高亮状态/告警/logo 呼应上，形成"蓝=操作、橙=注意、红=危险"的叙事。

### C. 布局与视觉节奏（Layout & Rhythm）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| C1 | 卡片网格多为均匀 1fr 1fr，**缺少非对称节奏** | Home/PlcDashboard 的 grid | 看久了平 |
| C2 | KPI 卡没有"仪表感"：数字小、无状态色条 | Home 顶部 KPI | 与"监控看板"定位不符 |
| C3 | 表格页（ApiLog/DeviceManage/TaskMonitor 等）**各自手写 table + 分页**，无统一表格组件 | 各页面 scoped style | 一致性与维护成本 |

### D. 组件一致性（Design System）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| D1 | 全局只有 `.card/.btn/.badge/.input` 少量原子类，**页面级 scoped 样式重复**（`.panel`、`.widget`、表格样式各写一遍） | Home 的 `.panel-head/.panel-body`、PlcDashboard 的 `.widget` | 组件化程度不足 |
| D2 | 无统一 **Modal/Drawer 的标题栏规格**、无统一 **空状态组件** | 各处手写 | 可统一 |
| D3 | echarts 主题色解析（`cssVar()`）在 Home / PlcDashboard **重复实现** | 两文件各写一份 | 应抽到 composable |

### E. 动效与状态反馈（Motion & Feedback）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| E1 | 状态切换（连接↔断开）无强调过渡，KPI 数值更新无变化提示 | 各监控页 | 异常时不够"刺眼" |
| E2 | 已有 `fade/呼吸/spin`，但**缺 skeleton loading** | 全局无骨架屏 | 首次加载偏空 |
| E3 | 图标按钮多只有 `title` 无 `aria-label` | Drawer 关闭按钮等 | 无障碍小缺陷 |

### F. 无障碍与细节（Accessibility & Polish）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| F1 | `:focus` 样式仅 `.input/select` 有，**按钮/卡片无 focus-visible** | `style.css` | 键盘操作不可见 |
| F2 | 表格无斑马纹/列对齐规范 | 各表格 | 大表扫读累 |
| F3 | 无 `prefers-reduced-motion` 降级 | 全局 | 合规小项 |

---

## 四、升级建议（按优先级）

### P0 — 高性价比，2~3 天内可落地

1. **统一 KPI 数字字体与 tabular-nums**
   - 引入数字字体（如 `Barlow Condensed` 或 `JetBrains Mono` 用于大数字），加 `font-variant-numeric: tabular-nums;`
   - 消除刷新抖动，指标立刻有"工业感"。
2. **抽取 echarts 主题 composable**
   - 把 `cssVar()` + `resolveThemeColors()` 收敛为 `useChartTheme()`，双主题切换时自动生效。
3. **补充按钮/卡片的 `:focus-visible` + `aria-label`**
   - 无障碍与键盘操作一次补齐。
4. **数值变化动画**
   - 复用已有 `useCountUp`，对 KPI 卡数值统一加 count-up + 状态色闪烁（涨/跌/危险阈值变色）。

### P1 — 中期，1~2 周

5. **引入品牌橙 accent 并建立色彩叙事**
   - 新增 `--accent-brand: #f97316`，用于：logo 呼应、高亮状态、告警脉冲、进度条强调。
   - 保持"蓝=操作、橙=注意、红=危险"三色叙事贯穿所有页面。
6. **统一表格组件 `DataTable.vue`**
   - 收敛分页、筛选条、斑马纹、列对齐、空状态、加载骨架。
   - 一次性替换 ApiLog/DeviceManage/ProductManage/TaskMonitor 的手写表格。
7. **统一空状态 + Skeleton**
   - 做 `EmptyState.vue`（图标+文案+动作）与 `SkeletonBlock.vue`。
8. **KPI 卡片升级为"仪表感"**
   - 卡片加左侧状态色条（成功/告警/危险），数字更大（36~48px），配迷你趋势 sparkline（已有 buffer 数据，顺手做）。

### P2 — 进阶，按需

9. **页面级视觉节奏**
   - 让 dashboard 用 12 列网格 + 非对称布局（feature 卡跨 2 列），打破均匀网格。
10. **prefers-reduced-motion 降级**
    - 全局媒体查询，动效降级为静态。
11. **暗色模式对比度复核**
    - 对 `--primary-soft` 等 rgba 语义色做 AA 对比度检查。

---

## 五、不建议做的事

- **不要推翻现有令牌系统**：双主题 CSS 变量是资产，重做成本高、收益低。
- **不要换全家桶 UI 库**（Element/Naive）：现有自绘风格有品牌肌理，引入第三方库会破坏一致性。
- **不要为"好看"牺牲信息密度**：这是专业监控系统，不是营销页。

---

## 六、一句话结论

> 可以升级，且应当升级。方向不是"改头换面"，而是 **"打磨工程感 + 强化品牌记忆 + 收敛组件重复"**：先做 P0 的四件事（数字字体、图表主题、无障碍、数值动画），两周内可见明显提升。
