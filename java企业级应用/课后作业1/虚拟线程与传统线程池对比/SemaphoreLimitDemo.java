import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实验二：虚拟线程 + Semaphore 限流
 *
 * 虚拟线程「不要池化」，但下游资源（比如数据库连接）仍然有并发上限。
 * 正确做法是：每个任务一个虚拟线程 + 用 Semaphore 控制同时访问下游的数量。
 *
 * 场景：500 个任务，每个任务等 50 ms，下游最多允许 10 个并发。
 * 预期：耗时约 500 / 10 × 50 = 2500 ms，实测峰值并发数 = 10。
 */
public class SemaphoreLimitDemo {

    static final int TASKS = 500;
    static final long SLEEP_MS = 50;
    static final int PERMITS = 10;

    public static void main(String[] args) throws Exception {
        initUtf8();
        System.out.println("=== 实验二：虚拟线程 + Semaphore 限流 ===");
        System.out.println("任务数 = " + TASKS + "，每个任务等待 " + SLEEP_MS + " ms，信号量许可数 = " + PERMITS);
        System.out.println("理论耗时 ≈ " + (TASKS / PERMITS * SLEEP_MS) + " ms");
        System.out.println();

        Semaphore semaphore = new Semaphore(PERMITS);
        AtomicInteger current = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(TASKS);

        long start = System.currentTimeMillis();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < TASKS; i++) {
                pool.submit(() -> {
                    try {
                        semaphore.acquire();               // 领一张「通行证」，没有就挂起等待
                        int now = current.incrementAndGet();
                        peak.accumulateAndGet(now, Math::max);
                        try {
                            Thread.sleep(SLEEP_MS);       // 访问下游资源（模拟数据库查询）
                        } finally {
                            current.decrementAndGet();
                            semaphore.release();           // 用完归还通行证
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            done.await();
        }
        long cost = System.currentTimeMillis() - start;

        System.out.println("耗时 = " + cost + " ms");
        System.out.println("实测峰值并发数 = " + peak.get() + "（信号量上限 = " + PERMITS + "）");
        System.out.println("结论：任务数远大于并发上限，但线程数不再受限，等待不再占用操作系统线程。");
    }

    static void initUtf8() {
        try {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"));
        } catch (Exception ignored) {
        }
    }
}
