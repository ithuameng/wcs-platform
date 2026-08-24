package com.warehouse.wcs.sdk.dto.request;

/**
 * 空架绑定请求
 */
public class BindRackRequest {
    private String positionCode;

    public BindRackRequest() {}

    public BindRackRequest(String positionCode) {
        this.positionCode = positionCode;
    }

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }
}