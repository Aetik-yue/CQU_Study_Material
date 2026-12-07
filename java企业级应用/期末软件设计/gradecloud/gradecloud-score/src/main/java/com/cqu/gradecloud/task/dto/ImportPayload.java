package com.cqu.gradecloud.task.dto;

/**
 * 导入任务异步载荷（提交线程 → taskExecutor 线程，M6）。
 *
 * <p>「先落 QUEUED 立即返回，解析在异步」契约的跨线程传递对象：提交时一次性
 * 备齐所有上下文（<strong>UserContext 是 ThreadLocal，异步线程取不到</strong>，
 * 故 operatorId/operatorName 在此快照），文件字节也在此从 MultipartFile 读出
 * （Tomcat 请求结束后会清理临时文件，必须物化到内存）。</p>
 *
 * <p>不可变语义（全 final + 构造注入）：载荷交出后只有 runner 一个消费者，
 * 不存在共享写；fileBytes 数组内容不被任何一方修改。</p>
 *
 * @author 20240395严浩睿
 */
public class ImportPayload {

    /** 任务行 id（biz_task.id） */
    private final Long taskId;

    /** 任务编号（biz_task.task_no，日志/事件凭据） */
    private final String taskNo;

    /** 发起人登录账号 id（sys_user.id，完成通知接收者） */
    private final Long operatorId;

    /** 发起人登录名（日志用） */
    private final String operatorName;

    /** 目标教学班 id（biz_class.id） */
    private final Long classId;

    /** xlsx 文件字节（提交时从 MultipartFile 读出，请求结束不失效） */
    private final byte[] fileBytes;

    /** 提交端 quickCount 得到的总行数（建任务行 total 列同值） */
    private final int totalRows;

    /**
     * 构造不可变载荷。
     *
     * @param taskId       任务行 id
     * @param taskNo       任务编号
     * @param operatorId   发起人登录账号 id
     * @param operatorName 发起人登录名
     * @param classId      目标教学班 id
     * @param fileBytes    xlsx 字节数组
     * @param totalRows    提交端计数的总行数
     */
    public ImportPayload(Long taskId, String taskNo, Long operatorId, String operatorName,
                         Long classId, byte[] fileBytes, int totalRows) {
        this.taskId = taskId;
        this.taskNo = taskNo;
        this.operatorId = operatorId;
        this.operatorName = operatorName;
        this.classId = classId;
        this.fileBytes = fileBytes;
        this.totalRows = totalRows;
    }

    /**
     * 获取任务行 id。
     *
     * @return 任务行 id
     */
    public Long getTaskId() {
        return taskId;
    }

    /**
     * 获取任务编号。
     *
     * @return 任务编号
     */
    public String getTaskNo() {
        return taskNo;
    }

    /**
     * 获取发起人登录账号 id。
     *
     * @return sys_user.id
     */
    public Long getOperatorId() {
        return operatorId;
    }

    /**
     * 获取发起人登录名。
     *
     * @return 登录名
     */
    public String getOperatorName() {
        return operatorName;
    }

    /**
     * 获取目标教学班 id。
     *
     * @return 教学班 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 获取 xlsx 文件字节。
     *
     * @return 文件字节数组（只读语义）
     */
    public byte[] getFileBytes() {
        return fileBytes;
    }

    /**
     * 获取提交端计数的总行数。
     *
     * @return 总行数
     */
    public int getTotalRows() {
        return totalRows;
    }
}
