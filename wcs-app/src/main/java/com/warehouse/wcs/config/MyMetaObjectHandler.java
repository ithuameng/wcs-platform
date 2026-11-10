package com.warehouse.wcs.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.warehouse.wcs.context.UserContext;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 自动填充（createTime / updateTime / createBy / updateBy）
 *
 * 时间恒为当前时间；操作人取自 UserContext（登录用户名，
 * 系统内部任务/回调/调度线程未登录时回退 "system"）。
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        this.strictInsertFill(metaObject, "createBy", String.class, UserContext.get());
        this.strictInsertFill(metaObject, "updateBy", String.class, UserContext.get());
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        this.strictUpdateFill(metaObject, "updateBy", String.class, UserContext.get());
    }
}
