import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 实验三：CPU 密集型任务对比
 *
 * 虚拟线程解决的是「线程在等 IO 时白占资源」，它不会让单个任务跑得更快。
 * 场景：8 个任务，每个任务统计 0~100 万内的素数个数（纯计算，不等待）。
 * 预期：平台线程池（8 线程）与虚拟线程耗时基本相同。
 */
public class CpuBoundDemo {

    static final int TASKS = 8;
    static final int LIMIT = 1_000_000;

    public static void main(String[] args) throws Exception {
        initUtf8();
        System.out.println("=== 实验三：CPU 密集型任务对比 ===");
        System.out.println("任务数 = " + TASKS + "，每个任务统计 0~" + LIMIT + " 内的素数个数（纯计算）");
        System.out.println("本机可用处理器 = " + Runtime.getRuntime().availableProcessors());
        System.out.println();

        run("平台线程池（8 线程）", Executors.newFixedThreadPool(8));
        run("虚拟线程（每任务一个线程）", Executors.newVirtualThreadPerTaskExecutor());
    }

    static void run(String label, ExecutorService pool) throws Exception {
        CountDownLatch done = new CountDownLatch(TASKS);
        long start = System.currentTimeMillis();
        for (int i = 0; i < TASKS; i++) {
            pool.submit(() -> {
                try {
                    countPrimes(LIMIT);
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

    /** 试除法统计素数个数：纯 CPU 计算，不涉及任何 IO 等待 */
    static int countPrimes(int limit) {
        int count = 0;
        for (int n = 2; n < limit; n++) {
            boolean isPrime = true;
            for (int d = 2; d * d <= n; d++) {
                if (n % d == 0) {
                    isPrime = false;
                    break;
                }
            }
            if (isPrime) {
                count++;
            }
        }
        return count;
    }

    static void initUtf8() {
        try {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, "UTF-8"));
        } catch (Exception ignored) {
        }
    }
}
