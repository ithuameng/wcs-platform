package com.warehouse.wcs.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class RcsTaskReturnDto implements Serializable {

    private Integer code;

    private String msg;

    private Object data;

    public boolean checkResultSuccessValid() {
        return 0 == this.code;
    }

    public String toJson() {
        return cn.hutool.json.JSONUtil.toJsonStr(this);
    }
}
