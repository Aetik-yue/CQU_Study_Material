package com.cqu.gradecloud.task;

import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.entity.BizTask;
import com.cqu.gradecloud.biz.score.vo.ImportStartVO;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.excel.ScoreExcelImporter;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.task.dto.ImportPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 成绩导入提交编排 Service（请求线程校验与建任务，异步交由 {@link ScoreImportAsyncRunner}）。
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreImportSubmitService {

    private static final Logger log = LoggerFactory.getLogger(ScoreImportSubmitService.class);

    private final DataScopeResolver dataScopeResolver;
    private final AcademicMetaFacade metaFacade;
    private final ScoreExcelImporter scoreExcelImporter;
    private final TaskService taskService;
    private final ScoreImportAsyncRunner scoreImportAsyncRunner;
    private final RemoteAuditPublisher auditPublisher;

    public ScoreImportSubmitService(DataScopeResolver dataScopeResolver,
                                    AcademicMetaFacade metaFacade,
                                    ScoreExcelImporter scoreExcelImporter,
                                    TaskService taskService,
                                    ScoreImportAsyncRunner scoreImportAsyncRunner,
                                    RemoteAuditPublisher auditPublisher) {
        this.dataScopeResolver = dataScopeResolver;
        this.metaFacade = metaFacade;
        this.scoreExcelImporter = scoreExcelImporter;
        this.taskService = taskService;
        this.scoreImportAsyncRunner = scoreImportAsyncRunner;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 提交 Excel 成绩导入任务并立即返回任务号与总行数。
     */
    public ImportStartVO submit(MultipartFile file, Long classId) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        if (metaFacade.getClassById(classId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件读取失败，请重新选择");
        }
        int totalRows;
        try {
            totalRows = scoreExcelImporter.quickCount(bytes);
        } catch (BizException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件无法解析：" + e.getMessage());
        }
        BizTask task = taskService.create(TaskService.TASK_TYPE_SCORE_IMPORT, user.getUserId(), totalRows);
        auditPublisher.publishSuccess("score", "score.import",
                "classId=" + classId + ",taskNo=" + task.getTaskNo() + ",total=" + totalRows, begin);
        scoreImportAsyncRunner.run(new ImportPayload(
                task.getId(), task.getTaskNo(), user.getUserId(), user.getUsername(),
                classId, bytes, totalRows));
        log.info("[score-import] submitted: taskNo={} classId={} total={} operator={}",
                task.getTaskNo(), classId, totalRows, user.getUsername());
        ImportStartVO vo = new ImportStartVO();
        vo.setTaskNo(task.getTaskNo());
        vo.setTotalRows(totalRows);
        return vo;
    }
}
