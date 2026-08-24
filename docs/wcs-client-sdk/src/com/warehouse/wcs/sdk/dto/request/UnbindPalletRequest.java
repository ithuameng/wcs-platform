package com.warehouse.wcs.sdk.dto.request;

/** 托盘解绑请求 */
public class UnbindPalletRequest {
    private String positionCode;
    private String palletCode; // 可选，传入则校验

    public UnbindPalletRequest() {}
    public UnbindPalletRequest(String positionCode) { this.positionCode = positionCode; }
    public UnbindPalletRequest(String positionCode, String palletCode) {
        this.positionCode = positionCode;
        this.palletCode = palletCode;
    }

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }
}