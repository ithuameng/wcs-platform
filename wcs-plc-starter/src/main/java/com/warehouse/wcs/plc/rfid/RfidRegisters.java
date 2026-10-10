package com.warehouse.wcs.plc.rfid;

/**
 * RFID 读写器寄存器地址常量（Modbus 保持寄存器，只读与保持寄存器同一地址空间）。
 *
 * <p>来源：Modbus RFID 读写器协议文档（2026-09 整理），所有地址可溯源：
 * <pre>
 *   0x0000-0x0079  配置类寄存器（支持 03/06/16 功能码）
 *   0x0080-0x0088  功能型寄存器（GPI/GPO/天线端口状态/重启/操作状态）
 *   0x018E         永久保存配置
 *   0x0190-0x0191  盘点触发与状态
 *   0x0200-0x027D  盘点结果数据区
 *   0x0300-0x0600  Bank 映射区（Reserved/EPC/TID/USER）
 * </pre>
 */
public final class RfidRegisters {

    private RfidRegisters() {
    }

    // ==================== 配置类寄存器（0x0000-0x0079） ====================

    /** 设备地址，默认 0x02 */
    public static final int DEVICE_ADDRESS = 0x0000;
    /** 串口配置：Bit0 RS232/RS485、Bit1-3 波特率、Bit4 数据位… */
    public static final int SERIAL_CONFIG = 0x0001;
    /** 单个天线盘点时长（ms，有效值 ≥50） */
    public static final int ANTENNA_INVENTORY_TIME = 0x0002;
    /** 盘点天线选择：Bit0-Bit15 对应天线 1-16 */
    public static final int ANTENNA_SELECTION = 0x0003;
    /** 读/写标签时使用的单个天线 */
    public static final int READ_WRITE_ANTENNA = 0x0004;
    /** 标签读写超时（ms，默认 1000） */
    public static final int TAG_ACCESS_TIMEOUT = 0x0005;
    /** 标签访问密码（高字） */
    public static final int TAG_PASSWORD_HIGH = 0x0006;
    /** 标签访问密码（低字） */
    public static final int TAG_PASSWORD_LOW = 0x0007;

    /** 天线发射功率起始（0x0020-0x003F，32 个：[天线1读,天线1写,天线2读,…天线16写]） */
    public static final int ANTENNA_POWER_START = 0x0020;
    /** 天线发射功率结束 */
    public static final int ANTENNA_POWER_END = 0x003F;

    /** 标签过滤器起始（0x0040-0x005F：启用/bank/起始地址/长度/特征数据） */
    public static final int TAG_FILTER_START = 0x0040;
    /** 标签过滤器结束 */
    public static final int TAG_FILTER_END = 0x005F;

    /** 盘点附加 Bank 数据起始（0x0060-0x0063：启用/bank/起始块/块数） */
    public static final int INVENTORY_BANK_START = 0x0060;
    /** 盘点附加 Bank 数据结束 */
    public static final int INVENTORY_BANK_END = 0x0063;

    /** Gen2 高级参数起始（0x0070-0x0079：天线唯一性/Bank 唯一性/最大 RSSI/Session/Q/Target…） */
    public static final int GEN2_START = 0x0070;
    /** Gen2 高级参数结束 */
    public static final int GEN2_END = 0x0079;

    // ==================== 功能型寄存器（0x0080-0x0088） ====================

    /** GPI 状态：Bit0-3 → GPI1-4，只读 */
    public static final int GPI_STATUS = 0x0080;
    /** GPO 状态：Bit0-3 → GPO1-4，只写 */
    public static final int GPO_STATUS = 0x0082;
    /** 天线端口状态：Bit0-15 → 天线 1-16，只读 */
    public static final int ANTENNA_PORT_STATUS = 0x0084;
    /** 重启寄存器：写 1 重启 */
    public static final int RESTART_REGISTER = 0x0086;
    /** 操作状态码：0=成功，非零=错误码，只读 */
    public static final int OPERATION_STATUS = 0x0088;

    // ==================== 配置保存 ====================

    /** 永久保存配置：写 1 保存当前配置 */
    public static final int SAVE_CONFIG = 0x018E;

    // ==================== 盘点功能寄存器（关键） ====================

    /**
     * 标签 EPC 数据字节数（读此寄存器触发盘点操作）。
     *
     * <p>读返回本批盘点数据总字节数（最大 250，含 0x0200/0x0201 头 4 字节）；
     * 0 表示本次无标签。
     */
    public static final int INVENTORY_DATA_LEN = 0x0190;
    /** 盘点操作状态：0=成功 */
    public static final int INVENTORY_STATUS = 0x0191;

    /** 当前批次标签个数（每批读取的头寄存器） */
    public static final int TAG_COUNT_REGISTER = 0x0200;
    /**
     * 下一批标签字节数（0=最后一批，每批读取的第 2 个头寄存器）；
     * 同时该地址也是标签数据区起点。
     */
    public static final int NEXT_BATCH_LEN = 0x0201;
    /** 标签数据区起始（0x0201-0x027D，存放盘点到的标签字节流） */
    public static final int TAG_DATA_START = 0x0201;
    /** 标签数据区结束 */
    public static final int TAG_DATA_END = 0x027D;

    // ==================== Bank 映射寄存器组 ====================

    /** 保留区（Reserved） */
    public static final int BANK_RESERVED_START = 0x0300;
    public static final int BANK_RESERVED_END = 0x0303;
    /** EPC 区 */
    public static final int BANK_EPC_START = 0x0310;
    public static final int BANK_EPC_END = 0x0330;
    /** TID 区（只读） */
    public static final int BANK_TID_START = 0x0340;
    public static final int BANK_TID_END = 0x0360;
    /** USER 区 */
    public static final int BANK_USER_START = 0x0400;
    public static final int BANK_USER_END = 0x0600;

    // ==================== 协议常量 ====================

    /** 单批标签数据最大字节数（协议上限） */
    public static final int MAX_TAG_DATA_BYTES = 250;
    /** 每批读取的头寄存器个数（0x0200 标签个数 + 0x0201 下一批长度） */
    public static final int BATCH_HEADER_REGISTERS = 2;
    /** 默认单个天线盘点时长（ms） */
    public static final int DEFAULT_INVENTORY_TIME_MS = 100;
    /** 默认盘点天线选择：Bit0-Bit3 对应天线 1-4（该设备为 4 天线读写器，全选） */
    public static final int DEFAULT_ANTENNA_MASK = 0x000F;
    /** 默认标签读写超时（ms） */
    public static final int DEFAULT_TAG_ACCESS_TIMEOUT = 1000;
}
