package com.warehouse.wcs.sdk.dto.request;

/**
 * 托盘绑定请求
 */
public class BindPalletRequest {
    private String positionCode;
    private String palletCode;

    public BindPalletRequest() {}

    public BindPalletRequest(String positionCode, String palletCode) {
        this.positionCode = positionCode;
        this.palletCode = palletCode;
    }

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }
}