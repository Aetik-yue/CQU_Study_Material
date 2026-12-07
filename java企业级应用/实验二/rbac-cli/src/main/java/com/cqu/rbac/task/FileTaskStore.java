package com.cqu.rbac.task;

import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.common.exception.DaoException;
import com.cqu.rbac.domain.entity.BizTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文件任务存储：任务记录以 TSV 形式持久化到本地文件（默认 data/tasks/tasks.tsv）。
 * <p>实现要点：</p>
 * <ul>
 *   <li>启动时全量加载到内存，变更后整体落盘（数据量小，简单可靠）；</li>
 *   <li>所有公开方法 synchronized，返回副本，避免 UI 与工作线程共享可变对象；</li>
 *   <li>字段中的制表符/换行/反斜杠做转义，保证一行一条记录。</li>
 * </ul>
 */
public class FileTaskStore implements TaskStore {

    private static final Logger log = LoggerFactory.getLogger(FileTaskStore.class);

    /** 字段顺序（与 persist/load 保持一致） */
    private static final int FIELD_COUNT = 18;

    private final Path file;
    private final Map<Long, BizTask> tasks = new LinkedHashMap<>();
    private long nextId = 1;

    public FileTaskStore(Path file) {
        this.file = file;
        load();
        log.info("文件任务存储已加载：{} 条，路径 {}", tasks.size(), file.toAbsolutePath());
    }

    // ---------------- 公开接口 ----------------

    @Override
    public synchronized BizTask save(BizTask task) {
        LocalDateTime now = LocalDateTime.now();
        if (task.getCreateTime() == null) {
            task.setCreateTime(now);
        }
        task.setUpdateTime(now);
        if (task.getId() == null) {
            task.setId(nextId++);
        } else {
            nextId = Math.max(nextId, task.getId() + 1);
        }
        tasks.put(task.getId(), task.copy());
        persist();
        return task.copy();
    }

    @Override
    public synchronized void update(BizTask task) {
        if (task == null || task.getId() == null || !tasks.containsKey(task.getId())) {
            throw new DaoException("任务不存在：id=" + (task == null ? null : task.getId()));
        }
        task.setUpdateTime(LocalDateTime.now());
        tasks.put(task.getId(), task.copy());
        persist();
    }

    @Override
    public synchronized BizTask findById(Long id) {
        BizTask task = tasks.get(id);
        return task == null ? null : task.copy();
    }

    @Override
    public synchronized BizTask findByTaskNo(String taskNo) {
        if (taskNo == null) {
            return null;
        }
        for (BizTask task : tasks.values()) {
            if (taskNo.equals(task.getTaskNo())) {
                return task.copy();
            }
        }
        return null;
    }

    @Override
    public synchronized List<BizTask> list(Long requesterId, boolean all, int limit) {
        List<BizTask> allTasks = new ArrayList<>(tasks.values());
        allTasks.sort((a, b) -> Long.compare(b.getId(), a.getId()));
        List<BizTask> result = new ArrayList<>();
        for (BizTask task : allTasks) {
            if (result.size() >= limit) {
                break;
            }
            if (all || (requesterId != null && requesterId.equals(task.getRequesterId()))) {
                result.add(task.copy());
            }
        }
        return result;
    }

    @Override
    public synchronized long countByStatus(Long requesterId, boolean all, BizTaskStatus status) {
        long count = 0;
        for (BizTask task : tasks.values()) {
            if (!all && (requesterId == null || !requesterId.equals(task.getRequesterId()))) {
                continue;
            }
            if (status == null || status == task.getStatus()) {
                count++;
            }
        }
        return count;
    }

    @Override
    public synchronized long countCompletedToday(Long requesterId, boolean all) {
        LocalDate today = LocalDate.now();
        long count = 0;
        for (BizTask task : tasks.values()) {
            if (!all && (requesterId == null || !requesterId.equals(task.getRequesterId()))) {
                continue;
            }
            if (task.getStatus() == BizTaskStatus.SUCCESS
                    && task.getFinishedAt() != null
                    && today.equals(task.getFinishedAt().toLocalDate())) {
                count++;
            }
        }
        return count;
    }

    @Override
    public synchronized int markInterrupted() {
        int changed = 0;
        LocalDateTime now = LocalDateTime.now();
        for (BizTask task : tasks.values()) {
            if (task.getStatus() == BizTaskStatus.PENDING || task.getStatus() == BizTaskStatus.RUNNING) {
                task.setStatus(BizTaskStatus.CANCELLED);
                task.setErrorMessage("程序重启，任务中断");
                task.setFinishedAt(now);
                task.setUpdateTime(now);
                changed++;
            }
        }
        if (changed > 0) {
            persist();
        }
        return changed;
    }

    @Override
    public String mode() {
        return "file";
    }

    // ---------------- 加载 / 落盘 ----------------

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line == null || line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split("\t", -1);
                if (f.length < FIELD_COUNT) {
                    log.warn("跳过格式不正确的任务记录：{}", line);
                    continue;
                }
                Long id = parseLong(f[0]);
                if (id == null) {
                    continue;
                }
                BizTask task = new BizTask();
                task.setId(id);
                task.setTaskNo(unescape(f[1]));
                task.setTaskName(unescape(f[2]));
                task.setTaskType(unescape(f[3]));
                task.setPeriod(unescape(f[4]));
                task.setDetailRows(parseInt(f[5], 200));
                task.setRequesterId(parseLong(f[6]));
                task.setRequesterName(unescape(f[7]));
                task.setStatus(BizTaskStatus.of(unescape(f[8])));
                task.setProgress(parseInt(f[9], 0));
                task.setResultPath(unescape(f[10]));
                task.setResultSummary(unescape(f[11]));
                task.setErrorMessage(unescape(f[12]));
                task.setStartedAt(parseTime(f[13]));
                task.setFinishedAt(parseTime(f[14]));
                task.setDurationMs(parseLong(f[15]));
                task.setCreateTime(parseTime(f[16]));
                task.setUpdateTime(parseTime(f[17]));
                tasks.put(id, task);
                nextId = Math.max(nextId, id + 1);
            }
        } catch (IOException e) {
            throw new DaoException("读取任务文件失败：" + file.toAbsolutePath(), e);
        }
    }

    private void persist() {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            StringBuilder sb = new StringBuilder();
            sb.append("#id\ttaskNo\ttaskName\ttaskType\tperiod\tdetailRows\trequesterId\trequesterName\t")
                    .append("status\tprogress\tresultPath\tresultSummary\terrorMessage\tstartedAt\t")
                    .append("finishedAt\tdurationMs\tcreateTime\tupdateTime\n");
            for (BizTask t : tasks.values()) {
                sb.append(t.getId()).append('\t')
                        .append(escape(t.getTaskNo())).append('\t')
                        .append(escape(t.getTaskName())).append('\t')
                        .append(escape(t.getTaskType())).append('\t')
                        .append(escape(t.getPeriod())).append('\t')
                        .append(t.getDetailRows() == null ? 200 : t.getDetailRows()).append('\t')
                        .append(t.getRequesterId() == null ? "" : t.getRequesterId()).append('\t')
                        .append(escape(t.getRequesterName())).append('\t')
                        .append(t.getStatus() == null ? BizTaskStatus.PENDING.name() : t.getStatus().name()).append('\t')
                        .append(t.getProgress() == null ? 0 : t.getProgress()).append('\t')
                        .append(escape(t.getResultPath())).append('\t')
                        .append(escape(t.getResultSummary())).append('\t')
                        .append(escape(t.getErrorMessage())).append('\t')
                        .append(formatTime(t.getStartedAt())).append('\t')
                        .append(formatTime(t.getFinishedAt())).append('\t')
                        .append(t.getDurationMs() == null ? "" : t.getDurationMs()).append('\t')
                        .append(formatTime(t.getCreateTime())).append('\t')
                        .append(formatTime(t.getUpdateTime())).append('\n');
            }
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DaoException("写入任务文件失败：" + file.toAbsolutePath(), e);
        }
    }

    // ---------------- 字段转义 / 解析 ----------------

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescape(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case 't':
                        sb.append('\t');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 'n':
                        sb.append('\n');
                        break;
                    case '\\':
                        sb.append('\\');
                        break;
                    default:
                        sb.append('\\').append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static Long parseLong(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int parseInt(String value, int defaultValue) {
        Long parsed = parseLong(value);
        return parsed == null ? defaultValue : parsed.intValue();
    }

    private static LocalDateTime parseTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String formatTime(LocalDateTime time) {
        return time == null ? "" : time.toString();
    }
}
