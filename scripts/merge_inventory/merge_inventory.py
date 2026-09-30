"""
WMS 库存导出.xlsx → WCS 库位管理.csv 自动匹配更新
用法: 双击 合并库存.bat 自动运行
"""
import csv, os, sys
import openpyxl

def main(wms_xlsx, wcs_csv, out_csv):
    print("=" * 54)
    print("   WMS 库存 → WCS 库位管理  匹配更新工具")
    print("=" * 54)

    if not os.path.isfile(wms_xlsx):
        print(f"\n[错误] 找不到 WMS 库存文件：{wms_xlsx}")
        print("请将 库存导出.xlsx 放到本脚本同一目录下")
        input("\n按 Enter 键退出...")
        return False
    if not os.path.isfile(wcs_csv):
        print(f"\n[错误] 找不到 WCS 库位管理文件：{wcs_csv}")
        print("请将 库位管理_xxx.csv 放到本脚本同一目录下")
        input("\n按 Enter 键退出...")
        return False

    # 1. 读取 WMS Excel
    print(f"\n[1/3] 读取 WMS 库存：{os.path.basename(wms_xlsx)} ...", end=" ")
    wb = openpyxl.load_workbook(wms_xlsx, read_only=True, data_only=True)
    ws = wb.active
    headers = [c.value for c in next(ws.iter_rows(min_row=1, max_row=1))]
    loc_idx = headers.index("货位")
    lpn_idx = headers.index("LPN")
    wms_map = {}
    for row in ws.iter_rows(min_row=2, values_only=True):
        loc = str(row[loc_idx]).strip() if row[loc_idx] else ""
        lpn = str(row[lpn_idx]).strip() if row[lpn_idx] else ""
        if loc and lpn:
            wms_map[loc] = lpn
    wb.close()
    print(f"完成（{len(wms_map)} 条库存记录）")

    # 2. 读取 WCS CSV（自动检测编码）
    print(f"[2/3] 读取 WCS 库位：{os.path.basename(wcs_csv)} ...", end=" ")
    csv_headers = None
    rows = None
    for enc in ["utf-8-sig", "gbk", "utf-8"]:
        try:
            with open(wcs_csv, encoding=enc, newline="") as f:
                reader = csv.reader(f)
                csv_headers = next(reader)
                rows = list(reader)
            break
        except (UnicodeDecodeError, UnicodeError):
            continue
    if csv_headers is None:
        print("\n[错误] 无法解码 WCS CSV 文件")
        input("\n按 Enter 键退出...")
        return False

    code_idx = csv_headers.index("库位编码")
    status_idx = csv_headers.index("状态")
    tray_idx = csv_headers.index("托盘码")

    updated = 0
    wcs_codes = set()
    for row in rows:
        code = row[code_idx].strip()
        wcs_codes.add(code)
        if code in wms_map:
            row[tray_idx] = wms_map[code]
            row[status_idx] = "有货"
            updated += 1
    print(f"完成（共 {len(rows)} 条库位）")

    # 3. 输出
    print(f"[3/3] 写出合并结果：{os.path.basename(out_csv)} ...", end=" ")
    with open(out_csv, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(csv_headers)
        writer.writerows(rows)
    print("完成")

    # 统计
    unmatched = set(wms_map.keys()) - wcs_codes
    print()
    print(f"    匹配成功：{updated} 条")
    print(f"    未匹配库存货位：{len(unmatched)} 个", end="")
    if unmatched:
        print(f" → {', '.join(sorted(unmatched))}")
    else:
        print()
    print(f"\n    输出文件：{out_csv}")
    input("\n按 Enter 键退出...")


if __name__ == "__main__":
    # 默认与本脚本同目录
    script_dir = os.path.dirname(os.path.abspath(__file__))
    # 自动查找 库位管理_*.csv（取第一个）
    csv_files = [f for f in os.listdir(script_dir) if f.startswith("库位管理_") and f.endswith(".csv")]
    wcs_csv = os.path.join(script_dir, csv_files[0]) if csv_files else ""
    wms_xlsx = os.path.join(script_dir, "库存导出.xlsx")
    out_csv = os.path.join(script_dir, "库位管理_合并库存.csv")

    # 支持命令行参数覆盖（调试用）：python merge_inventory.py wms.xlsx wcs.csv [-o out.csv]
    if len(sys.argv) >= 3:
        wms_xlsx = sys.argv[1]
        wcs_csv = sys.argv[2]
        if len(sys.argv) >= 4 and sys.argv[3] != "-o":
            out_csv = sys.argv[3]
        for i, a in enumerate(sys.argv):
            if a == "-o" and i + 1 < len(sys.argv):
                out_csv = sys.argv[i + 1]

    main(wms_xlsx, wcs_csv, out_csv)