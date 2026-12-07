import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 实验一：IO 密集型任务吞吐对比
 *
 * 场景：10000 个任务，每个任务「等」100 ms（模拟等一次数据库查询 / 等一次远程接口）。
 * 对比三种执行方式的总耗时。
 *
 * 预期结论：
 *   固定线程池 200  → 约 10000 / 200 × 100 = 5000 ms
 *   固定线程池 1000 → 约 10000 / 1000 × 100 = 1000 ms
 *   虚拟线程        → 约 100 ms（所有任务同时在等，谁也不占着线程）
 */
public class IoThroughputDemo {

    static final int TASKS = 10_000;
    static final long SLEEP_MS = 100;

    public static void main(String[] args) throws Exception {
        initUtf8();
        System.out.println("=== 实验一：IO 密集型任务吞吐对比 ===");
        System.out.println("任务数 = " + TASKS + "，每个任务模拟等待 " + SLEEP_MS + " ms（相当于等一次数据库查询）");
        System.out.println("本机可用处理器 = " + Runtime.getRuntime().availableProcessors());
        System.out.println("理论耗时 = 任务数 / 并发数 × 单任务等待时间");
        System.out.println();

        run("固定线程池（200 线程）", Executors.newFixedThreadPool(200));
        run("固定线程池（1000 线程）", Executors.newFixedThreadPool(1000));
        run("虚拟线程（每任务一个线程）", Executors.newVirtualThreadPerTaskExecutor());
    }

    static void run(String label, ExecutorService pool) throws Exception {
        CountDownLatch done = new CountDownLatch(TASKS);
        long start = System.currentTimeMillis();
        for (int i = 0; i < TASKS; i++) {
            pool.submit(() -> {
                try {
                    Thread.sleep(SLEEP_MS);   // 模拟阻塞等待 IO
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        done.await();
        long cost = System.currentTimeMillis() - start;
        System.out.printf("%-26s 耗时 = %5d ms%n", label, cost);
        pool.shutdown();
    }

    static void initUtf8() {
        try {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"));
        } catch (Exception ignored) {
        }
    }
}
