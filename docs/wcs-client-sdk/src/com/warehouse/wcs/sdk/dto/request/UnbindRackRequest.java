package com.warehouse.wcs.sdk.dto.request;

/** 空架解绑请求 */
public class UnbindRackRequest {
    private String positionCode;
    public UnbindRackRequest() {}
    public UnbindRackRequest(String positionCode) { this.positionCode = positionCode; }
    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }
}