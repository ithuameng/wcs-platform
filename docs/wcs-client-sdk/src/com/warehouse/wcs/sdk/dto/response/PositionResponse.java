package com.warehouse.wcs.sdk.dto.response;

/**
 * 库位操作响应
 *
 * <p>绑定/解绑库位接口的响应。</p>
 */
public class PositionResponse extends WcsResponse {

    /** 仓位编码 */
    private String positionCode;

    /** 操作后的仓位状态（FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED） */
    private String currentState;

    /** 托盘条码（绑盘/解绑时返回） */
    private String palletCode;

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

    public String getCurrentState() { return currentState; }
    public void setCurrentState(String currentState) { this.currentState = currentState; }

    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }
}