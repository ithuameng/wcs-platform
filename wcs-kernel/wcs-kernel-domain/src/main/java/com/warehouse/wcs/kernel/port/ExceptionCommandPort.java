package com.warehouse.wcs.kernel.port;

import com.warehouse.wcs.kernel.model.ExceptionView;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.TaskStep;

/**
 * 异常单命令端口：领域层只通过该接口记录/查询/处置异常单。
 */
public interface ExceptionCommandPort {

    ExceptionView report(ExceptionType type, String taskNo, Integer stepNo, String stepId,
                         String positionCode, String fromPosition, String toPosition, String description);

    ExceptionView reportStepFailed(TaskStep step, String reason);

    ExceptionView reportCompensationFailed(TaskStep step, String reason);

    ExceptionView getByNo(String exceptionNo);

    int autoResolveByStep(String taskNo, Integer stepNo, String stepId, String note);

    boolean hasOpenByPosition(String positionCode);

    ExceptionView resolve(String exceptionNo, String action, String params, String operator);
}
