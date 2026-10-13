package com.warehouse.wcs.constant;

public interface CommonConst {

    /**
     * RCS订单类型
     */
    interface RCS_TYPE {

        /**
         * 搬运
         */
        String TRANSPORT = "TRANSPORT";

        /**
         * 取货
         */
        String LOAD = "LOAD";

        /**
         * 卸货
         */
        String UNLOAD = "UNLOAD";

        /**
         * 移动
         */
        String MOVE = "MOVE";
    }

    /**
     * AGV 机器人标签（下发给 RCS 区分 AGV 类型）
     */
    interface ROBOT_TAG {

        /** 潜伏 AGV */
        String LATENT = "2";

        /** 搬运 AGV */
        String CARRY = "1";
    }
}
